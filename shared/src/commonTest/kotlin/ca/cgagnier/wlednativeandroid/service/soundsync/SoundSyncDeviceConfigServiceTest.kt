package ca.cgagnier.wlednativeandroid.service.soundsync

import ca.cgagnier.wlednativeandroid.model.Device
import ca.cgagnier.wlednativeandroid.model.wledapi.AudioReactiveConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.AudioReactiveSyncConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.DeviceConfig
import ca.cgagnier.wlednativeandroid.model.wledapi.UserModConfig
import ca.cgagnier.wlednativeandroid.service.api.DeviceApiFactory
import ca.cgagnier.wlednativeandroid.service.api.FakeTransportException
import ca.cgagnier.wlednativeandroid.service.api.RecordingEngine
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.service.websocket.WebsocketStatus
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SoundSyncDeviceConfigServiceTest {

    private val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    @Test
    fun evaluateSoundSyncDeviceConfig_classifiesAllStates() {
        data class Case(
            val label: String,
            val config: DeviceConfig,
            val expectedPort: Int,
            val expectedIssue: SoundSyncReceiveIssue?,
        )

        val cases = listOf(
            Case(
                label = "receive mode with custom port",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(true, AudioReactiveSyncConfig(12001, 2)))),
                expectedPort = 12001,
                expectedIssue = null,
            ),
            Case(
                label = "send+receive bitmask (mode 3) is valid",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(true, AudioReactiveSyncConfig(11988, 3)))),
                expectedPort = 11988,
                expectedIssue = null,
            ),
            Case(
                label = "AudioReactive usermod missing",
                config = DeviceConfig(UserModConfig(audioReactive = null)),
                expectedPort = UdpSoundSyncPacket.DEFAULT_PORT,
                expectedIssue = SoundSyncReceiveIssue.AUDIO_REACTIVE_MISSING,
            ),
            Case(
                label = "AudioReactive disabled preserves configured port",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(false, AudioReactiveSyncConfig(12002, 2)))),
                expectedPort = 12002,
                expectedIssue = SoundSyncReceiveIssue.AUDIO_REACTIVE_DISABLED,
            ),
            Case(
                label = "sync disabled (mode 0)",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(true, AudioReactiveSyncConfig(11988, 0)))),
                expectedPort = 11988,
                expectedIssue = SoundSyncReceiveIssue.SYNC_DISABLED,
            ),
            Case(
                label = "sync send-only mode (mode 1)",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(true, AudioReactiveSyncConfig(11988, 1)))),
                expectedPort = 11988,
                expectedIssue = SoundSyncReceiveIssue.SYNC_SEND_MODE,
            ),
            Case(
                label = "invalid port falls back to default",
                config = DeviceConfig(UserModConfig(AudioReactiveConfig(true, AudioReactiveSyncConfig(0, 2)))),
                expectedPort = UdpSoundSyncPacket.DEFAULT_PORT,
                expectedIssue = SoundSyncReceiveIssue.INVALID_PORT,
            ),
        )

        cases.forEach { case ->
            val result = evaluateSoundSyncDeviceConfig("192.168.1.10", case.config, checkedAtMs = 1_000L)
            assertEquals(case.expectedPort, result.port, case.label)
            assertEquals(case.expectedIssue, result.issue, case.label)
        }
    }

    @Test
    fun refreshConfigs_skipsOfflineDevices() = runTest {
        val engine = RecordingEngine { respond(cfgJson(port = 12000, mode = 2), headers = jsonHeaders) }
        val service = createService(engine)

        service.refreshConfigs(
            listOf(deviceWithState("AA", "192.168.1.10", WebsocketStatus.DISCONNECTED)),
        )

        assertTrue(engine.requests.isEmpty())
        assertTrue(service.configs.value.isEmpty())
        service.destroy()
    }

    @Test
    fun refreshConfigs_respectsDebounceWindowForPassiveAndPreStartMaxAges() = runTest {
        data class Case(val label: String, val elapsedMs: Long, val maxAgeMs: Long, val expectedRefetch: Boolean)

        val cases = listOf(
            Case("within pre-start window skips", 10_000L, SoundSyncDeviceConfigService.PRE_START_FRESHNESS_MS, false),
            Case("past pre-start window refetches", 15_000L, SoundSyncDeviceConfigService.PRE_START_FRESHNESS_MS, true),
            Case("within passive window skips", 30_000L, SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS, false),
            Case("past passive window refetches", 60_000L, SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS, true),
        )

        cases.forEach { case ->
            var now = 100_000L
            var port = 12000
            val engine = RecordingEngine { respond(cfgJson(port = port, mode = 2), headers = jsonHeaders) }
            val service = createService(engine, timeProvider = { now })
            val device = deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)

            service.refreshConfigs(listOf(device), maxAgeMs = case.maxAgeMs)
            now += case.elapsedMs
            port = 12005
            service.refreshConfigs(listOf(device), maxAgeMs = case.maxAgeMs)

            assertEquals(if (case.expectedRefetch) 2 else 1, engine.requests.size, case.label)
            assertEquals(if (case.expectedRefetch) 12005 else 12000, service.configs.value["AA"]?.port, case.label)
            service.destroy()
        }
    }

    @Test
    fun refreshConfigs_invalidatesCacheWhenDeviceAddressChanges() = runTest {
        val now = 100_000L
        val engine = RecordingEngine { request ->
            val port = if (request.url.host == "192.168.1.10") 12000 else 12009
            respond(cfgJson(port = port, mode = 2), headers = jsonHeaders)
        }
        val service = createService(engine, timeProvider = { now })

        service.refreshConfigs(listOf(deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)))
        service.refreshConfigs(listOf(deviceWithState("AA", "192.168.1.20", WebsocketStatus.CONNECTED)))

        assertEquals(2, engine.requests.size)
        assertEquals(12009, service.configs.value["AA"]?.port)
        service.destroy()
    }

    @Test
    fun refreshConfigs_deduplicatesConcurrentRequestsPerMac() = runTest {
        val requestStarted = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val engine = RecordingEngine {
            requestStarted.complete(Unit)
            gate.await()
            respond(cfgJson(port = 12010, mode = 2), headers = jsonHeaders)
        }
        val service = createService(engine)
        val device = deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)

        val first = async { service.refreshConfigs(listOf(device), maxAgeMs = 0L) }
        val second = async { service.refreshConfigs(listOf(device), maxAgeMs = 0L) }
        requestStarted.await()
        runCurrent()

        assertTrue(first.isActive)
        assertTrue(second.isActive)
        assertEquals(1, engine.requests.size)

        gate.complete(Unit)
        awaitAll(first, second)

        assertEquals(1, engine.requests.size)
        assertEquals(12010, service.configs.value["AA"]?.port)
        assertNull(service.configs.value["AA"]?.issue)
        service.destroy()
    }

    @Test
    fun refreshConfigs_recordsUnreachableAndPreservesPreviousPortOnTransientFailure() = runTest {
        var now = 1_000L
        var shouldFail = false
        val engine = RecordingEngine {
            if (shouldFail) throw FakeTransportException()
            respond(cfgJson(port = 12345, mode = 2), headers = jsonHeaders)
        }
        val service = createService(engine, timeProvider = { now })
        val device = deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)

        service.refreshConfigs(listOf(device))
        assertEquals(12345, service.configs.value["AA"]?.port)
        assertNull(service.configs.value["AA"]?.issue)

        now += SoundSyncDeviceConfigService.PASSIVE_FRESHNESS_MS
        shouldFail = true
        service.refreshConfigs(listOf(device))

        val config = service.configs.value["AA"]
        assertEquals(12345, config?.port)
        assertEquals(SoundSyncReceiveIssue.CONFIG_UNREACHABLE, config?.issue)
        service.destroy()
    }

    @Test
    fun refreshConfigs_marksHttpErrorAsUnreachableWithDefaultPort() = runTest {
        val engine = RecordingEngine {
            respond("Error", status = HttpStatusCode.InternalServerError)
        }
        val service = createService(engine)

        service.refreshConfigs(listOf(deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)))

        val config = service.configs.value["AA"]
        assertEquals(UdpSoundSyncPacket.DEFAULT_PORT, config?.port)
        assertEquals(SoundSyncReceiveIssue.CONFIG_UNREACHABLE, config?.issue)
        service.destroy()
    }

    private fun TestScope.createService(
        engine: RecordingEngine,
        timeProvider: () -> Long = { 10_000L },
    ): SoundSyncDeviceConfigService = SoundSyncDeviceConfigService(
        deviceApiFactory = DeviceApiFactory(engine.client()),
        coroutineScope = backgroundScope,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        timeProvider = timeProvider,
    )

    private fun cfgJson(port: Int, mode: Int, enabled: Boolean = true): String = """
        {"um":{"AudioReactive":{"enabled":$enabled,"sync":{"port":$port,"mode":$mode}}}}
    """.trimIndent()

    private fun deviceWithState(mac: String, address: String, status: WebsocketStatus): DeviceWithState =
        DeviceWithState(
            device = Device(macAddress = mac, address = address),
            websocketStatus = status,
        )
}
