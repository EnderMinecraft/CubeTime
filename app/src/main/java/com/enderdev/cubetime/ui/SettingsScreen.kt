package com.enderdev.cubetime.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.enderdev.cubetime.data.SettingsStore
import com.enderdev.cubetime.data.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    settingsStore: SettingsStore,
    scope: CoroutineScope
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Settings",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        SettingsGroup("Timer & Stackmat") {
            ToggleRow(
                title = "Stackmat Mode (Landscape)",
                subtitle = "Hold both L & R pads to start, tap both to stop",
                checked = settings.stackmatLandscape
            ) { scope.launch { settingsStore.setStackmatLandscape(it) } }

            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hold Down Time", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        String.format(Locale.US, "%.2fs", settings.holdDownTime),
                        fontFamily = MonoTimerFont,
                        color = CTColors.Accent
                    )
                }
                Slider(
                    value = settings.holdDownTime.toFloat(),
                    onValueChange = { v ->
                        val snapped = ((v * 20f).roundToInt() / 20.0).coerceIn(0.0, 1.0)
                        scope.launch { settingsStore.setHoldDownTime(snapped) }
                    },
                    valueRange = 0f..1f
                )
            }

            ToggleRow(
                title = "Haptic Feedback",
                subtitle = "Vibrate when timer is ready or stopped",
                checked = settings.hapticEnabled
            ) { scope.launch { settingsStore.setHapticEnabled(it) } }
        }

        SettingsGroup("Inspection") {
            ToggleRow(
                title = "Use Inspection",
                subtitle = "15-second WCA inspection phase before solve",
                checked = settings.inspection
            ) { scope.launch { settingsStore.setInspection(it) } }

            ToggleRow(
                title = "Inspection Counts Down",
                subtitle = "Show 15 → 1 instead of 0 → 15",
                checked = settings.inspectionCountsDown
            ) { scope.launch { settingsStore.setInspectionCountsDown(it) } }

            ToggleRow(
                title = "Inspection Alert Sounds",
                subtitle = "Play 8s and 12s audio alerts",
                checked = settings.inspectionAlert
            ) { scope.launch { settingsStore.setInspectionAlert(it) } }
        }

        SettingsGroup("Display") {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Display Decimal Places", style = MaterialTheme.typography.bodyLarge)
                    Text("${settings.displayDp}", fontFamily = MonoTimerFont, color = CTColors.Accent)
                }
                Slider(
                    value = settings.displayDp.toFloat(),
                    onValueChange = { scope.launch { settingsStore.setDisplayDp(it.roundToInt().coerceIn(0, 3)) } },
                    valueRange = 0f..3f,
                    steps = 2
                )
            }

            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Running Decimal Places", style = MaterialTheme.typography.bodyLarge)
                    Text("${settings.runningDp}", fontFamily = MonoTimerFont, color = CTColors.Accent)
                }
                Slider(
                    value = settings.runningDp.toFloat(),
                    onValueChange = { scope.launch { settingsStore.setRunningDp(it.roundToInt().coerceIn(0, 3)) } },
                    valueRange = 0f..3f,
                    steps = 2
                )
            }
        }

        SettingsGroup("Appearance") {
            ToggleRow(
                title = "Override System Theme",
                subtitle = "Manually select light or dark mode",
                checked = settings.darkModeOverride
            ) { scope.launch { settingsStore.setDarkModeOverride(it) } }

            if (settings.darkModeOverride) {
                ToggleRow(
                    title = "Dark Mode",
                    subtitle = "Use dark background and surfaces",
                    checked = settings.darkModeEnabled
                ) { scope.launch { settingsStore.setDarkModeEnabled(it) } }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = CTColors.Accent,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
