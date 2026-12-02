package ca.cgagnier.wlednativeandroid.service.soundsync

import ca.cgagnier.wlednativeandroid.model.wledapi.DeviceConfig
import ca.cgagnier.wlednativeandroid.service.api.DeviceApiFactory
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.shared.currentTimeMillis
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "SoundSyncDeviceConfig"
private const val SEND_MODE_BIT = 0x01
private const val RECEIVE_MODE_BIT = 0x02
private val logger = Logger.withTag(TAG)

/**
 * Unicast UDP destination resolved for a single WLED device.
 */
data class SoundSyncUnicastTarget(val address: String, val port: Int = UdpSoundSyncPacket.DEFAULT_PORT)

/**
 * Reason a WLED device cannot receive UDP Sound Sync packets based on its `/json/cfg`.
 */
enum class SoundSyncReceiveIssue {
    AUDIO_REACTIVE_MISSING,
    AUDIO_REACTIVE_DISABLED,
    SYNC_DISABLED,
    SYNC_SEND_MODE,
    INVALID_PORT,
    CONFIG_UNREACHABLE,
}

/**
 * Cached AudioReactive Sound Sync configuration fetched from a device's `/json/cfg`.
 */
data class SoundSyncDeviceConfig(
    val address: String,
    val port: Int = UdpSoundSyncPacket.DEFAULT_PORT,
    val issue: SoundSyncReceiveIssue? = null,
    val checkedAtMs: Long = 0L,
)

/**
 * Evaluates a device's `/json/cfg` payload into a [SoundSyncDeviceConfig].
 */
internal fun evaluateSoundSyncDeviceConfig(
    address: String,
    config: DeviceConfig,
    checkedAtMs: Long,
): SoundSyncDeviceConfig {
    val audioReactive = config.userMods?.audioReactive
        ?: return SoundSyncDeviceConfig(
            address = address,
            port = UdpSoundSyncPacket.DEFAULT_PORT,
            issue = SoundSyncReceiveIssue.AUDIO_REACTIVE_MISSING,
            checkedAtMs = checkedAtMs,
        )

    val validPort = audioReactive.sync?.port?.takeIf(UdpSoundSyncPacket::isValidPort)
    val resolvedPort = validPort ?: UdpSoundSyncPacket.DEFAULT_PORT
    val mode = audioReactive.sync?.mode ?: 0
    val receiveEnabled = mode and RECEIVE_MODE_BIT != 0
    val sendEnabled = mode and SEND_MODE_BIT != 0

    val issue = when {
        audioReactive.enabled == false -> SoundSyncReceiveIssue.AUDIO_REACTIVE_DISABLED
        !receiveEnabled && sendEnabled -> SoundSyncReceiveIssue.SYNC_SEND_MODE
        !receiveEnabled -> SoundSyncReceiveIssue.SYNC_DISABLED
        validPort == null -> SoundSyncReceiveIssue.INVALID_PORT
        else -> null
    }

    return SoundSyncDeviceConfig(
        address = address,
        port = resolvedPort,
        issue = issue,
        checkedAtMs = checkedAtMs,
    )
}

/**
 * Fetches and caches per-device AudioReactive Sound Sync configuration (`/json/cfg`).
 *
 * Results are debounced per device MAC address and invalidated automatically if the device's
 * IP/hostname changes. Concurrent refreshes for the same device share one in-flight HTTP request.
 */
class SoundSyncDeviceConfigService(
    private val deviceApiFactory: DeviceApiFactory,
    coroutineScope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    private val timeProvider: () -> Long = ::currentTimeMillis,
) {
    private val serviceScope = CoroutineScope(
        coroutineScope.coroutineContext + SupervisorJob(coroutineScope.coroutineContext[Job]) + ioDispatcher,
    )
    private val inFlightMutex = Mutex()
    private val inFlightByMac = mutableMapOf<String, Deferred<Unit>>()

    private val _configs = MutableStateFlow<Map<String, SoundSyncDeviceConfig>>(emptyMap())
    val configs: StateFlow<Map<String, SoundSyncDeviceConfig>> = _configs.asStateFlow()

    /**
     * Fetches `/json/cfg` concurrently for any online device in [devices] whose cached entry is
     * missing, tied to a different address, or older than [maxAgeMs].
     *
     * Offline devices are skipped. Suspends until all triggered or in-flight checks finish.
     */
    suspend fun refreshConfigs(devices: List<DeviceWithState>, maxAgeMs: Long = PASSIVE_FRESHNESS_MS) {
        val onlineTargets = devices
            .asSequence()
            .filter { it.isOnline }
            .distinctBy { it.device.macAddress }
            .toList()
        if (onlineTargets.isEmpty()) return

        val pending = onlineTargets.mapNotNull { device ->
            getOrStartFetch(
                macAddress = device.device.macAddress,
                address = device.device.address,
                maxAgeMs = maxAgeMs,
            )
        }
        pending.awaitAll()
    }

    fun destroy() {
        serviceScope.cancel()
    }

    private suspend fun getOrStartFetch(macAddress: String, address: String, maxAgeMs: Long): Deferred<Unit>? =
        inFlightMutex.withLock {
            inFlightByMac[macAddress]?.let { return@withLock it }

            val cached = _configs.value[macAddress]
            val now = timeProvider()
            if (cached != null && cached.address == address && now - cached.checkedAtMs < maxAgeMs) {
                return@withLock null
            }

            val deferred = serviceScope.async {
                try {
                    fetchAndStoreConfig(macAddress = macAddress, address = address)
                } finally {
                    inFlightMutex.withLock {
                        inFlightByMac.remove(macAddress)
                    }
                }
            }
            inFlightByMac[macAddress] = deferred
            deferred
        }

    // Network/serialization boundary: any non-cancellation failure maps to CONFIG_UNREACHABLE.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetchAndStoreConfig(macAddress: String, address: String) {
        val result = try {
            val response = deviceApiFactory
                .create(address = address, timeout = CONFIG_TIMEOUT_SECONDS)
                .getConfig()
            val checkedAtMs = timeProvider()
            val body = response.body
            if (response.isSuccessful && body != null) {
                evaluateSoundSyncDeviceConfig(
                    address = address,
                    config = body,
                    checkedAtMs = checkedAtMs,
                )
            } else {
                logger.w { "Failed to fetch /json/cfg from $address (HTTP ${response.code})" }
                unreachableConfig(macAddress = macAddress, address = address, checkedAtMs = checkedAtMs)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch /json/cfg from $address" }
            unreachableConfig(macAddress = macAddress, address = address, checkedAtMs = timeProvider())
        }

        _configs.update { current -> current + (macAddress to result) }
    }

    private fun unreachableConfig(macAddress: String, address: String, checkedAtMs: Long): SoundSyncDeviceConfig {
        val previous = _configs.value[macAddress]
        val preservedPort = previous?.takeIf { it.address == address }?.port ?: UdpSoundSyncPacket.DEFAULT_PORT
        return SoundSyncDeviceConfig(
            address = address,
            port = preservedPort,
            issue = SoundSyncReceiveIssue.CONFIG_UNREACHABLE,
            checkedAtMs = checkedAtMs,
        )
    }

    companion object {
        const val PASSIVE_FRESHNESS_MS = 60_000L
        const val PRE_START_FRESHNESS_MS = 15_000L
        const val CONFIG_TIMEOUT_SECONDS = 5L
    }
}
