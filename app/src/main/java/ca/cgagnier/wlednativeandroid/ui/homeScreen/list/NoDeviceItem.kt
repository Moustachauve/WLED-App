package ca.cgagnier.wlednativeandroid.ui.homeScreen.list

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.cgagnier.wlednativeandroid.R
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.holidayParticles
import ca.cgagnier.wlednativeandroid.ui.theme.holiday.winterHolidayButtonDecoration

private const val ADD_DEVICE_BUTTON_SEED = 401

@Composable
fun NoDevicesItem(
    modifier: Modifier = Modifier,
    shouldShowHiddenDevices: Boolean,
    onAddDevice: () -> Unit,
    onShowHiddenDevices: () -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxSize(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .holidayParticles()
                .padding(16.dp)
                .padding(top = 24.dp),
            horizontalAlignment = CenterHorizontally,
        ) {
            Image(
                modifier = Modifier.heightIn(0.dp, 80.dp),
                painter = painterResource(id = R.drawable.akemi_018_teeth),
                contentDescription = stringResource(R.string.awkward_akemi_character),
            )
            Text(stringResource(R.string.you_dont_have_any_visible_devices))
            Button(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .winterHolidayButtonDecoration(seed = ADD_DEVICE_BUTTON_SEED, isFilledPrimary = true),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                onClick = onAddDevice,
            ) {
                Icon(
                    painter = painterResource(R.drawable.baseline_add_24),
                    contentDescription = stringResource(R.string.add_a_device),
                    modifier = Modifier.size(ButtonDefaults.IconSize),
                )
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.add_a_device))
            }

            if (shouldShowHiddenDevices) {
                ShowHiddenDevicesSection(onShowHiddenDevices = onShowHiddenDevices)
            }
        }
    }
}

@Composable
private fun ShowHiddenDevicesSection(onShowHiddenDevices: () -> Unit) {
    Text(
        stringResource(R.string.some_devices_hidden),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 32.dp),
    )
    TextButton(
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        onClick = onShowHiddenDevices,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.baseline_visibility_24),
            contentDescription = stringResource(R.string.show_hidden_devices),
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.show_hidden_devices))
    }
}
