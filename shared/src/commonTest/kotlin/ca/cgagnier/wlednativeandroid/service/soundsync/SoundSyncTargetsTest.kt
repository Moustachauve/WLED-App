package ca.cgagnier.wlednativeandroid.service.soundsync

import ca.cgagnier.wlednativeandroid.model.Device
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.service.websocket.WebsocketStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SoundSyncTargetsTest {

    @Test
    fun resolveSoundSyncUnicastTargets_resolvesPerDevicePortAndDeduplicates() {
        val devices = listOf(
            deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTED),
            deviceWithState(mac = "02", address = "192.168.1.11", status = WebsocketStatus.CONNECTED),
            deviceWithState(mac = "03", address = "192.168.1.10", status = WebsocketStatus.CONNECTED),
            deviceWithState(mac = "04", address = "192.168.1.12", status = WebsocketStatus.CONNECTED),
        )
        val configs = mapOf(
            "01" to SoundSyncDeviceConfig(address = "192.168.1.10", port = 12000),
            "03" to SoundSyncDeviceConfig(address = "192.168.1.10", port = 12000),
        )

        val result = resolveSoundSyncUnicastTargets(
            devices = devices,
            isPaused = false,
            selectedDeviceMacs = setOf("01", "02", "03"),
            showHiddenDevices = false,
            deviceConfigs = configs,
        )

        assertEquals(
            listOf(
                SoundSyncUnicastTarget("192.168.1.10", 12000),
                SoundSyncUnicastTarget("192.168.1.11", UdpSoundSyncPacket.DEFAULT_PORT),
            ),
            result,
        )
    }

    @Test
    fun resolveSoundSyncUnicastTargets_excludesOfflineConnectingAndHiddenDevicesWhenAnotherVisibleIsOnline() {
        val devices = listOf(
            deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTED),
            deviceWithState(mac = "02", address = "192.168.1.11", status = WebsocketStatus.DISCONNECTED),
            deviceWithState(mac = "03", address = "192.168.1.12", status = WebsocketStatus.CONNECTING),
            deviceWithState(mac = "04", address = "192.168.1.13", status = WebsocketStatus.CONNECTED, isHidden = true),
        )

        val result = resolveSoundSyncUnicastTargets(
            devices = devices,
            isPaused = false,
            selectedDeviceMacs = setOf("01", "02", "03", "04"),
            showHiddenDevices = false,
        )

        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), result)
    }

    @Test
    fun resolveSoundSyncUnicastTargets_includesSelectedHiddenDeviceWhenShowHiddenIsTrue() {
        val devices = listOf(
            deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTED, isHidden = true),
        )

        val result = resolveSoundSyncUnicastTargets(
            devices = devices,
            isPaused = false,
            selectedDeviceMacs = setOf("01"),
            showHiddenDevices = true,
        )

        assertEquals(listOf(SoundSyncUnicastTarget("192.168.1.10")), result)
    }

    @Test
    fun resolveSoundSyncUnicastTargets_returnsEmptyListWhenSelectionIsEmptyEvenIfPausedOrOffline() {
        val devices = listOf(
            deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTED),
        )

        listOf(false, true).forEach { paused ->
            val result = resolveSoundSyncUnicastTargets(
                devices = devices,
                isPaused = paused,
                selectedDeviceMacs = emptySet(),
                showHiddenDevices = false,
            )
            assertEquals(emptyList(), result, "paused=$paused")
        }
    }

    @Test
    fun resolveSoundSyncUnicastTargets_returnsNullWhenPausedWithSelection() {
        val devices = listOf(
            deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.DISCONNECTED),
        )

        val result = resolveSoundSyncUnicastTargets(
            devices = devices,
            isPaused = true,
            selectedDeviceMacs = setOf("01"),
            showHiddenDevices = false,
        )

        assertNull(result)
    }

    @Test
    fun resolveSoundSyncUnicastTargets_returnsNullWhenNoVisibleDeviceIsOnlineWithSelection() {
        val cases = listOf(
            listOf(
                deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTING),
                deviceWithState(mac = "02", address = "192.168.1.11", status = WebsocketStatus.DISCONNECTED),
            ),
            listOf(
                deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.DISCONNECTED),
                deviceWithState(
                    mac = "02",
                    address = "192.168.1.11",
                    status = WebsocketStatus.CONNECTED,
                    isHidden = true,
                ),
            ),
            emptyList(),
        )

        cases.forEach { devices ->
            assertNull(
                resolveSoundSyncUnicastTargets(
                    devices = devices,
                    isPaused = false,
                    selectedDeviceMacs = setOf("01"),
                    showHiddenDevices = false,
                ),
                "devices=$devices",
            )
        }
    }

    @Test
    fun resolveSoundSyncSelectedOnlineDevices_filtersOnlineVisibleSelectedDevices() {
        val online = deviceWithState(mac = "01", address = "192.168.1.10", status = WebsocketStatus.CONNECTED)
        val offline = deviceWithState(mac = "02", address = "192.168.1.11", status = WebsocketStatus.DISCONNECTED)
        val hidden = deviceWithState(
            mac = "03",
            address = "192.168.1.12",
            status = WebsocketStatus.CONNECTED,
            isHidden = true,
        )
        val unselected = deviceWithState(mac = "04", address = "192.168.1.13", status = WebsocketStatus.CONNECTED)

        val result = resolveSoundSyncSelectedOnlineDevices(
            devices = listOf(online, offline, hidden, unselected),
            selectedDeviceMacs = setOf("01", "02", "03"),
            showHiddenDevices = false,
        )

        assertEquals(listOf(online), result)
    }

    private fun deviceWithState(
        mac: String,
        address: String,
        status: WebsocketStatus,
        isHidden: Boolean = false,
    ): DeviceWithState = DeviceWithState(
        device = Device(
            macAddress = mac,
            address = address,
            isHidden = isHidden,
        ),
        websocketStatus = status,
    )
}
