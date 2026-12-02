package ca.cgagnier.wlednativeandroid.ui.soundsync

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.byValue
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomAppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.cgagnier.wlednativeandroid.R
import ca.cgagnier.wlednativeandroid.service.soundsync.SoundSyncError
import ca.cgagnier.wlednativeandroid.service.soundsync.SoundSyncIconVisualizer
import ca.cgagnier.wlednativeandroid.service.soundsync.SoundSyncSendMode
import ca.cgagnier.wlednativeandroid.service.soundsync.UdpSoundSyncPacket
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.AgcMode
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.GainControl
import ca.cgagnier.wlednativeandroid.service.soundsync.dsp.SoundSyncProcessor
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.ui.components.DeviceInfoTwoRows
import ca.cgagnier.wlednativeandroid.ui.components.DevicePickerConfig
import ca.cgagnier.wlednativeandroid.ui.components.DevicePickerList
import ca.cgagnier.wlednativeandroid.ui.components.DeviceSelectionMode
import ca.cgagnier.wlednativeandroid.ui.components.LocalActiveSoundSyncTargets
import ca.cgagnier.wlednativeandroid.ui.theme.currentIsDarkTheme
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.HolidayTopBar
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.holidayCardColors
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.holidayParticles
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayButtonDecoration
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayCardDecoration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.androidx.compose.koinViewModel
import kotlin.math.roundToInt

private const val CHART_HEIGHT_DP = 120
private const val CHANNEL_MAX_VALUE = 255f
private const val BAR_GAP_RATIO = 0.15f
private const val MAX_PORT_DIGITS = 5
private const val MAX_DISPLAYED_TARGET_DEVICES = 2
private const val DISABLED_ALPHA = 0.38f
private const val DESCRIPTION_CARD_SEED = 21
private const val ERROR_CARD_SEED = 22
private const val VISUALIZATION_CARD_SEED = 23
private const val GAIN_CARD_SEED = 24
private const val NETWORK_CARD_SEED = 25
private const val CHANGE_BUTTON_SEED = 201
private const val START_STOP_BUTTON_SEED = 202
private const val TOGGLE_BUTTON_SEED_BASE = 300
private const val PILL_CORNER_RADIUS_DP = 20
private const val CONNECTED_INNER_CORNER_RADIUS_DP = 8

/**
 * Callbacks invoked from [SoundSyncContent]. Grouped so [SoundSyncContent] stays stateless and
 * easy to render in Compose previews and screenshot tests.
 */
@Immutable
data class SoundSyncActions(
    val navigateUp: () -> Unit = {},
    val onStart: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onGainChanged: (Float) -> Unit = {},
    val onGainChangeFinished: () -> Unit = {},
    val onAgcEnabledChanged: (Boolean) -> Unit = {},
    val onAgcModeChanged: (AgcMode) -> Unit = {},
    val onSquelchChanged: (Int) -> Unit = {},
    val onSquelchChangeFinished: () -> Unit = {},
    val onSquelchStepped: (Int) -> Unit = {},
    val onSendModeChanged: (SoundSyncSendMode) -> Unit = {},
    val onSelectedDevicesChanged: (Set<String>) -> Unit = {},
    val onPortFocusLost: () -> Unit = {},
)

@Composable
fun SoundSyncScreen(navigateUp: () -> Unit, viewModel: SoundSyncViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        viewModel.refreshPermissionState()
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            permanentlyDenied = false
            viewModel.start()
        } else {
            val activity = context.findActivity()
            permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissionState()
        onPauseOrDispose { }
    }

    if (uiState.hasRecordAudioPermission && permanentlyDenied) {
        permanentlyDenied = false
    }

    val actions = rememberSoundSyncActions(
        navigateUp = navigateUp,
        viewModel = viewModel,
        hasRecordAudioPermission = uiState.hasRecordAudioPermission,
        permanentlyDenied = permanentlyDenied,
        requestPermissions = { permissionLauncher.launch(requiredPermissions()) },
    )

    SoundSyncContent(
        uiState = uiState,
        portState = viewModel.portState,
        permanentlyDenied = permanentlyDenied,
        latestPacketFlow = viewModel.latestPacket,
        actions = actions,
    )
}

