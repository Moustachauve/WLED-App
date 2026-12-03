package ca.cgagnier.wlednativeandroid.service.soundsync

import android.content.Context
import ca.cgagnier.wlednativeandroid.repository.UserPreferencesRepository
import ca.cgagnier.wlednativeandroid.service.DeviceConnectionManager
import ca.cgagnier.wlednativeandroid.service.soundsync.audio.AudioSource
import ca.cgagnier.wlednativeandroid.service.soundsync.audio.MicrophoneAudioSource
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.AgcMode
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.SoundSyncProcessor
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TAG = "SoundSyncManager"
private const val EFFECTIVE_GAIN_UPDATE_EPSILON = 0.05f
private const val MILLIS_PER_SECOND = 1000L
private val logger = Logger.withTag(TAG)

/**
 * Locale-independent error codes for Sound Sync failures, resolved to localized strings in the UI.
 */
enum class SoundSyncError {
    PERMISSION_REQUIRED,
    CAPTURE_FAILED,
}

/**
 * State of the sound sync feature, exposed to the UI.
 */
data class SoundSyncState(
    val isRunning: Boolean = false,
    val gain: Float = 1.0f,
    val effectiveGain: Float = 1.0f,
    val agcEnabled: Boolean = false,
    val agcMode: AgcMode = AgcMode.NORMAL,
    val squelch: Int = SoundSyncProcessor.DEFAULT_SQUELCH,
    val port: Int = UdpSoundSyncPacket.DEFAULT_PORT,
    val sendMode: SoundSyncSendMode = SoundSyncSendMode.UNICAST,
    val error: SoundSyncError? = null,
)

/**
 * Coordinates microphone audio capture, shared KMP DSP processing, and UDP packet sending
 * for the sound sync feature.
 *
 * Manages the lifecycle of [AudioSource], runs [SoundSyncProcessor] on incoming
 * samples, and sends UDP Sound Sync V2 packets at up to 50fps using the configured
 * [SoundSyncSendMode].
 */
