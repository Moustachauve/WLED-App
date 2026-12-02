package ca.cgagnier.wlednativeandroid.ui.homeScreen.list

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.R
import ca.cgagnier.wlednativeandroid.service.websocket.DeviceWithState
import ca.cgagnier.wlednativeandroid.ui.components.DeviceInfoTwoRows
import ca.cgagnier.wlednativeandroid.ui.components.SliderWithLabel
import ca.cgagnier.wlednativeandroid.ui.theme.DeviceTheme
import ca.cgagnier.wlednativeandroid.ui.theme.LocalHolidayTheme
import ca.cgagnier.wlednativeandroid.ui.theme.getColorFromDeviceState
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.holidayCardContainerColor
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayCardDecoration
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayCardTopPadding
import kotlin.math.roundToInt

private const val SWIPE_TO_TRANSLUCENT_MS = 150
private const val SWIPE_HAPTIC_MIN_PROGRESS = 0.01f
private const val SWIPE_HAPTIC_MAX_PROGRESS = 0.99f

@Composable
fun DeviceListItem(
    modifier: Modifier = Modifier,
    device: DeviceWithState,
    isSelected: Boolean = false,
    // Used to update the lastSeen message frequently, leave 0 for no updates
    currentTime: Long = 0,
    onClick: () -> Unit = {},
    swipeToDismissBoxState: SwipeToDismissBoxState,
    onDismiss: (SwipeToDismissBoxValue) -> Unit,
    onPowerSwitchToggle: (isOn: Boolean) -> Unit = {},
    onBrightnessChanged: (brightness: Int) -> Unit = {},
) {
    val stateInfo = device.stateInfo

    val isDeviceOn = stateInfo?.state?.isOn ?: false
    val haptic = LocalHapticFeedback.current

    DeviceTheme(device) {
        val cardColor =
            if (isSelected) MaterialTheme.colorScheme.inversePrimary else MaterialTheme.colorScheme.surfaceContainer
        val animatedCardColor = swipeCardContainerColor(cardColor, swipeToDismissBoxState)

        val ledAccentColor = if (device.isOnline) Color(getColorFromDeviceState(stateInfo?.state)) else null

        SwipeBox(
            modifier = modifier,
            device = device,
            swipeToDismissBoxState = swipeToDismissBoxState,
            onDismiss = onDismiss,
        ) {
            SelectableCard(
                modifier = Modifier
                    .padding(top = winterHolidayCardTopPadding(), bottom = 6.dp)
                    .winterHolidayCardDecoration(
                        seed = device.device.macAddress.hashCode(),
                        ledAccentColor = ledAccentColor,
                    )
                    .clip(CardDefaults.shape),
                isSelected = isSelected,
                colors = CardDefaults.cardColors(
                    containerColor = animatedCardColor,
                    contentColor = contentColorFor(cardColor),
                ),
                onClick = onClick,
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DeviceInfoTwoRows(
                            device = device,
                            currentTime = currentTime,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            modifier = Modifier.padding(start = 10.dp),
                            checked = isDeviceOn,
                            onCheckedChange = { isOn ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPowerSwitchToggle(isOn)
                            },
                        )
                    }
                    BrightnessSlider(
                        brightness = stateInfo?.state?.brightness ?: 0,
                        haptic = haptic,
                        onBrightnessChanged = onBrightnessChanged,
                    )
                }
            }
        }
    }
}

@Composable
private fun swipeCardContainerColor(baseColor: Color, swipeToDismissBoxState: SwipeToDismissBoxState): Color {
    if (LocalHolidayTheme.current == null) return baseColor
    val isSwiping by remember(swipeToDismissBoxState) {
        derivedStateOf { swipeToDismissBoxState.dismissDirection != SwipeToDismissBoxValue.Settled }
    }
    val settledColor = holidayCardContainerColor(baseColor)
    val animatedColor by animateColorAsState(
        targetValue = if (isSwiping) baseColor else settledColor,
        animationSpec = if (isSwiping) snap() else tween(durationMillis = SWIPE_TO_TRANSLUCENT_MS),
        label = "DeviceCardContainerColor",
    )
    return if (isSwiping) baseColor else animatedColor
}

@Composable
private fun BrightnessSlider(
    // Receive the brightness value directly
    brightness: Int,
    haptic: HapticFeedback,
    onBrightnessChanged: (brightness: Int) -> Unit,
) {
    var sliderPosition by remember(brightness) { mutableFloatStateOf(brightness.toFloat()) }
    SliderWithLabel(
        value = sliderPosition,
        onValueChange = {
            if (it.roundToInt() != sliderPosition.roundToInt()) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            sliderPosition = it
        },
        valueRange = 1f..255f,
        onValueChangeFinished = {
            onBrightnessChanged(sliderPosition.roundToInt())
        },
    )
}