@Composable
private fun rememberSoundSyncActions(
    navigateUp: () -> Unit,
    viewModel: SoundSyncViewModel,
    hasRecordAudioPermission: Boolean,
    permanentlyDenied: Boolean,
    requestPermissions: () -> Unit,
): SoundSyncActions {
    val context = LocalContext.current
    return remember(navigateUp, viewModel, hasRecordAudioPermission, permanentlyDenied, context, requestPermissions) {
        SoundSyncActions(
            navigateUp = navigateUp,
            onStart = {
                if (!hasRecordAudioPermission) {
                    if (permanentlyDenied) openAppSettings(context) else requestPermissions()
                } else {
                    viewModel.start()
                }
            },
            onStop = { viewModel.stop() },
            onGainChanged = { viewModel.setGain(it) },
            onGainChangeFinished = { viewModel.saveGain() },
            onAgcEnabledChanged = { viewModel.setAgcEnabled(it) },
            onAgcModeChanged = { viewModel.setAgcMode(it) },
            onSquelchChanged = { viewModel.setSquelch(it) },
            onSquelchChangeFinished = { viewModel.saveSquelch() },
            onSquelchStepped = { viewModel.stepSquelch(it) },
            onSendModeChanged = { viewModel.setSendMode(it) },
            onSelectedDevicesChanged = { viewModel.setSelectedDeviceMacs(it) },
            onPortFocusLost = { viewModel.resetInvalidPort() },
        )
    }
}

@Composable
private fun SoundSyncTopBar(navigateUp: () -> Unit) {
    CenterAlignedTopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sound_sync))
                Surface(
                    modifier = Modifier.padding(start = 8.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(R.string.beta_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = navigateUp) {
                Icon(
                    painter = painterResource(R.drawable.baseline_arrow_back_24),
                    contentDescription = stringResource(R.string.description_back_button),
                )
            }
        },
    )
}

