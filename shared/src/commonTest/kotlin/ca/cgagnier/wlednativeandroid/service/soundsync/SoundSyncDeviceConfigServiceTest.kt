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
                config = audioReactiveConfig(enabled = true, port = 12001, mode = 2),
                expectedPort = 12001,
                expectedIssue = null,
            ),
            Case(
                label = "send+receive bitmask (mode 3) is valid",
                config = audioReactiveConfig(enabled = true, port = 11988, mode = 3),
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
                config = audioReactiveConfig(enabled = false, port = 12002, mode = 2),
                expectedPort = 12002,
                expectedIssue = SoundSyncReceiveIssue.AUDIO_REACTIVE_DISABLED,
            ),
            Case(
                label = "sync disabled (mode 0)",
                config = audioReactiveConfig(enabled = true, port = 11988, mode = 0),
                expectedPort = 11988,
                expectedIssue = SoundSyncReceiveIssue.SYNC_DISABLED,
            ),
            Case(
                label = "sync send-only mode (mode 1)",
                config = audioReactiveConfig(enabled = true, port = 11988, mode = 1),
                expectedPort = 11988,
                expectedIssue = SoundSyncReceiveIssue.SYNC_SEND_MODE,
            ),
            Case(
                label = "invalid port falls back to default",
                config = audioReactiveConfig(enabled = true, port = 0, mode = 2),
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
    }

    @Test
    fun refreshConfigs_respectsDebounceWindowForPassivePreStartAndForceMaxAges() = runTest {
        data class Case(val label: String, val elapsedMs: Long, val maxAgeMs: Long, val expectedRefetch: Boolean)

        val cases = listOf(
            Case("force refresh skips fresh cache", 0L, SoundSyncDeviceConfigService.FORCE_REFRESH_MS, true),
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
    }

    @Test
    fun refreshConfigs_doesNotCacheConfigsWithIssuesWithinPassiveWindow() = runTest {
        var now = 100_000L
        var mode = 0
        val engine = RecordingEngine { respond(cfgJson(port = 12000, mode = mode), headers = jsonHeaders) }
        val service = createService(engine, timeProvider = { now })
        val device = deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)

        service.refreshConfigs(listOf(device))
        assertEquals(SoundSyncReceiveIssue.SYNC_DISABLED, service.configs.value["AA"]?.issue)

        now += 5_000L
        mode = 2
        service.refreshConfigs(listOf(device))

        assertEquals(2, engine.requests.size)
        assertNull(service.configs.value["AA"]?.issue)
        assertEquals(12000, service.configs.value["AA"]?.port)
    }

    @Test
    fun refreshConfigs_discardsStaleInFlightResultWhenNewerConfigStored() = runTest {
        var now = 1_000L
        val slowStarted = CompletableDeferred<Unit>()
        val releaseSlow = CompletableDeferred<Unit>()
        val engine = RecordingEngine { request ->
            if (request.url.host == "192.168.1.10") {
                slowStarted.complete(Unit)
                releaseSlow.await()
                throw FakeTransportException()
            } else {
                respond(cfgJson(port = 12009, mode = 2), headers = jsonHeaders)
            }
        }
        val service = createService(engine, timeProvider = { now })

        val slowFetch = async {
            service.refreshConfigs(listOf(deviceWithState("AA", "192.168.1.10", WebsocketStatus.CONNECTED)))
        }
        slowStarted.await()
        runCurrent()

        now = 2_000L
        service.refreshConfigs(listOf(deviceWithState("AA", "192.168.1.20", WebsocketStatus.CONNECTED)))
        assertEquals(12009, service.configs.value["AA"]?.port)
        assertNull(service.configs.value["AA"]?.issue)

        now = 6_000L
        releaseSlow.complete(Unit)
        slowFetch.await()

        val config = service.configs.value["AA"]
        assertEquals("192.168.1.20", config?.address)
        assertEquals(12009, config?.port)
        assertNull(config?.issue)
    }

    @Test
    fun refreshConfigs_marksTransientFailureAsUnreachableWithDefaultPort() = runTest {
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
        assertEquals(UdpSoundSyncPacket.DEFAULT_PORT, config?.port)
        assertEquals(SoundSyncReceiveIssue.CONFIG_UNREACHABLE, config?.issue)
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
    }

    private fun TestScope.createService(
        engine: RecordingEngine,
        timeProvider: () -> Long = { 10_000L },
    ): SoundSyncDeviceConfigService = SoundSyncDeviceConfigService(
        deviceApiFactory = DeviceApiFactory(engine.client()),
        ioDispatcher = StandardTestDispatcher(testScheduler),
        timeProvider = timeProvider,
    )

    private fun audioReactiveConfig(enabled: Boolean, port: Int, mode: Int): DeviceConfig = DeviceConfig(
        UserModConfig(
            AudioReactiveConfig(
                enabled = enabled,
                sync = AudioReactiveSyncConfig(port = port, mode = mode),
            ),
        ),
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