@Composable
private fun SwipeBox(
    modifier: Modifier = Modifier,
    device: DeviceWithState,
    swipeToDismissBoxState: SwipeToDismissBoxState,
    onDismiss: (SwipeToDismissBoxValue) -> Unit = {},
    content: @Composable () -> Unit,
) {
    if (swipeToDismissBoxState.dismissDirection != SwipeToDismissBoxValue.Settled) {
        val haptic = LocalHapticFeedback.current
        LaunchedEffect(key1 = swipeToDismissBoxState.targetValue) {
            if (swipeToDismissBoxState.progress in SWIPE_HAPTIC_MIN_PROGRESS..SWIPE_HAPTIC_MAX_PROGRESS) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    SwipeToDismissBox(
        modifier = modifier,
        state = swipeToDismissBoxState,
        onDismiss = onDismiss,
        backgroundContent = {
            SwipeBoxBackground(device = device, swipeToDismissBoxState = swipeToDismissBoxState)
        },
    ) {
        content()
    }
}

@Composable
private fun SwipeBoxBackground(device: DeviceWithState, swipeToDismissBoxState: SwipeToDismissBoxState) {
    if (swipeToDismissBoxState.dismissDirection == SwipeToDismissBoxValue.Settled) {
        return
    }
    val color by animateColorAsState(
        when (swipeToDismissBoxState.targetValue) {
            SwipeToDismissBoxValue.Settled -> MaterialTheme.colorScheme.surfaceDim
            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.tertiaryContainer
            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
        },
        label = "ColorAnimation",
    )
    Box(
        Modifier
            .fillMaxSize()
            .padding(top = winterHolidayCardTopPadding(), bottom = 6.dp)
            .background(color, shape = CardDefaults.shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (swipeToDismissBoxState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                SwipeActionIcon(
                    activeIconRes = R.drawable.baseline_edit_24,
                    inactiveIconRes = R.drawable.outline_edit_24,
                    isActive = swipeToDismissBoxState.targetValue == SwipeToDismissBoxValue.StartToEnd,
                    modifier = Modifier.padding(end = 16.dp),
                )
            }
            DeviceInfoTwoRows(
                modifier = Modifier.weight(1f),
                device = device,
            )
            if (swipeToDismissBoxState.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                SwipeActionIcon(
                    activeIconRes = R.drawable.baseline_delete_24,
                    inactiveIconRes = R.drawable.outline_delete_24,
                    isActive = swipeToDismissBoxState.targetValue == SwipeToDismissBoxValue.EndToStart,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun SwipeActionIcon(
    activeIconRes: Int,
    inactiveIconRes: Int,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val iconRes = if (isActive) activeIconRes else inactiveIconRes
    Crossfade(
        modifier = modifier,
        targetState = iconRes,
        label = "swipe action icon",
    ) {
        Icon(
            painter = painterResource(it),
            contentDescription = stringResource(R.string.description_back_button),
        )
    }
}

@Composable
fun SelectableCard(
    modifier: Modifier = Modifier,
    isSelected: Boolean,
    colors: CardColors = CardDefaults.outlinedCardColors(),
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (isSelected) {
        OutlinedCard(
            modifier = modifier,
            colors = colors,
            onClick = onClick,
        ) {
            content()
        }
    } else {
        Card(
            modifier = modifier,
            colors = colors,
            onClick = onClick,
        ) {
            content()
        }
    }
}

@Composable
fun SkeletonDeviceRow() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        shape = CardDefaults.shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Text placeholders (Title and Subtitle)
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .height(16.dp)
                            .fillMaxWidth(0.6f)
                            .clip(RoundedCornerShape(4.dp))
                            .shimmerEffect(),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .height(12.dp)
                            .fillMaxWidth(0.4f)
                            .clip(RoundedCornerShape(4.dp))
                            .shimmerEffect(),
                    )
                }

                Spacer(modifier = Modifier.padding(8.dp))

                // Switch placeholder
                Box(
                    modifier = Modifier
                        .size(width = 50.dp, height = 30.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .shimmerEffect(),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Slider placeholder
            Box(
                modifier = Modifier
                    .height(24.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .shimmerEffect(),
            )
        }
    }
}

fun Modifier.shimmerEffect(): Modifier = composed {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val transition = rememberInfiniteTransition(label = "shimmer")

    val startOffsetX by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1500,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmer",
    )

    val shimmerColors = listOf(
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
    )

    background(
        brush = if (size.width == 0) {
            // Fallback before we know the size
            Brush.linearGradient(
                colors = shimmerColors,
                start = Offset.Zero,
                end = Offset.Zero,
            )
        } else {
            // Calculate the diagonal length to ensure smooth coverage
            val diagonal = (size.width + size.height).toFloat()
            // Move the gradient from [-diagonal] to [diagonal]
            // This ensures it enters from the top-left and exits bottom-right completely
            val start = (startOffsetX * 2 * diagonal) - diagonal
            val end = start + diagonal // Keep the gradient band fixed width

            Brush.linearGradient(
                colors = shimmerColors,
                start = Offset(start, start),
                end = Offset(end, end),
            )
        },
    ).onGloballyPositioned {
        size = it.size
    }
}

@Preview(showBackground = true)
@Composable
fun SkeletonDeviceRowPreview() {
    MaterialTheme {
        SkeletonDeviceRow()
    }
}