@Suppress("LongParameterList")
class SoundSyncManager(
    context: Context,
    private val deviceConnectionManager: DeviceConnectionManager,
    private val preferencesRepository: UserPreferencesRepository,
    private val deviceConfigService: SoundSyncDeviceConfigService,
    coroutineScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    audioSource: AudioSource? = null,
    private val senderFactory: (port: Int, sendMode: SoundSyncSendMode) -> SoundSyncPacketSender =
        { port, sendMode -> UdpSoundSyncSender(port = port, sendMode = sendMode) },
) {
    private val managerScope = CoroutineScope(
        coroutineScope.coroutineContext + SupervisorJob(coroutineScope.coroutineContext[Job]) + ioDispatcher,
    )

    private val _state = MutableStateFlow(SoundSyncState())
    val state: StateFlow<SoundSyncState> = _state.asStateFlow()

    private val _latestPacket = MutableStateFlow(UdpSoundSyncPacket())
    val latestPacket: StateFlow<UdpSoundSyncPacket> = _latestPacket.asStateFlow()

    private val processor = SoundSyncProcessor()
    private val processorLock = Any()
    private var capturedSamples: Long = 0L
    private val audioSource: AudioSource = audioSource ?: MicrophoneAudioSource(
        context = context,
        coroutineScope = managerScope,
        ioDispatcher = ioDispatcher,
    )

    @Volatile
    private var udpSender: SoundSyncPacketSender? = null
    private var deviceListJob: Job? = null
    private var configRefreshJob: Job? = null
    private var audioMonitorJob: Job? = null

    fun hasRecordAudioPermission(): Boolean = audioSource.hasPermission()

    /**
     * Starts sound sync with the given configuration.
     *
     * @param gain Manual gain factor (0.0 - 30.0).
     * @param agcEnabled Whether automatic gain control is enabled.
     * @param agcMode Automatic gain control preset mode.
     * @param squelch Noise gate threshold (`0..100`).
     * @param port UDP port for sending sound sync packets (`1..65535`).
     * @param sendMode UDP delivery mode ([SoundSyncSendMode.UNICAST] or [SoundSyncSendMode.MULTICAST]).
     * @return `true` if started successfully.
     */
    // Parameters kept flat so callers and existing tests configure start options directly.
    @Suppress("LongParameterList")
    @Synchronized
    fun start(
        gain: Float,
        agcEnabled: Boolean = false,
        agcMode: AgcMode = AgcMode.NORMAL,
        squelch: Int = SoundSyncProcessor.DEFAULT_SQUELCH,
        port: Int = UdpSoundSyncPacket.DEFAULT_PORT,
        sendMode: SoundSyncSendMode = SoundSyncSendMode.UNICAST,
    ): Boolean {
        if (_state.value.isRunning) {
            stop()
        }

        val clampedPort = port.coerceIn(UdpSoundSyncPacket.MIN_PORT, UdpSoundSyncPacket.MAX_PORT)
        val initialEffectiveGain = configureProcessorForStart(gain, agcEnabled, agcMode, squelch)
        _state.update { it.copy(port = clampedPort, sendMode = sendMode, error = null) }

        if (!audioSource.hasPermission()) {
            _state.update { it.copy(error = SoundSyncError.PERMISSION_REQUIRED) }
            return false
        }

        udpSender = senderFactory(clampedPort, sendMode)
        startObservingDevices()
        _state.update {
            it.copy(
                isRunning = true,
                effectiveGain = initialEffectiveGain,
            )
        }

        val started = audioSource.start { samples -> processAudioSamples(samples) }
        if (!started) {
            _state.update {
                it.copy(
                    isRunning = false,
                    error = SoundSyncError.CAPTURE_FAILED,
                )
            }
            cleanup()
            return false
        }

        startMonitoringAudioSource()
        logger.i { "Sound sync started" }
        return true
    }

    private fun configureProcessorForStart(gain: Float, agcEnabled: Boolean, agcMode: AgcMode, squelch: Int): Float {
        var clampedGain = 0f
        var clampedSquelch = 0
        val initialEffectiveGain = synchronized(processorLock) {
            capturedSamples = 0L
            processor.reset()
            processor.configureSampleRate(audioSource.sampleRate)
            processor.setGain(gain)
            processor.setAgcEnabled(agcEnabled)
            processor.setAgcMode(agcMode)
            processor.setSquelch(squelch)
            clampedGain = processor.gain
            clampedSquelch = processor.squelch
            processor.effectiveGain
        }
        _state.update {
            it.copy(
                gain = clampedGain,
                agcEnabled = agcEnabled,
                agcMode = agcMode,
                squelch = clampedSquelch,
            )
        }
        return initialEffectiveGain
    }

    /** Stops sound sync and releases active capture/network resources. */
    @Synchronized
    fun stop() {
        if (!_state.value.isRunning) return

        _state.update { it.copy(isRunning = false) }
        _latestPacket.value = UdpSoundSyncPacket()
        audioSource.stop()
        cleanup()
        logger.i { "Sound sync stopped" }
    }

    /** Updates the manual gain in real-time. */
    fun setGain(gain: Float) {
        val clampedGain = synchronized(processorLock) {
            processor.setGain(gain)
            processor.gain
        }
        _state.update { it.copy(gain = clampedGain) }
    }

    /** Updates whether automatic gain control is enabled in real-time. */
    fun setAgcEnabled(enabled: Boolean) {
        val currentEffectiveGain = synchronized(processorLock) {
            processor.setAgcEnabled(enabled)
            processor.effectiveGain
        }
        _state.update {
            it.copy(
                agcEnabled = enabled,
                effectiveGain = currentEffectiveGain,
            )
        }
    }

    /** Updates automatic gain control preset mode in real-time. */
    fun setAgcMode(mode: AgcMode) {
        val currentEffectiveGain = synchronized(processorLock) {
            processor.setAgcMode(mode)
            processor.effectiveGain
        }
        _state.update {
            it.copy(
                agcMode = mode,
                effectiveGain = currentEffectiveGain,
            )
        }
    }

    /** Updates the squelch noise gate threshold in real-time. */
    fun setSquelch(squelch: Int) {
        val clamped = synchronized(processorLock) {
            processor.setSquelch(squelch)
            processor.squelch
        }
        _state.update { it.copy(squelch = clamped) }
    }

    /** Updates the UDP delivery mode (unicast vs multicast), even while actively running. */
    @Synchronized
    fun setSendMode(mode: SoundSyncSendMode) {
        _state.update { it.copy(sendMode = mode) }
        udpSender?.setSendMode(mode)
    }

    /**
     * Observes online selected target devices and delivery mode, refreshing `/json/cfg` whenever
     * targets change or come online in Unicast mode.
     *
     * The first Unicast emission uses [initialMaxAgeMs]; subsequent emissions use
     * [SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS].
     */
    suspend fun observeTargetConfigs(initialMaxAgeMs: Long = SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS) {
        var nextMaxAgeMs = initialMaxAgeMs
        combine(
            deviceConnectionManager.soundSyncSelectedOnlineDevices(
                selectedDeviceMacs = preferencesRepository.soundSyncTargetMacs,
                showHiddenDevices = preferencesRepository.showHiddenDevices,
            ),
            _state.map { it.sendMode }.distinctUntilChanged(),
        ) { onlineDevices, sendMode ->
            onlineDevices to sendMode
        }.collectLatest { (onlineDevices, sendMode) ->
            if (sendMode == SoundSyncSendMode.UNICAST && onlineDevices.isNotEmpty()) {
                val maxAgeMs = nextMaxAgeMs
                nextMaxAgeMs = SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS
                deviceConfigService.refreshConfigs(
                    devices = onlineDevices,
                    maxAgeMs = maxAgeMs,
                )
            }
        }
    }

    /**
     * Refreshes `/json/cfg` for currently online selected targets when Unicast mode is active.
     */
    suspend fun refreshTargetConfigs(maxAgeMs: Long = SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS) {
        val effectiveSendMode = if (_state.value.isRunning) {
            _state.value.sendMode
        } else {
            preferencesRepository.soundSyncSendMode.first()
        }
        if (effectiveSendMode != SoundSyncSendMode.UNICAST) return
        val onlineSelected = resolveSoundSyncSelectedOnlineDevices(
            devices = deviceConnectionManager.allDevicesWithState.value,
            selectedDeviceMacs = preferencesRepository.soundSyncTargetMacs.first(),
            showHiddenDevices = preferencesRepository.showHiddenDevices.first(),
        )
        if (onlineSelected.isEmpty()) return
        deviceConfigService.refreshConfigs(
            devices = onlineSelected,
            maxAgeMs = maxAgeMs,
        )
    }

    @Synchronized
    fun destroy() {
        stop()
        audioSource.destroy()
        managerScope.cancel()
    }

    private fun processAudioSamples(samples: FloatArray) {
        val (packet, currentEffectiveGain) = synchronized(processorLock) {
            if (!_state.value.isRunning) return
            val sampleRate = audioSource.sampleRate.coerceAtLeast(1)
            val nowMs = capturedSamples * MILLIS_PER_SECOND / sampleRate
            capturedSamples += samples.size
            val emitted = processor.process(samples, nowMs) ?: return
            emitted to processor.effectiveGain
        }
        if (_state.value.isRunning) {
            _latestPacket.value = packet
            if (_state.value.agcEnabled) {
                _state.update { state ->
                    if (state.isRunning && state.agcEnabled &&
                        abs(state.effectiveGain - currentEffectiveGain) >= EFFECTIVE_GAIN_UPDATE_EPSILON
                    ) {
                        state.copy(effectiveGain = currentEffectiveGain)
                    } else {
                        state
                    }
                }
            }
        }
        udpSender?.sendPacket(packet)
    }

    private fun startMonitoringAudioSource() {
        audioMonitorJob?.cancel()
        audioMonitorJob = managerScope.launch {
            audioSource.isRunning.collect { sourceRunning ->
                if (!sourceRunning && _state.value.isRunning) {
                    _state.update { it.copy(error = SoundSyncError.CAPTURE_FAILED) }
                    stop()
                }
            }
        }
    }

    private fun startObservingDevices() {
        deviceListJob?.cancel()
        deviceListJob = managerScope.launch {
            deviceConnectionManager.soundSyncUnicastTargets(
                selectedDeviceMacs = preferencesRepository.soundSyncTargetMacs,
                showHiddenDevices = preferencesRepository.showHiddenDevices,
                deviceConfigs = deviceConfigService.configs,
            ).collect { targets ->
                udpSender?.updateUnicastTargets(targets)
            }
        }
        configRefreshJob?.cancel()
        configRefreshJob = managerScope.launch {
            observeTargetConfigs(initialMaxAgeMs = SoundSyncDeviceConfigService.PRE_START_FRESHNESS_MS)
        }
    }

    private fun cleanup() {
        audioMonitorJob?.cancel()
        audioMonitorJob = null
        deviceListJob?.cancel()
        deviceListJob = null
        configRefreshJob?.cancel()
        configRefreshJob = null
        udpSender?.close()
        udpSender = null
    }
}
