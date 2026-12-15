package ca.cgagnier.wlednativeandroid.ui.homeScreen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionState
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldScope
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.LocalListDetailSceneScope
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import ca.cgagnier.wlednativeandroid.model.AP_MODE_MAC_ADDRESS
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.service.websocket.getApModeDeviceWithState
import ca.cgagnier.wlednativeandroid.ui.NavigationEvent
import ca.cgagnier.wlednativeandroid.ui.components.LocalActiveSoundSyncTargets
import ca.cgagnier.wlednativeandroid.ui.homeScreen.detail.DeviceDetail
import ca.cgagnier.wlednativeandroid.ui.homeScreen.deviceAdd.DeviceAdd
import ca.cgagnier.wlednativeandroid.ui.homeScreen.deviceEdit.DeviceEdit
import ca.cgagnier.wlednativeandroid.ui.homeScreen.list.DeviceList
import ca.cgagnier.wlednativeandroid.ui.homeScreen.list.DeviceListActions
import ca.cgagnier.wlednativeandroid.ui.homeScreen.list.DeviceWebsocketListViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.androidx.compose.koinViewModel
import android.view.PointerIcon as AndroidPointerIcon

private val MULTI_PANE_SPACER_SIZE = 16.dp
private val DEFAULT_LIST_PANE_WIDTH = 400.dp
private val DETAIL_PANE_PREFERRED_WIDTH = 340.dp
private val EXTRA_PANE_PREFERRED_WIDTH = 360.dp
private val MIN_PANE_WIDTH = 280.dp

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val LIST_DETAIL_EXPANSION_KEY = ThreePaneScaffoldValue(
    primary = PaneAdaptedValue.Expanded,
    secondary = PaneAdaptedValue.Expanded,
    tertiary = PaneAdaptedValue.Hidden,
)

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private val DETAIL_EXTRA_EXPANSION_KEY = ThreePaneScaffoldValue(
    primary = PaneAdaptedValue.Expanded,
    secondary = PaneAdaptedValue.Hidden,
    tertiary = PaneAdaptedValue.Expanded,
)

@Serializable
internal data object DeviceListPaneKey : NavKey

@Serializable
internal data class DeviceDetailPaneKey(val macAddress: String) : NavKey

@Serializable
internal data class DeviceEditPaneKey(val macAddress: String) : NavKey

@Composable
fun DeviceListDetail(
    modifier: Modifier = Modifier,
    initialDeviceMacAddress: NavigationEvent? = null,
    actions: DeviceListDetailActions,
    viewModel: DeviceListDetailViewModel = koinViewModel(),
    deviceWebsocketListViewModel: DeviceWebsocketListViewModel = koinViewModel(),
) {
    val coroutineScope = rememberCoroutineScope()
    val paneBackStack = rememberNavBackStack(DeviceListPaneKey)
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val localNetworkPermission = rememberLocalNetworkPermissionController(
        onPermissionGranted = {
            deviceWebsocketListViewModel.refreshOfflineDevices()
            viewModel.onLocalNetworkPermissionGranted()
        },
    )

    LaunchedEffect(initialDeviceMacAddress) {
        if (initialDeviceMacAddress != null) {
            paneBackStack.navigateToDeviceDetail(initialDeviceMacAddress.macAddress)
        }
    }

    val devices by deviceWebsocketListViewModel.allDevicesWithState.collectAsStateWithLifecycle()
    val selectedMacAddress = paneBackStack.selectedDeviceMacAddress()
    val selectedDevice = rememberSelectedDevice(devices, selectedMacAddress)
    ClearDeletedDeviceSelectionEffect(paneBackStack, selectedMacAddress, selectedDevice)
    val showSoundSync by deviceWebsocketListViewModel.soundSyncBetaEnabled.collectAsStateWithLifecycle()
    val activeSoundSyncTargets by deviceWebsocketListViewModel.activeSoundSyncTargets.collectAsStateWithLifecycle()
    val isWLEDCaptivePortal by viewModel.isWLEDCaptivePortal.collectAsStateWithLifecycle()
    val isAddDeviceDialogVisible by viewModel.isAddDeviceDialogVisible.collectAsStateWithLifecycle()

    val listActions = rememberDeviceListActions(
        paneBackStack = paneBackStack,
        viewModel = viewModel,
        openSoundSync = actions.openSoundSync,
        requestLocalNetworkAccess = localNetworkPermission.requestLocalNetworkAccess,
        drawerState = drawerState,
    )
    val paneData = DeviceListPaneData(
        devices = devices,
        selectedDevice = selectedDevice,
        isWLEDCaptivePortal = isWLEDCaptivePortal,
        isLocalNetworkDenied = localNetworkPermission.isDenied,
        listActions = listActions,
        openFirmwareBrowser = actions.openFirmwareBrowser,
    )

    CompositionLocalProvider(LocalActiveSoundSyncTargets provides activeSoundSyncTargets) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen,
            drawerContent = {
                ModalDrawerSheet {
                    DrawerSheetContent(coroutineScope, drawerState, showSoundSync, viewModel, actions)
                }
            },
        ) {
            DeviceListDetailPanes(modifier = modifier, paneBackStack = paneBackStack, paneData = paneData)
            BackHandler(enabled = drawerState.isOpen) {
                coroutineScope.launch { drawerState.close() }
            }
        }
        if (isAddDeviceDialogVisible) {
            DeviceAdd(onDismissRequest = { viewModel.hideAddDeviceDialog() })
        }
    }
}