@Composable
fun SoundSyncContent(
    uiState: SoundSyncUiState,
    portState: TextFieldState = rememberTextFieldState(initialText = uiState.port.toString()),
    permanentlyDenied: Boolean = false,
    latestPacketFlow: StateFlow<UdpSoundSyncPacket> = remember { MutableStateFlow(UdpSoundSyncPacket()) },
    actions: SoundSyncActions = SoundSyncActions(),
) {
    CompositionLocalProvider(LocalActiveSoundSyncTargets provides uiState.activeSoundSyncTargets) {
        Scaffold(
            topBar = {
                HolidayTopBar {
                    SoundSyncTopBar(navigateUp = actions.navigateUp)
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .holidayParticles()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SoundSyncScrollBody(
                    uiState = uiState,
                    portState = portState,
                    permanentlyDenied = permanentlyDenied,
                    latestPacketFlow = latestPacketFlow,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun SoundSyncScrollBody(
    uiState: SoundSyncUiState,
    portState: TextFieldState,
    permanentlyDenied: Boolean,
    latestPacketFlow: StateFlow<UdpSoundSyncPacket>,
    actions: SoundSyncActions,
) {
    var showDevicePicker by rememberSaveable { mutableStateOf(false) }

    if (showDevicePicker) {
        SoundSyncDevicePickerDialog(
            uiState = uiState,
            onDismiss = { showDevicePicker = false },
            onConfirm = { selected ->
                actions.onSelectedDevicesChanged(selected)
                showDevicePicker = false
            },
        )
    }

    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .widthIn(0.dp, 1100.dp),
    ) {
        DescriptionCard {
            SectionDivider()
            TargetDevicesSection(
                sendMode = uiState.sendMode,
                selectedDevices = uiState.selectedDevices,
                hasVisibleDevices = uiState.visibleDevices.isNotEmpty(),
                onOpenPicker = { showDevicePicker = true },
            )
            Spacer(modifier = Modifier.height(16.dp))
            StartStopControls(
                uiState = uiState,
                permanentlyDenied = permanentlyDenied,
                onStart = actions.onStart,
                onStop = actions.onStop,
            )
        }
        uiState.error?.let { ErrorCard(it) }
        if (uiState.isRunning) {
            VisualizationCard(latestPacketFlow = latestPacketFlow)
        }
        GainCard(uiState = uiState, actions = actions)
        NetworkCard(
            sendMode = uiState.sendMode,
            portState = portState,
            isRunning = uiState.isRunning,
            onSendModeChanged = actions.onSendModeChanged,
            onPortFocusLost = actions.onPortFocusLost,
        )
    }
}

@Composable
private fun DescriptionCard(content: @Composable ColumnScope.() -> Unit) {
    SoundSyncCard(seed = DESCRIPTION_CARD_SEED, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.baseline_graphic_eq_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = stringResource(R.string.sound_sync_description),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.sound_sync_beta_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        content()
    }
}

@Composable
private fun ErrorCard(error: SoundSyncError) {
    val messageResId = when (error) {
        SoundSyncError.PERMISSION_REQUIRED -> R.string.sound_sync_error_permission
        SoundSyncError.CAPTURE_FAILED -> R.string.sound_sync_error_capture
    }
    SoundSyncCard(seed = ERROR_CARD_SEED) {
        Text(
            text = stringResource(R.string.sound_sync_error, stringResource(messageResId)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun SoundSyncCard(
    modifier: Modifier = Modifier,
    seed: Int = DESCRIPTION_CARD_SEED,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .winterHolidayCardDecoration(seed = seed),
        colors = holidayCardColors(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = horizontalAlignment,
            content = content,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun GainCard(uiState: SoundSyncUiState, actions: SoundSyncActions) {
    SoundSyncCard(seed = GAIN_CARD_SEED) {
        GainSection(
            displayedGain = uiState.displayedGain,
            agcEnabled = uiState.agcEnabled,
            onGainChanged = actions.onGainChanged,
            onGainChangeFinished = actions.onGainChangeFinished,
        )
        SectionDivider()
        AgcModeSection(
            agcEnabled = uiState.agcEnabled,
            agcMode = uiState.agcMode,
            onAgcEnabledChanged = actions.onAgcEnabledChanged,
            onAgcModeChanged = actions.onAgcModeChanged,
        )
        SectionDivider()
        SquelchSection(
            squelch = uiState.squelch,
            onSquelchChanged = actions.onSquelchChanged,
            onSquelchChangeFinished = actions.onSquelchChangeFinished,
            onSquelchStepped = actions.onSquelchStepped,
        )
    }
}

@Composable
private fun GainSection(
    displayedGain: Float,
    agcEnabled: Boolean,
    onGainChanged: (Float) -> Unit,
    onGainChangeFinished: () -> Unit,
) {
    val animatedAgcGain by animateFloatAsState(
        targetValue = displayedGain,
        label = "agcGainSlider",
    )
    val sliderGain = if (agcEnabled) animatedAgcGain else displayedGain
    val gainRange = 0f..GainControl.MAX_MANUAL_GAIN
    val sliderState = remember(gainRange) {
        SliderState(value = sliderGain, trackRange = gainRange)
    }
    sliderState.value = sliderGain
    val gainLabel = stringResource(R.string.sound_sync_gain)
    val gainValueText = stringResource(R.string.sound_sync_gain_value, displayedGain)

    SectionTitle(gainLabel)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Slider(
            state = sliderState,
            onValueChange = onGainChanged,
            onValueChangeFinished = onGainChangeFinished,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = gainLabel
                    stateDescription = gainValueText
                },
            enabled = !agcEnabled,
        )
        Text(
            text = gainValueText,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun AgcModeSection(
    agcEnabled: Boolean,
    agcMode: AgcMode,
    onAgcEnabledChanged: (Boolean) -> Unit,
    onAgcModeChanged: (AgcMode) -> Unit,
) {
    val modes = AgcMode.entries
    var animateVisibility by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = agcEnabled,
                role = Role.Switch,
                onValueChange = {
                    animateVisibility = true
                    onAgcEnabledChanged(it)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            SectionTitle(stringResource(R.string.sound_sync_agc))
            Text(
                text = stringResource(R.string.sound_sync_agc_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = agcEnabled, onCheckedChange = null)
    }
    AnimatedVisibility(
        visible = agcEnabled,
        enter = if (animateVisibility) fadeIn() + expandVertically() else EnterTransition.None,
        exit = if (animateVisibility) fadeOut() + shrinkVertically() else ExitTransition.None,
    ) {
        Column {
            Spacer(modifier = Modifier.height(12.dp))
            SegmentedModeRow(
                modes = modes,
                selectedMode = agcMode,
                onModeSelected = onAgcModeChanged,
                labelResId = { it.labelResId() },
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(agcMode.descriptionResId()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun <T> SegmentedModeRow(
    modes: List<T>,
    selectedMode: T,
    onModeSelected: (T) -> Unit,
    labelResId: (T) -> Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        modes.forEachIndexed { index, mode ->
            val isChecked = selectedMode == mode
            val startCorner = if (isChecked || index == 0) {
                PILL_CORNER_RADIUS_DP.dp
            } else {
                CONNECTED_INNER_CORNER_RADIUS_DP.dp
            }
            val endCorner = if (isChecked || index == modes.lastIndex) {
                PILL_CORNER_RADIUS_DP.dp
            } else {
                CONNECTED_INNER_CORNER_RADIUS_DP.dp
            }
            ToggleButton(
                checked = isChecked,
                onCheckedChange = { checked -> if (checked) onModeSelected(mode) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier
                    .weight(1f)
                    .winterHolidayButtonDecoration(
                        seed = TOGGLE_BUTTON_SEED_BASE + index,
                        startCornerRadius = startCorner,
                        endCornerRadius = endCorner,
                        isFilledPrimary = isChecked,
                    )
                    .semantics { role = Role.RadioButton },
            ) {
                Text(
                    text = stringResource(labelResId(mode)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SquelchSection(
    squelch: Int,
    onSquelchChanged: (Int) -> Unit,
    onSquelchChangeFinished: () -> Unit,
    onSquelchStepped: (Int) -> Unit,
) {
    val squelchLabel = stringResource(R.string.sound_sync_squelch)
    val squelchRange = SoundSyncProcessor.MIN_SQUELCH.toFloat()..SoundSyncProcessor.MAX_SQUELCH.toFloat()
    val squelchSliderState = remember(squelchRange) {
        SliderState(value = squelch.toFloat(), trackRange = squelchRange)
    }
    squelchSliderState.value = squelch.toFloat()
    SectionTitle(squelchLabel)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onSquelchStepped(-1) },
            enabled = squelch > SoundSyncProcessor.MIN_SQUELCH,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.baseline_remove_24),
                contentDescription = stringResource(R.string.sound_sync_squelch_decrease),
            )
        }
        Slider(
            state = squelchSliderState,
            onValueChange = { onSquelchChanged(it.roundToInt()) },
            onValueChangeFinished = onSquelchChangeFinished,
            modifier = Modifier
                .weight(1f)
                .semantics {
                    contentDescription = squelchLabel
                },
        )
        IconButton(
            onClick = { onSquelchStepped(1) },
            enabled = squelch < SoundSyncProcessor.MAX_SQUELCH,
        ) {
            Icon(
                painter = painterResource(R.drawable.baseline_add_24),
                contentDescription = stringResource(R.string.sound_sync_squelch_increase),
            )
        }
        Text(
            text = squelch.toString(),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier
                .widthIn(min = 32.dp)
                .padding(start = 4.dp),
        )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.sound_sync_squelch_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val PortInputTransformation: InputTransformation = InputTransformation
    .byValue { _, proposed ->
        if (proposed.all { it.isDigit() }) proposed else proposed.filter { it.isDigit() }
    }
    .maxLengthTrim(MAX_PORT_DIGITS)

// TODO: Move delivery mode (and port) under an "Advanced" section later.
@Composable
private fun NetworkCard(
    sendMode: SoundSyncSendMode,
    portState: TextFieldState,
    isRunning: Boolean,
    onSendModeChanged: (SoundSyncSendMode) -> Unit,
    onPortFocusLost: () -> Unit,
) {
    SoundSyncCard(seed = NETWORK_CARD_SEED) {
        SendModeSection(
            sendMode = sendMode,
            onSendModeChanged = onSendModeChanged,
        )
        SectionDivider()
        PortSection(
            portState = portState,
            isRunning = isRunning,
            onPortFocusLost = onPortFocusLost,
        )
    }
}

@Composable
private fun SendModeSection(sendMode: SoundSyncSendMode, onSendModeChanged: (SoundSyncSendMode) -> Unit) {
    SectionTitle(stringResource(R.string.sound_sync_send_mode))
    Spacer(modifier = Modifier.height(8.dp))
    SegmentedModeRow(
        modes = SoundSyncSendMode.entries,
        selectedMode = sendMode,
        onModeSelected = onSendModeChanged,
        labelResId = { it.labelResId() },
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(sendMode.descriptionResId()),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PortSection(portState: TextFieldState, isRunning: Boolean, onPortFocusLost: () -> Unit) {
    val portLabel = stringResource(R.string.sound_sync_port)
    var isFocused by remember { mutableStateOf(false) }
    val isPortValid = isRunning || portState.text.toString().toValidPortOrNull() != null

    SectionTitle(portLabel)
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        state = portState,
        enabled = !isRunning,
        lineLimits = TextFieldLineLimits.SingleLine,
        isError = !isPortValid,
        placeholder = { Text(UdpSoundSyncPacket.DEFAULT_PORT.toString()) },
        inputTransformation = PortInputTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = portLabel }
            .onFocusChanged { focusState ->
                if (isFocused && !focusState.isFocused) onPortFocusLost()
                isFocused = focusState.isFocused
            },
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(
            if (isPortValid) R.string.sound_sync_port_description else R.string.sound_sync_port_error,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = if (isPortValid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
    )
}

private fun SoundSyncSendMode.labelResId(): Int = when (this) {
    SoundSyncSendMode.UNICAST -> R.string.sound_sync_send_mode_unicast
    SoundSyncSendMode.MULTICAST -> R.string.sound_sync_send_mode_multicast
}

private fun SoundSyncSendMode.descriptionResId(): Int = when (this) {
    SoundSyncSendMode.UNICAST -> R.string.sound_sync_send_mode_unicast_description
    SoundSyncSendMode.MULTICAST -> R.string.sound_sync_send_mode_multicast_description
}

private fun AgcMode.labelResId(): Int = when (this) {
    AgcMode.NORMAL -> R.string.sound_sync_agc_mode_normal
    AgcMode.VIVID -> R.string.sound_sync_agc_mode_vivid
    AgcMode.LAZY -> R.string.sound_sync_agc_mode_lazy
}

private fun AgcMode.descriptionResId(): Int = when (this) {
    AgcMode.NORMAL -> R.string.sound_sync_agc_mode_normal_description
    AgcMode.VIVID -> R.string.sound_sync_agc_mode_vivid_description
    AgcMode.LAZY -> R.string.sound_sync_agc_mode_lazy_description
}

@Composable
private fun VisualizationCard(latestPacketFlow: StateFlow<UdpSoundSyncPacket>) {
    val packet by latestPacketFlow.collectAsStateWithLifecycle()
    var frameTimeMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val startTimeMs = withInfiniteAnimationFrameMillis { it }
        while (true) {
            frameTimeMs = withInfiniteAnimationFrameMillis { it - startTimeMs }
        }
    }

    SoundSyncCard(seed = VISUALIZATION_CARD_SEED) {
        SectionTitle(stringResource(R.string.sound_sync_fft_visualization))
        Spacer(modifier = Modifier.height(8.dp))
        FftBarChart(
            fftChannelsProvider = { packet.fftResult },
            frameTimeMsProvider = { frameTimeMs },
            modifier = Modifier
                .fillMaxWidth()
                .height(CHART_HEIGHT_DP.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.sound_sync_sample_level),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        SampleLevelIndicator(
            sampleLevelProvider = { packet.sampleSmth },
            isPeakProvider = { packet.samplePeak },
            frameTimeMsProvider = { frameTimeMs },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
        )
    }
}

@Composable
private fun FftBarChart(
    fftChannelsProvider: () -> ByteArray,
    frameTimeMsProvider: () -> Long,
    modifier: Modifier = Modifier,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val lastDrawTimeMs = remember { LongArray(1) }
    val smoothedChannels = remember { FloatArray(UdpSoundSyncPacket.FFT_CHANNEL_COUNT) }

    Canvas(modifier = modifier) {
        val elapsedMs = frameTimeMsProvider()
        val deltaTimeMs = (elapsedMs - lastDrawTimeMs[0]).coerceAtLeast(0L).also {
            lastDrawTimeMs[0] = elapsedMs
        }
        val fftChannels = fftChannelsProvider()
        SoundSyncIconVisualizer.smoothFftChannels(
            fftChannels = fftChannels,
            deltaTimeMs = deltaTimeMs,
            smoothedOutput = smoothedChannels,
        )

        val barWidth = size.width / smoothedChannels.size
        val gap = barWidth * BAR_GAP_RATIO
        val actualBarWidth = barWidth - gap
        for (i in smoothedChannels.indices) {
            val barHeight = smoothedChannels[i] * size.height
            val left = i * barWidth + gap / 2f
            drawRect(
                color = barColor,
                topLeft = Offset(left, size.height - barHeight),
                size = Size(actualBarWidth, barHeight),
            )
        }
    }
}

@Composable
private fun SampleLevelIndicator(
    sampleLevelProvider: () -> Float,
    isPeakProvider: () -> Boolean,
    frameTimeMsProvider: () -> Long,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val lastDrawTimeMs = remember { LongArray(1) }
    val smoothedLevel = remember { FloatArray(1) }

    Canvas(modifier = modifier) {
        val elapsedMs = frameTimeMsProvider()
        val deltaTimeMs = (elapsedMs - lastDrawTimeMs[0]).coerceAtLeast(0L).also {
            lastDrawTimeMs[0] = elapsedMs
        }
        val targetLevel = sampleLevelProvider().coerceIn(0f, CHANNEL_MAX_VALUE)
        smoothedLevel[0] = SoundSyncIconVisualizer.smoothBarLevel(
            previous = smoothedLevel[0],
            target = targetLevel,
            isRunning = true,
            deltaTimeMs = deltaTimeMs,
        )

        drawRect(color = backgroundColor, topLeft = Offset.Zero, size = size)
        val levelColor = if (isPeakProvider()) errorColor else primaryColor
        val levelWidth = smoothedLevel[0] / CHANNEL_MAX_VALUE * size.width
        drawRect(color = levelColor, topLeft = Offset.Zero, size = Size(levelWidth, size.height))
    }
}

@Composable
private fun TargetDevicesSection(
    sendMode: SoundSyncSendMode,
    selectedDevices: List<DeviceWithState>,
    hasVisibleDevices: Boolean,
    onOpenPicker: () -> Unit,
) {
    val isMulticast = sendMode == SoundSyncSendMode.MULTICAST
    val actionLabelRes = if (selectedDevices.isEmpty()) {
        R.string.sound_sync_select_devices
    } else {
        R.string.sound_sync_change_devices
    }
    val actionLabel = stringResource(actionLabelRes)
    val containerModifier = if (isMulticast) {
        Modifier.fillMaxWidth()
    } else {
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = actionLabel, onClick = onOpenPicker)
    }

    Column(
        modifier = containerModifier.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.sound_sync_target_devices),
                style = MaterialTheme.typography.titleMedium,
                color = if (isMulticast) {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            if (!isMulticast) {
                OutlinedButton(
                    onClick = onOpenPicker,
                    modifier = Modifier
                        .winterHolidayButtonDecoration(seed = CHANGE_BUTTON_SEED)
                        .clearAndSetSemantics {},
                ) {
                    Text(text = actionLabel, maxLines = 1)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        TargetDevicesSummary(
            isMulticast = isMulticast,
            selectedDevices = selectedDevices,
            hasVisibleDevices = hasVisibleDevices,
        )
    }
}

@Composable
private fun TargetDevicesSummary(
    isMulticast: Boolean,
    selectedDevices: List<DeviceWithState>,
    hasVisibleDevices: Boolean,
) {
    if (isMulticast) {
        Text(
            text = stringResource(R.string.sound_sync_multicast_all_devices),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = DISABLED_ALPHA),
        )
        return
    }

    if (selectedDevices.isEmpty()) {
        val emptyResId = if (hasVisibleDevices) {
            R.string.sound_sync_no_devices_selected
        } else {
            R.string.sound_sync_no_devices_available
        }
        Text(
            text = stringResource(emptyResId),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val displayedDevices = selectedDevices.take(MAX_DISPLAYED_TARGET_DEVICES)
    val remainingCount = selectedDevices.size - displayedDevices.size

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        displayedDevices.forEach { device ->
            DeviceInfoTwoRows(
                device = device,
                nameMaxLines = 1,
                titleStyle = MaterialTheme.typography.titleMedium,
            )
        }
        if (remainingCount > 0) {
            Text(
                text = pluralStringResource(
                    R.plurals.sound_sync_and_more_devices,
                    remainingCount,
                    remainingCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SoundSyncDevicePickerDialog(
    uiState: SoundSyncUiState,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var draftSelection by rememberSaveable(
        stateSaver = listSaver(save = { it.toList() }, restore = { it.toSet() }),
    ) {
        mutableStateOf(uiState.selectedDeviceMacs)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        SyncDialogSystemBarAppearance()
        SoundSyncDevicePickerContent(
            uiState = uiState,
            draftSelection = draftSelection,
            onSelectionChanged = { draftSelection = it },
            onDismiss = onDismiss,
            onConfirm = { onConfirm(draftSelection) },
        )
    }
}

@Composable
private fun SyncDialogSystemBarAppearance() {
    val view = LocalView.current
    val darkTheme = currentIsDarkTheme()
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
            }
        }
    }
}

@Composable
private fun SoundSyncDevicePickerContent(
    uiState: SoundSyncUiState,
    draftSelection: Set<String>,
    onSelectionChanged: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val visibleMacs = remember(uiState.visibleDevices) {
        uiState.visibleDevices.map { it.device.macAddress }.toSet()
    }
    val selectedCount = remember(visibleMacs, draftSelection) {
        visibleMacs.count { it in draftSelection }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = { SoundSyncDevicePickerTopBar(onDismiss = onDismiss, onConfirm = onConfirm) },
        bottomBar = {
            if (visibleMacs.isNotEmpty()) {
                PickerBottomBar(
                    allSelected = selectedCount == visibleMacs.size,
                    anySelected = selectedCount > 0,
                    onSelectAll = { onSelectionChanged(draftSelection + visibleMacs) },
                    onDeselectAll = { onSelectionChanged(draftSelection - visibleMacs) },
                )
            }
        },
    ) { innerPadding ->
        SoundSyncDevicePickerBody(
            uiState = uiState,
            draftSelection = draftSelection,
            selectedCount = selectedCount,
            innerPadding = innerPadding,
            onSelectionChanged = onSelectionChanged,
        )
    }
}

@Composable
private fun SoundSyncDevicePickerBody(
    uiState: SoundSyncUiState,
    draftSelection: Set<String>,
    selectedCount: Int,
    innerPadding: PaddingValues,
    onSelectionChanged: (Set<String>) -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
            .holidayParticles()
            .consumeWindowInsets(innerPadding),
    ) {
        if (uiState.visibleDevices.isNotEmpty()) {
            PickerSelectionCountHeader(
                selectedCount = selectedCount,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = innerPadding.calculateStartPadding(layoutDirection),
                        end = innerPadding.calculateEndPadding(layoutDirection),
                    ),
            )
        }
        DevicePickerList(
            devices = uiState.allDevices,
            selectionMode = DeviceSelectionMode.Multi(
                selectedMacAddresses = draftSelection,
                onDeviceToggled = { device ->
                    val mac = device.device.macAddress
                    onSelectionChanged(
                        if (mac in draftSelection) draftSelection - mac else draftSelection + mac,
                    )
                },
            ),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection),
                end = innerPadding.calculateEndPadding(layoutDirection),
                bottom = innerPadding.calculateBottomPadding() + 8.dp,
            ),
            config = DevicePickerConfig(
                showOfflineDevicesLast = uiState.showOfflineDevicesLast,
                showHiddenDevices = uiState.showHiddenDevices,
            ),
        )
    }
}

@Composable
private fun SoundSyncDevicePickerTopBar(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    HolidayTopBar {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.sound_sync_select_target_devices),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.baseline_close_24),
                        contentDescription = stringResource(R.string.cancel),
                    )
                }
            },
            actions = {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.done))
                }
            },
        )
    }
}

@Composable
private fun PickerSelectionCountHeader(selectedCount: Int, modifier: Modifier = Modifier) {
    Text(
        text = pluralStringResource(
            R.plurals.sound_sync_devices_selected,
            selectedCount,
            selectedCount,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PickerBottomBar(
    allSelected: Boolean,
    anySelected: Boolean,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(BottomAppBarDefaults.windowInsets)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onSelectAll, enabled = !allSelected) {
                    Text(stringResource(R.string.sound_sync_select_all))
                }
                TextButton(onClick = onDeselectAll, enabled = anySelected) {
                    Text(stringResource(R.string.sound_sync_deselect_all))
                }
            }
        }
    }
}

@Composable
private fun StartStopControls(
    uiState: SoundSyncUiState,
    permanentlyDenied: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    if (uiState.isRunning) {
        Text(
            text = stringResource(R.string.sound_sync_running),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onStop,
            modifier = Modifier
                .fillMaxWidth()
                .winterHolidayButtonDecoration(seed = START_STOP_BUTTON_SEED, isFilledPrimary = true),
        ) {
            Text(stringResource(R.string.sound_sync_stop))
        }
    } else if (!uiState.hasRecordAudioPermission) {
        Text(
            text = stringResource(R.string.sound_sync_permission_required),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onStart,
            modifier = Modifier
                .fillMaxWidth()
                .winterHolidayButtonDecoration(seed = START_STOP_BUTTON_SEED),
        ) {
            val buttonTextRes = if (permanentlyDenied) {
                R.string.sound_sync_open_settings
            } else {
                R.string.sound_sync_grant_permission
            }
            Text(stringResource(buttonTextRes))
        }
    } else {
        Button(
            onClick = onStart,
            enabled = uiState.canStart,
            modifier = Modifier
                .fillMaxWidth()
                .winterHolidayButtonDecoration(seed = START_STOP_BUTTON_SEED, isFilledPrimary = true),
        ) {
            Text(stringResource(R.string.sound_sync_start))
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

private fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
} else {
    arrayOf(Manifest.permission.RECORD_AUDIO)
}
