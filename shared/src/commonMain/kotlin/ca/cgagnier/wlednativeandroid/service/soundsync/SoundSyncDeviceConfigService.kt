package ca.cgagnier.wlednativeandroid.service.soundsync

import ca.cgagnier.wlednativeandroid.model.wledapi.DeviceConfig
import ca.cgagnier.wlednativeandroid.service.api.DeviceApiFactory
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.shared.currentTimeMillis
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
 * Healthy results are debounced per device MAC address and invalidated automatically if the
 * device's IP/hostname changes. Results with a readiness issue or fetch error are not cached across
 * refresh triggers so fixes and transient failures recover immediately.
 */
class SoundSyncDeviceConfigService(
    private val deviceApiFactory: DeviceApiFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val timeProvider: () -> Long = ::currentTimeMillis,
) {
    private val _configs = MutableStateFlow<Map<String, SoundSyncDeviceConfig>>(emptyMap())
    val configs: StateFlow<Map<String, SoundSyncDeviceConfig>> = _configs.asStateFlow()

    /**
     * Fetches `/json/cfg` concurrently for any online device in [devices] whose cached entry is
     * missing, has an issue, is tied to a different address, or is older than [maxAgeMs].
     *
     * Pass [FORCE_REFRESH_MS] (`0L`) to bypass caching and re-fetch every online device. Offline
     * devices are skipped.
     */
    suspend fun refreshConfigs(devices: List<DeviceWithState>, maxAgeMs: Long = PASSIVE_FRESHNESS_MS) {
        val now = timeProvider()
        val staleTargets = devices
            .asSequence()
            .filter { it.isOnline }
            .distinctBy { it.device.macAddress }
            .filter { device ->
                val cached = _configs.value[device.device.macAddress]
                val isFresh = maxAgeMs > 0L &&
                    cached != null &&
                    cached.issue == null &&
                    cached.address == device.device.address &&
                    now - cached.checkedAtMs < maxAgeMs
                !isFresh
            }
            .toList()
        if (staleTargets.isEmpty()) return

        coroutineScope {
            staleTargets
                .map { device ->
                    async(ioDispatcher) {
                        fetchAndStoreConfig(
                            macAddress = device.device.macAddress,
                            address = device.device.address,
                        )
                    }
                }
                .awaitAll()
        }
    }

    // Network/serialization boundary: any non-cancellation failure maps to CONFIG_UNREACHABLE.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun fetchAndStoreConfig(macAddress: String, address: String) {
        val startedAtMs = timeProvider()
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
                SoundSyncDeviceConfig(
                    address = address,
                    port = UdpSoundSyncPacket.DEFAULT_PORT,
                    issue = SoundSyncReceiveIssue.CONFIG_UNREACHABLE,
                    checkedAtMs = checkedAtMs,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.w(e) { "Failed to fetch /json/cfg from $address" }
            SoundSyncDeviceConfig(
                address = address,
                port = UdpSoundSyncPacket.DEFAULT_PORT,
                issue = SoundSyncReceiveIssue.CONFIG_UNREACHABLE,
                checkedAtMs = timeProvider(),
            )
        }

        _configs.update { current ->
            val existing = current[macAddress]
            if (existing != null && existing.checkedAtMs > startedAtMs) {
                current
            } else {
                current + (macAddress to result)
            }
        }
    }

    companion object {
        const val PASSIVE_FRESHNESS_MS = 60_000L
        const val PRE_START_FRESHNESS_MS = 15_000L
        const val FORCE_REFRESH_MS = 0L
        const val CONFIG_TIMEOUT_SECONDS = 5L
    }
}