@Composable
private fun rememberDeviceListActions(
    paneBackStack: NavBackStack<NavKey>,
    viewModel: DeviceListDetailViewModel,
    openSoundSync: () -> Unit,
    requestLocalNetworkAccess: () -> Unit,
    drawerState: DrawerState,
): DeviceListActions {
    val coroutineScope = rememberCoroutineScope()
    return remember(paneBackStack, coroutineScope, viewModel, openSoundSync, requestLocalNetworkAccess, drawerState) {
        DeviceListActions(
            onItemClick = { device -> paneBackStack.selectDevice(device.device.macAddress) },
            onAddDevice = { viewModel.showAddDeviceDialog() },
            onOpenSoundSync = openSoundSync,
            onShowHiddenDevices = { viewModel.toggleShowHiddenDevices() },
            onRequestLocalNetworkAccess = requestLocalNetworkAccess,
            onRefresh = { viewModel.startDiscoveryServiceTimed() },
            onItemEdit = { device -> paneBackStack.navigateToDeviceEdit(device.device.macAddress) },
            onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
        )
    }
}

private class DeviceListPaneData(
    val devices: List<DeviceWithState>,
    val selectedDevice: DeviceWithState?,
    val isWLEDCaptivePortal: Boolean,
    val isLocalNetworkDenied: Boolean,
    val listActions: DeviceListActions,
    val openFirmwareBrowser: (String) -> Unit,
)

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun DeviceListDetailPanes(
    paneBackStack: NavBackStack<NavKey>,
    paneData: DeviceListPaneData,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    var scaffoldWidthPx by remember { mutableIntStateOf(0) }
    val listWidthTracker = remember { PaneWidthTracker() }
    val detailWidthTracker = remember { PaneWidthTracker() }
    val paneDataState = rememberUpdatedState(paneData)
    val isEditOpen = paneBackStack.lastOrNull() is DeviceEditPaneKey
    val listDetailStrategy = rememberDeviceListDetailStrategy(
        isEditOpen = isEditOpen,
        scaffoldWidthPx = scaffoldWidthPx,
        listWidthTracker = listWidthTracker,
        detailWidthTracker = detailWidthTracker,
    )
    val listPreferredWidth = listWidthTracker.userResizedWidthPx
        ?.let { resizedPx -> with(density) { resizedPx.toDp() } }
        ?: DEFAULT_LIST_PANE_WIDTH

    Scaffold { innerPadding ->
        NavDisplay(
            backStack = paneBackStack,
            onBack = { paneBackStack.popPane() },
            sceneStrategies = listOf(listDetailStrategy),
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .onSizeChanged {
                    listWidthTracker.scaffoldWidthPx = it.width
                    detailWidthTracker.scaffoldWidthPx = it.width
                    scaffoldWidthPx = it.width
                },
            entryProvider = createDevicePaneEntryProvider(
                paneBackStack = paneBackStack,
                paneDataState = paneDataState,
                listPreferredWidth = listPreferredWidth,
                listWidthTracker = listWidthTracker,
                detailWidthTracker = detailWidthTracker,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private fun createDevicePaneEntryProvider(
    paneBackStack: NavBackStack<NavKey>,
    paneDataState: State<DeviceListPaneData>,
    listPreferredWidth: Dp,
    listWidthTracker: PaneWidthTracker,
    detailWidthTracker: PaneWidthTracker,
) = entryProvider<NavKey> {
    entry<DeviceListPaneKey>(
        metadata = ListDetailSceneStrategy.listPane(
            detailPlaceholder = { SelectDeviceView() },
        ) + ListDetailSceneStrategy.preferredPaneSize(width = listPreferredWidth),
    ) {
        val currentPaneData = paneDataState.value
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { listWidthTracker.onPaneMeasured(it.width) },
        ) {
            DeviceList(
                selectedDevice = currentPaneData.selectedDevice,
                isWLEDCaptivePortal = currentPaneData.isWLEDCaptivePortal,
                isLocalNetworkDenied = currentPaneData.isLocalNetworkDenied,
                actions = currentPaneData.listActions,
            )
        }
    }
    entry<DeviceDetailPaneKey>(
        clazzContentKey = { "DeviceDetailPane" },
        metadata = ListDetailSceneStrategy.detailPane() +
            ListDetailSceneStrategy.preferredPaneSize(width = DETAIL_PANE_PREFERRED_WIDTH),
    ) { key ->
        val currentPaneData = paneDataState.value
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { detailWidthTracker.onPaneMeasured(it.width) },
        ) {
            DeviceDetailPaneEntry(
                macAddress = key.macAddress,
                devices = currentPaneData.devices,
                paneBackStack = paneBackStack,
            )
        }
    }
    entry<DeviceEditPaneKey>(
        clazzContentKey = { "DeviceEditPane" },
        metadata = ListDetailSceneStrategy.extraPane() +
            ListDetailSceneStrategy.preferredPaneSize(width = EXTRA_PANE_PREFERRED_WIDTH),
    ) { key ->
        val currentPaneData = paneDataState.value
        val device = rememberSelectedDevice(currentPaneData.devices, key.macAddress)
        if (device != null) {
            DeviceEdit(
                device = device,
                canNavigateBack = true,
                navigateUp = { paneBackStack.closeDeviceEdit() },
                onBrowseVersions = { macAddress -> currentPaneData.openFirmwareBrowser(macAddress) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun DeviceDetailPaneEntry(
    macAddress: String,
    devices: List<DeviceWithState>,
    paneBackStack: NavBackStack<NavKey>,
) {
    val device = rememberSelectedDevice(devices, macAddress)
    val isListPaneVisible = LocalListDetailSceneScope.current
        ?.scaffoldTransitionScope
        ?.scaffoldStateTransition
        ?.targetState
        ?.get(ListDetailPaneScaffoldRole.List) == PaneAdaptedValue.Expanded

    if (device != null) {
        DeviceDetail(
            device = device,
            onItemEdit = { paneBackStack.toggleDeviceEdit(device.device.macAddress) },
            canNavigateBack = !isListPaneVisible && paneBackStack.size > 1,
            navigateUp = { paneBackStack.popPane() },
        )
    } else {
        SelectDeviceView()
    }
}

internal fun NavBackStack<NavKey>.selectedDeviceMacAddress(): String? = when (val top = lastOrNull()) {
    is DeviceEditPaneKey -> top.macAddress
    is DeviceDetailPaneKey -> top.macAddress
    else -> null
}

internal fun NavBackStack<NavKey>.selectDevice(macAddress: String) {
    if (lastOrNull() is DeviceEditPaneKey && macAddress != AP_MODE_MAC_ADDRESS) {
        navigateToDeviceEdit(macAddress)
    } else {
        navigateToDeviceDetail(macAddress)
    }
}

internal fun NavBackStack<NavKey>.navigateToDeviceDetail(macAddress: String) {
    val target = DeviceDetailPaneKey(macAddress)
    if (lastOrNull() == target) return
    clearSelection()
    add(target)
}

internal fun NavBackStack<NavKey>.navigateToDeviceEdit(macAddress: String) {
    val editTarget = DeviceEditPaneKey(macAddress)
    if (lastOrNull() == editTarget) return
    val detailTarget = DeviceDetailPaneKey(macAddress)
    if (getOrNull(1) != detailTarget) {
        clearSelection()
        add(detailTarget)
    } else {
        while (size > 2) removeAt(lastIndex)
    }
    add(editTarget)
}

internal fun NavBackStack<NavKey>.toggleDeviceEdit(macAddress: String) {
    if (lastOrNull() == DeviceEditPaneKey(macAddress)) {
        closeDeviceEdit()
    } else {
        navigateToDeviceEdit(macAddress)
    }
}

internal fun NavBackStack<NavKey>.closeDeviceEdit() {
    if (lastOrNull() is DeviceEditPaneKey) {
        removeAt(lastIndex)
    }
}

internal fun NavBackStack<NavKey>.popPane() {
    if (size > 1) {
        removeAt(lastIndex)
    }
}

internal fun NavBackStack<NavKey>.clearSelection() {
    while (size > 1) {
        removeAt(lastIndex)
    }
}

@Composable
private fun ClearDeletedDeviceSelectionEffect(
    paneBackStack: NavBackStack<NavKey>,
    selectedMacAddress: String?,
    selectedDevice: DeviceWithState?,
) {
    var wasDeviceResolved by remember(selectedMacAddress) { mutableStateOf(false) }
    LaunchedEffect(selectedMacAddress, selectedDevice) {
        if (selectedDevice != null) {
            wasDeviceResolved = true
        } else if (wasDeviceResolved && selectedMacAddress != null) {
            paneBackStack.clearSelection()
        }
    }
}

@Composable
private fun rememberSelectedDevice(
    devices: List<DeviceWithState>,
    selectedDeviceMacAddress: String?,
): DeviceWithState? = remember(devices, selectedDeviceMacAddress) {
    if (selectedDeviceMacAddress == AP_MODE_MAC_ADDRESS) {
        return@remember getApModeDeviceWithState()
    }
    devices.firstOrNull { it.device.macAddress == selectedDeviceMacAddress }
}

@Composable
private fun DrawerSheetContent(
    coroutineScope: CoroutineScope,
    drawerState: DrawerState,
    showSoundSync: Boolean,
    viewModel: DeviceListDetailViewModel,
    actions: DeviceListDetailActions,
) {
    val showHiddenDevices by viewModel.showHiddenDevices.collectAsStateWithLifecycle()
    DrawerContent(
        showHiddenDevices = showHiddenDevices,
        showSoundSync = showSoundSync,
        actions = DrawerActions(
            addDevice = {
                coroutineScope.launch {
                    viewModel.showAddDeviceDialog()
                    drawerState.close()
                }
            },
            toggleShowHiddenDevices = {
                coroutineScope.launch {
                    viewModel.toggleShowHiddenDevices()
                    drawerState.close()
                }
            },
            openSettings = {
                coroutineScope.launch {
                    actions.openSettings()
                    drawerState.close()
                }
            },
            openSoundSync = {
                coroutineScope.launch {
                    actions.openSoundSync()
                    drawerState.close()
                }
            },
            openChangelogs = {
                coroutineScope.launch {
                    actions.openChangelogs()
                    drawerState.close()
                }
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun rememberDeviceListDetailStrategy(
    isEditOpen: Boolean,
    scaffoldWidthPx: Int,
    listWidthTracker: PaneWidthTracker,
    detailWidthTracker: PaneWidthTracker,
): ListDetailSceneStrategy<NavKey> {
    val directive = rememberDeviceScaffoldDirective(isEditOpen = isEditOpen)
    val isTwoPane = directive.maxHorizontalPartitions == 2
    val isDetailExtraTwoPane = isEditOpen && isTwoPane
    listWidthTracker.trackMeasuredWidth = isTwoPane && !isEditOpen
    detailWidthTracker.trackMeasuredWidth = isDetailExtraTwoPane
    val paneExpansionState = rememberClampedPaneExpansionState(
        widthTracker = if (isDetailExtraTwoPane) detailWidthTracker else listWidthTracker,
        expansionKeyProvider = if (isDetailExtraTwoPane) DETAIL_EXTRA_EXPANSION_KEY else LIST_DETAIL_EXPANSION_KEY,
        scaffoldWidthPx = scaffoldWidthPx,
        canResizeTwoPane = isTwoPane,
    )
    val dragHandle: @Composable ThreePaneScaffoldScope.(PaneExpansionState) -> Unit = remember {
        { state -> PaneResizeDragHandle(paneExpansionState = state) }
    }
    return rememberListDetailSceneStrategy(
        backNavigationBehavior = if (isEditOpen) {
            BackNavigationBehavior.PopUntilCurrentDestinationChange
        } else {
            BackNavigationBehavior.PopUntilScaffoldValueChange
        },
        directive = directive,
        paneExpansionState = paneExpansionState,
        paneExpansionDragHandle = dragHandle,
    )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun rememberDeviceScaffoldDirective(isEditOpen: Boolean): PaneScaffoldDirective {
    val baseDirective = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    val maxHorizontalPartitions = if (!isEditOpen) {
        baseDirective.maxHorizontalPartitions.coerceAtMost(2)
    } else {
        baseDirective.maxHorizontalPartitions
    }
    return baseDirective.copy(
        maxHorizontalPartitions = maxHorizontalPartitions,
        horizontalPartitionSpacerSize = if (maxHorizontalPartitions > 1) MULTI_PANE_SPACER_SIZE else 0.dp,
    )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun rememberClampedPaneExpansionState(
    widthTracker: PaneWidthTracker,
    expansionKeyProvider: ThreePaneScaffoldValue,
    scaffoldWidthPx: Int,
    canResizeTwoPane: Boolean,
): PaneExpansionState {
    val density = LocalDensity.current
    val minPaneWidthPx = with(density) { MIN_PANE_WIDTH.roundToPx() }
    val minRemainingWidthPx = with(density) { (MIN_PANE_WIDTH + MULTI_PANE_SPACER_SIZE).roundToPx() }
    val halfSpacerPx = with(density) { MULTI_PANE_SPACER_SIZE.roundToPx() / 2 }
    val paneExpansionState = rememberPaneExpansionState(
        keyProvider = expansionKeyProvider,
        consumeDragDelta = { delta ->
            widthTracker.clampDragDelta(delta, minPaneWidthPx, minRemainingWidthPx, halfSpacerPx)
        },
    )
    LaunchedEffect(scaffoldWidthPx, expansionKeyProvider, canResizeTwoPane, minPaneWidthPx, minRemainingWidthPx) {
        if (canResizeTwoPane && !paneExpansionState.isUnspecified()) {
            widthTracker.clampedWidthForWindow(minPaneWidthPx, minRemainingWidthPx)?.let { clampedWidth ->
                widthTracker.firstPaneWidthPx = clampedWidth
                widthTracker.userResizedWidthPx = clampedWidth
                paneExpansionState.setFirstPaneWidth(clampedWidth)
            }
        }
    }
    return paneExpansionState
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun ThreePaneScaffoldScope.PaneResizeDragHandle(paneExpansionState: PaneExpansionState) {
    val interactionSource = remember { MutableInteractionSource() }
    VerticalDragHandle(
        modifier = Modifier
            .paneExpansionDraggable(
                state = paneExpansionState,
                minTouchTargetSize = LocalMinimumInteractiveComponentSize.current,
                interactionSource = interactionSource,
            )
            .pointerHoverIcon(PointerIcon(AndroidPointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW)),
        interactionSource = interactionSource,
    )
}

internal class PaneWidthTracker(
    var scaffoldWidthPx: Int = 0,
    var firstPaneWidthPx: Int = 0,
    var userResizedWidthPx: Int? = null,
    var trackMeasuredWidth: Boolean = true,
) {
    fun onPaneMeasured(widthPx: Int) {
        if (trackMeasuredWidth) {
            firstPaneWidthPx = widthPx
        }
    }

    fun clampDragDelta(
        delta: Float,
        minFirstPaneWidthPx: Int,
        minRemainingWidthPx: Int,
        halfSpacerPx: Int = 0,
    ): Float {
        if (delta == 0f || scaffoldWidthPx <= 0 || firstPaneWidthPx <= 0) return delta
        val minWidth = minFirstPaneWidthPx.coerceAtMost(scaffoldWidthPx)
        val maxWidth = (scaffoldWidthPx - minRemainingWidthPx).coerceAtLeast(minWidth)
        val clampedDelta = if (delta < 0f) {
            val minDelta = (minWidth - firstPaneWidthPx).coerceAtMost(0).toFloat()
            delta.coerceIn(minDelta, 0f)
        } else {
            val maxDelta = (maxWidth - firstPaneWidthPx).coerceAtLeast(0).toFloat()
            delta.coerceIn(0f, maxDelta)
        }
        firstPaneWidthPx = (firstPaneWidthPx + halfSpacerPx + clampedDelta).toInt() - halfSpacerPx
        userResizedWidthPx = firstPaneWidthPx
        return clampedDelta
    }

    fun clampedWidthForWindow(minFirstPaneWidthPx: Int, minRemainingWidthPx: Int): Int? {
        if (scaffoldWidthPx <= 0 || firstPaneWidthPx <= 0) return null
        val minWidth = minFirstPaneWidthPx.coerceAtMost(scaffoldWidthPx)
        val maxWidth = (scaffoldWidthPx - minRemainingWidthPx).coerceAtLeast(minWidth)
        return firstPaneWidthPx.coerceIn(minWidth, maxWidth).takeIf { it != firstPaneWidthPx }
    }
}

data class DeviceListDetailActions(
    val openSettings: () -> Unit,
    val openSoundSync: () -> Unit = {},
    val openChangelogs: () -> Unit = {},
    val openFirmwareBrowser: (String) -> Unit = {},
)
