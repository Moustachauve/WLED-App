package ca.cgagnier.wlednativeandroid.service.soundsync

import android.content.Context
import ca.cgagnier.wlednativeandroid.model.Device
import ca.cgagnier.wlednativeandroid.model.wledapi.AudioReactiveConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.AudioReactiveSyncConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.DeviceConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.UserModConfig
import ca.cgagnier.wlednativeandroid.repository.UserPreferencesRepository
import ca.cgagnier.wlednativeandroid.service.DeviceConnectionManager
import ca.cgagnier.wlednativeandroid.service.api.ApiResponse
import ca.cgagnier.wlednativeandroid.service.api.DeviceApi
import ca.cgagnier.wlednativeandroid.service.api.DeviceApiFactory
import ca.cgagnier.wlednativeandroid.service.soundsync.audio.AudioSource
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.AgcMode
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.SoundSyncProcessor
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.service.websocket.WebsocketStatus
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SoundSyncManagerTest {

    @Test
    fun start_whenPermissionDenied_setsPermissionErrorAndDoesNotStart() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = false)
        val manager = createManager(audioSource = audioSource)

        val started = manager.start(gain = 2.0f, agcEnabled = true, agcMode = AgcMode.NORMAL)

        assertFalse(started)
        assertFalse(manager.state.value.isRunning)
        assertEquals(SoundSyncError.PERMISSION_REQUIRED, manager.state.value.error)
    }

    @Test
    fun start_whenAudioSourceFailsToStart_setsCaptureErrorAndKeepsRunningFalse() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = false)
        val manager = createManager(audioSource = audioSource)

        val started = manager.start(gain = 1.5f, agcEnabled = false)

        assertFalse(started)
        assertFalse(manager.state.value.isRunning)
        assertEquals(SoundSyncError.CAPTURE_FAILED, manager.state.value.error)
    }

    @Test
    fun start_whenAudioSourceStarts_setsRunningWithoutError() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val manager = createManager(audioSource = audioSource)

        val started = manager.start(gain = 3.0f, agcEnabled = false)

        assertTrue(started)
        assertTrue(manager.state.value.isRunning)
        assertNull(manager.state.value.error)
    }

    @Test
    fun processAudioSamples_whenRunning_updatesSampleLevelAndSendsPacket() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val sender = FakeSoundSyncPacketSender()
        val manager = createManager(audioSource = audioSource, sender = sender)
        manager.start(gain = 3.0f, agcEnabled = false)

        val sineSamples = FloatArray(512) { i -> sin(2.0 * PI * 440.0 * i / audioSource.sampleRate).toFloat() }
        audioSource.emitSamples(sineSamples)

        assertTrue(manager.latestPacket.value.sampleSmth > 0f)
        assertEquals(1, sender.sentPackets.size)
    }

    @Test
    fun processAudioSamples_updatesLatestPacketBeforeCallingSender() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        lateinit var manager: SoundSyncManager
        var latestSmthDuringSend = -1f
        val sender = FakeSoundSyncPacketSender(
            onSend = { latestSmthDuringSend = manager.latestPacket.value.sampleSmth },
        )
        manager = createManager(audioSource = audioSource, sender = sender)
        manager.start(gain = 3.0f, agcEnabled = false)

        val sineSamples = FloatArray(512) { i -> sin(2.0 * PI * 440.0 * i / audioSource.sampleRate).toFloat() }
        audioSource.emitSamples(sineSamples)

        assertTrue(latestSmthDuringSend > 0f)
    }

    @Test
    fun processAudioSamples_whenAgcEnabled_updatesEffectiveGainAndPreservesManualGain() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val manager = createManager(audioSource = audioSource)
        manager.start(gain = 1.5f, agcEnabled = true, agcMode = AgcMode.VIVID)

        val quietSineSamples = FloatArray(4096) { i ->
            0.02f * sin(2.0 * PI * 440.0 * i / audioSource.sampleRate).toFloat()
        }
        repeat(5) {
            audioSource.emitSamples(quietSineSamples)
        }

        assertEquals(1.5f, manager.state.value.gain, 0.001f)
        assertTrue(manager.state.value.effectiveGain > 2.0f)
    }

    @Test
    fun setSquelch_clampsAndUpdatesState() = runTest {
        val manager = createManager(audioSource = FakeAudioSource(permissionGranted = true))

        manager.setSquelch(150)

        assertEquals(SoundSyncProcessor.MAX_SQUELCH, manager.state.value.squelch)
    }

    @Test
    fun start_passesConfiguredPortAndSendModeToSenderFactory() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        var capturedPort = 0
        var capturedMode: SoundSyncSendMode? = null
        val manager = createManager(
            audioSource = audioSource,
            onSenderCreated = { port, mode ->
                capturedPort = port
                capturedMode = mode
            },
        )

        val started = manager.start(gain = 1.0f, port = 12345, sendMode = SoundSyncSendMode.MULTICAST)

        assertTrue(started)
        assertEquals(12345, capturedPort)
        assertEquals(SoundSyncSendMode.MULTICAST, capturedMode)
        assertEquals(12345, manager.state.value.port)
        assertEquals(SoundSyncSendMode.MULTICAST, manager.state.value.sendMode)
    }

    @Test
    fun setSendMode_updatesStateAndForwardsToSenderWhileRunning() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val sender = FakeSoundSyncPacketSender()
        val manager = createManager(audioSource = audioSource, sender = sender)
        manager.start(gain = 1.0f, sendMode = SoundSyncSendMode.UNICAST)

        manager.setSendMode(SoundSyncSendMode.MULTICAST)

        assertEquals(SoundSyncSendMode.MULTICAST, manager.state.value.sendMode)
        assertEquals(SoundSyncSendMode.MULTICAST, sender.sendMode)
    }

    @Test
    fun start_observesOnlySelectedOnlineVisibleDevicesForUnicast() = runTest {
        val onlineSelected = deviceWithState("01", "192.168.1.10", WebsocketStatus.CONNECTED, isHidden = false)
        val onlineUnselected = deviceWithState("04", "192.168.1.13", WebsocketStatus.CONNECTED, isHidden = false)
        val offlineSelected = deviceWithState("02", "192.168.1.11", WebsocketStatus.DISCONNECTED, isHidden = false)
        val onlineHidden = deviceWithState("03", "192.168.1.12", WebsocketStatus.CONNECTED, isHidden = true)
        val deviceFlows = DeviceFlows(
            devices = MutableStateFlow(listOf(onlineSelected, onlineUnselected, offlineSelected, onlineHidden)),
            targetMacs = MutableStateFlow(setOf("01", "02", "03")),
        )
        val sender = FakeSoundSyncPacketSender()
        val manager = createManager(
            audioSource = FakeAudioSource(permissionGranted = true, startResult = true),
            sender = sender,
            deviceFlows = deviceFlows,
        )

        manager.start(gain = 1.0f)
        advanceUntilIdle()

        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), sender.unicastTargets)
    }

    private fun kotlinx.coroutines.test.TestScope.startedSender(
        deviceFlows: DeviceFlows,
        configPortsByAddress: Map<String, Int> = emptyMap(),
    ): FakeSoundSyncPacketSender {
        val sender = FakeSoundSyncPacketSender()
        val manager = createManager(
            audioSource = FakeAudioSource(permissionGranted = true, startResult = true),
            sender = sender,
            deviceFlows = deviceFlows,
            configPortsByAddress = configPortsByAddress,
        )
        manager.start(gain = 1.0f)
        advanceUntilIdle()
        return sender
    }

    @Test
    fun deviceListObservation_addsTargetAndFetchesConfigPortWhenSelectedOfflineDeviceComesOnline() = runTest {
        val device1 = deviceWithState("01", "192.168.1.10", WebsocketStatus.CONNECTED)
        val device2 = deviceWithState("02", "192.168.1.11", WebsocketStatus.DISCONNECTED)
        val deviceFlows = DeviceFlows(
            devices = MutableStateFlow(listOf(device1, device2)),
            targetMacs = MutableStateFlow(setOf("01", "02")),
        )
        val sender = startedSender(
            deviceFlows = deviceFlows,
            configPortsByAddress = mapOf(
                "192.168.1.10" to 12000,
                "192.168.1.11" to 12001,
            ),
        )
        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10", 12000)), sender.unicastTargets)

        deviceFlows.devices.value = listOf(device1, device2.copy(websocketStatus = WebsocketStatus.CONNECTED))
        advanceUntilIdle()
        assertEquals(
            listOf(
                SoundSyncUnicastTarget("192.168.1.10", 12000),
                SoundSyncUnicastTarget("192.168.1.11", 12001),
            ),
            sender.unicastTargets,
        )
    }

    @Test
    fun deviceListObservation_updatesTargetsWhenSelectionChanges() = runTest {
        val device1 = deviceWithState("01", "192.168.1.10", WebsocketStatus.CONNECTED)
        val device2 = deviceWithState("02", "192.168.1.11", WebsocketStatus.CONNECTED)
        val deviceFlows = DeviceFlows(
            devices = MutableStateFlow(listOf(device1, device2)),
            targetMacs = MutableStateFlow(setOf("01", "02")),
        )
        val sender = startedSender(deviceFlows)
        assertEquals(
            listOf(SoundSyncUnicastTarget("192.168.1.10"), SoundSyncUnicastTarget("192.168.1.11")),
            sender.unicastTargets,
        )

        deviceFlows.targetMacs.value = setOf("02")
        advanceUntilIdle()
        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.11")), sender.unicastTargets)
    }

    @Test
    fun deviceListObservation_preservesTargetsWhenPausedForBackground() = runTest {
        val onlineDevice = deviceWithState("01", "192.168.1.10", WebsocketStatus.CONNECTED)
        val deviceFlows = DeviceFlows(
            devices = MutableStateFlow(listOf(onlineDevice)),
            targetMacs = MutableStateFlow(setOf("01")),
        )
        val sender = startedSender(deviceFlows)
        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), sender.unicastTargets)

        deviceFlows.isPaused.value = true
        deviceFlows.devices.value = listOf(onlineDevice.copy(websocketStatus = WebsocketStatus.DISCONNECTED))
        advanceUntilIdle()

        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), sender.unicastTargets)
    }

    @Test
    fun deviceListObservation_preservesTargetsOnForegroundResumeBeforeReconnect() = runTest {
        val onlineDevice = deviceWithState("01", "192.168.1.10", WebsocketStatus.CONNECTED)
        val deviceFlows = DeviceFlows(
            devices = MutableStateFlow(listOf(onlineDevice)),
            targetMacs = MutableStateFlow(setOf("01")),
        )
        val sender = startedSender(deviceFlows)

        deviceFlows.isPaused.value = true
        deviceFlows.devices.value = listOf(onlineDevice.copy(websocketStatus = WebsocketStatus.DISCONNECTED))
        advanceUntilIdle()

        deviceFlows.isPaused.value = false
        advanceUntilIdle()

        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), sender.unicastTargets)
    }

    @Test
    fun stop_resetsRunningAndVisualizationState() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val sender = FakeSoundSyncPacketSender()
        val manager = createManager(audioSource = audioSource, sender = sender)
        manager.start(gain = 2.0f, agcEnabled = false)
        val sineSamples = FloatArray(512) { i -> sin(2.0 * PI * 440.0 * i / audioSource.sampleRate).toFloat() }
        audioSource.emitSamples(sineSamples)

        manager.stop()

        assertFalse(manager.state.value.isRunning)
        assertFalse(audioSource.isRunning.value)
        assertTrue(sender.isClosed)
        assertEquals(0f, manager.latestPacket.value.sampleSmth)
        assertFalse(manager.latestPacket.value.samplePeak)
        assertTrue(manager.latestPacket.value.fftResult.all { it == 0.toByte() })
    }

    @Test
    fun audioSourceStoppingUnexpectedly_stopsManagerAndSetsCaptureError() = runTest {
        val audioSource = FakeAudioSource(permissionGranted = true, startResult = true)
        val manager = createManager(audioSource = audioSource)
        manager.start(gain = 1.0f, agcEnabled = false)
        advanceUntilIdle()

        audioSource.simulateReadFailure()
        advanceUntilIdle()

        assertFalse(manager.state.value.isRunning)
        assertEquals(SoundSyncError.CAPTURE_FAILED, manager.state.value.error)
    }

    private fun deviceWithState(
        mac: String,
        address: String,
        status: WebsocketStatus,
        isHidden: Boolean = false,
    ): DeviceWithState = DeviceWithState(
        device = Device(macAddress = mac, address = address, isHidden = isHidden),
        websocketStatus = status,
    )

    private data class DeviceFlows(
        val devices: MutableStateFlow<List<DeviceWithState>> = MutableStateFlow(emptyList()),
        val isPaused: MutableStateFlow<Boolean> = MutableStateFlow(false),
        val targetMacs: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet()),
    )

    private fun TestScope.createManager(
        audioSource: AudioSource,
        sender: FakeSoundSyncPacketSender = FakeSoundSyncPacketSender(),
        deviceFlows: DeviceFlows = DeviceFlows(),
        configPortsByAddress: Map<String, Int> = emptyMap(),
        onSenderCreated: (Int, SoundSyncSendMode) -> Unit = { _, _ -> },
    ): SoundSyncManager {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + SupervisorJob())
        val context = mockk<Context>(relaxed = true)
        val deviceConnectionManager = mockk<DeviceConnectionManager> {
            every { allDevicesWithState } returns deviceFlows.devices.asStateFlow()
            every { isPaused } returns deviceFlows.isPaused.asStateFlow()
        }
        val preferencesRepository = mockk<UserPreferencesRepository> {
            every { soundSyncTargetMacs } returns deviceFlows.targetMacs.asStateFlow()
            every { showHiddenDevices } returns MutableStateFlow(false)
        }
        val deviceApiFactory = mockk<DeviceApiFactory> {
            every { create(address = any<String>(), timeout = any<Long>()) } answers {
                val address = firstArg<String>()
                val port = configPortsByAddress[address] ?: UdpSoundSyncPacket.DEFAULT_PORT
                mockk<DeviceApi> {
                    coEvery { getConfig() } returns ApiResponse(
                        code = 200,
                        body = DeviceConfig(
                            userMods = UserModConfig(
                                audioReactive = AudioReactiveConfig(
                                    enabled = true,
                                    sync = AudioReactiveSyncConfig(port = port, mode = 2),
                                ),
                            ),
                        ),
                    )
                }
            }
        }
        val deviceConfigService = SoundSyncDeviceConfigService(
            deviceApiFactory = deviceApiFactory,
            coroutineScope = scope,
            ioDispatcher = dispatcher,
            timeProvider = { 100_000L },
        )
        val manager = SoundSyncManager(
            context = context,
            deviceConnectionManager = deviceConnectionManager,
            preferencesRepository = preferencesRepository,
            deviceConfigService = deviceConfigService,
            coroutineScope = scope,
            ioDispatcher = dispatcher,
            audioSource = audioSource,
            senderFactory = { port, mode ->
                onSenderCreated(port, mode)
                sender
            },
        )
        coroutineContext.job.invokeOnCompletion {
            manager.destroy()
            deviceConfigService.destroy()
            scope.cancel()
        }
        return manager
    }

    private class FakeSoundSyncPacketSender(private val onSend: () -> Unit = {}) : SoundSyncPacketSender {
        val sentPackets = mutableListOf<UdpSoundSyncPacket>()
        var unicastTargets: List<SoundSyncUnicastTarget> = emptyList()
            private set
        var sendMode: SoundSyncSendMode = SoundSyncSendMode.UNICAST
            private set
        var isClosed: Boolean = false
            private set

        override fun sendPacket(packet: UdpSoundSyncPacket) {
            onSend()
            sentPackets.add(packet)
        }

        override fun updateUnicastTargets(targets: List<SoundSyncUnicastTarget>) {
            unicastTargets = targets
        }

        override fun setSendMode(mode: SoundSyncSendMode) {
            sendMode = mode
        }

        override fun close() {
            isClosed = true
        }
    }

    private class FakeAudioSource(
        private val permissionGranted: Boolean,
        private val startResult: Boolean = true,
        override val sampleRate: Int = 44100,
    ) : AudioSource {
        private val _isRunning = MutableStateFlow(false)
        override val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
        private var callback: ((FloatArray) -> Unit)? = null

        override fun hasPermission(): Boolean = permissionGranted

        override fun start(onAudioData: (FloatArray) -> Unit): Boolean {
            if (!startResult) return false
            callback = onAudioData
            _isRunning.value = true
            return true
        }

        override fun stop() {
            _isRunning.value = false
            callback = null
        }

        override fun destroy() {
            stop()
        }

        fun emitSamples(samples: FloatArray) {
            callback?.invoke(samples)
        }

        fun simulateReadFailure() {
            _isRunning.value = false
        }
    }
}
