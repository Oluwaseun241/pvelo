package com.pvelo.shared.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.ThemeMode
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppSettingsScreen(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val gutter = if (PlatformFeatures.compactTouchUi) 18.dp else 28.dp

    PveloScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(gutter),
        ) {
            Text(
                "Settings",
                style = if (PlatformFeatures.compactTouchUi) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displayLarge
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "App preferences. Compression options stay on the compress screen.",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(28.dp))

            Text("THEME", style = MaterialTheme.typography.labelLarge, color = accent)
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = themeMode == mode
                    Text(
                        text = mode.name.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) accent else muted,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) accent else line,
                                shape = RoundedCornerShape(2.dp),
                            )
                            .clickable(role = Role.Button) { onThemeModeSelected(mode) }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            Text("PRIVACY", style = MaterialTheme.typography.labelLarge, color = accent)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Pvelo has no network permission. Files never leave this device. See docs/PRIVACY.md for the full policy.",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )

            Spacer(Modifier.weight(1f))
            PveloSecondaryButton(
                text = "Back",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

