package ca.cgagnier.wlednativeandroid.service.soundsync

import ca.cgagnier.wlednativeandroid.service.DeviceConnectionManager
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull

/**
 * Returns the online, visible devices from [devices] whose MAC address is in [selectedDeviceMacs].
 */
fun resolveSoundSyncSelectedOnlineDevices(
    devices: List<DeviceWithState>,
    selectedDeviceMacs: Set<String>,
    showHiddenDevices: Boolean,
): List<DeviceWithState> {
    if (selectedDeviceMacs.isEmpty()) return emptyList()
    return devices.filter {
        (showHiddenDevices || !it.device.isHidden) &&
            it.isOnline &&
            it.device.macAddress in selectedDeviceMacs
    }
}

/**
 * Resolves the list of distinct `(address, port)` targets for unicast Sound Sync from [devices].
 *
 * Returns an empty list when [selectedDeviceMacs] is empty, and `null` when [isPaused] is `true`
 * or when no visible device is online (including while connections are resuming after returning
 * to the foreground), so callers keep their last active target list instead of clearing it during
 * reconnects.
 */
fun resolveSoundSyncUnicastTargets(
    devices: List<DeviceWithState>,
    isPaused: Boolean,
    selectedDeviceMacs: Set<String>,
    showHiddenDevices: Boolean,
    deviceConfigs: Map<String, SoundSyncDeviceConfig> = emptyMap(),
): List<SoundSyncUnicastTarget>? {
    if (selectedDeviceMacs.isEmpty()) return emptyList()
    if (isPaused) return null
    val visibleDevices = devices.filter { showHiddenDevices || !it.device.isHidden }
    if (visibleDevices.none { it.isOnline }) return null
    return visibleDevices
        .asSequence()
        .filter { it.isOnline && it.device.macAddress in selectedDeviceMacs }
        .map { device ->
            val port = deviceConfigs[device.device.macAddress]?.port ?: UdpSoundSyncPacket.DEFAULT_PORT
            SoundSyncUnicastTarget(address = device.device.address, port = port)
        }
        .distinct()
        .toList()
}

/**
 * Emits distinct lists of online `(address, port)` targets matching [selectedDeviceMacs] for
 * unicast Sound Sync. Previous targets are preserved while [DeviceConnectionManager.isPaused]
 * is true or while no visible device is online, unless [selectedDeviceMacs] is empty.
 */
fun DeviceConnectionManager.soundSyncUnicastTargets(
    selectedDeviceMacs: Flow<Set<String>>,
    showHiddenDevices: Flow<Boolean>,
    deviceConfigs: StateFlow<Map<String, SoundSyncDeviceConfig>>,
): Flow<List<SoundSyncUnicastTarget>> = combine(
    allDevicesWithState,
    isPaused,
    selectedDeviceMacs,
    showHiddenDevices,
    deviceConfigs,
) { devices, paused, selectedMacs, showHidden, configs ->
    resolveSoundSyncUnicastTargets(
        devices = devices,
        isPaused = paused,
        selectedDeviceMacs = selectedMacs,
        showHiddenDevices = showHidden,
        deviceConfigs = configs,
    )
}.filterNotNull().distinctUntilChanged()

/**
 * Emits lists of currently online selected devices so callers can trigger debounced config
 * refreshes when targets change or previously offline targets come back online.
 */
fun DeviceConnectionManager.soundSyncSelectedOnlineDevices(
    selectedDeviceMacs: Flow<Set<String>>,
    showHiddenDevices: Flow<Boolean>,
): Flow<List<DeviceWithState>> = combine(
    allDevicesWithState,
    selectedDeviceMacs,
    showHiddenDevices,
) { devices, selectedMacs, showHidden ->
    resolveSoundSyncSelectedOnlineDevices(
        devices = devices,
        selectedDeviceMacs = selectedMacs,
        showHiddenDevices = showHidden,
    )
}.distinctUntilChangedBy { list -> list.map { it.device.macAddress to it.device.address } }

/**
 * Returns the current list of online `(address, port)` targets matching [selectedDeviceMacs] for
 * unicast Sound Sync, or an empty list if none qualify or targets are currently paused or offline.
 */
fun DeviceConnectionManager.currentSoundSyncUnicastTargets(
    selectedDeviceMacs: Set<String>,
    showHiddenDevices: Boolean,
    deviceConfigs: Map<String, SoundSyncDeviceConfig> = emptyMap(),
): List<SoundSyncUnicastTarget> = resolveSoundSyncUnicastTargets(
    devices = allDevicesWithState.value,
    isPaused = isPaused.value,
    selectedDeviceMacs = selectedDeviceMacs,
    showHiddenDevices = showHiddenDevices,
    deviceConfigs = deviceConfigs,
) ?: emptyList()
