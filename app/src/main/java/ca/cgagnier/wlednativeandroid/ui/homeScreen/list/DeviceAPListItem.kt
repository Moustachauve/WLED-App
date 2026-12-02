package ca.cgagnier.wlednativeandroid.ui.homeScreen.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.R
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.holidayCardContainerColor
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayCardDecoration
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayCardTopPadding

private const val AP_CARD_CORNER_RADIUS_DP = 28
private const val AP_CARD_WINTER_SEED = 901

@Composable
fun DeviceAPListItem(modifier: Modifier = Modifier, isSelected: Boolean = false, onClick: () -> Unit = {}) {
    val cardColor =
        if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        }

    OutlinedCard(
        modifier = modifier
            .padding(top = winterHolidayCardTopPadding(), bottom = 16.dp)
            .winterHolidayCardDecoration(
                seed = AP_CARD_WINTER_SEED,
                cornerRadius = AP_CARD_CORNER_RADIUS_DP.dp,
            ),
        colors = CardDefaults.outlinedCardColors(
            containerColor = holidayCardContainerColor(cardColor),
            contentColor = contentColorFor(cardColor),
        ),
        shape = MaterialTheme.shapes.extraLarge,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 28.dp).fillMaxWidth()) {
            Row(
                modifier = Modifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_baseline_router_24),
                    contentDescription = stringResource(R.string.device_ap_mode_detected),
                    modifier = Modifier.padding(end = 16.dp),
                )
                Column {
                    Text(
                        stringResource(R.string.device_ap_mode_detected),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(R.string.device_ap_mode_detected_click),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
