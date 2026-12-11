package com.pvelo.shared.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloPrimaryButton
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.components.PveloTextAction
import com.pvelo.shared.ui.util.formatBytes

@Composable
fun MergeScreen(
    files: List<CompressibleFile>,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val total = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    val gutter = if (PlatformFeatures.compactTouchUi) 18.dp else 28.dp

    PveloScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(gutter),
        ) {
            Text(
                "Merge",
                style = if (PlatformFeatures.compactTouchUi) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displayLarge
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Combine ${files.size} PDFs and/or images into one PDF. Order below is page order.",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Total source · ${formatBytes(total)} → merged.pvelo.pdf",
                style = MaterialTheme.typography.bodyMedium,
                color = accent,
            )
            Spacer(Modifier.height(20.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(files, key = { _, file -> file.id }) { index, file ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, line, RoundedCornerShape(2.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${index + 1}. ${file.displayName}",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "${file.category.name.uppercase()} · ${formatBytes(file.sizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = muted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (index > 0) {
                                PveloTextAction(text = "Up", onClick = { onMoveUp(index) })
                            }
                            if (index < files.lastIndex) {
                                PveloTextAction(text = "Down", onClick = { onMoveDown(index) })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            PveloSecondaryButton(
                text = "Back",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            PveloPrimaryButton(
                text = "Start merge",
                onClick = onStart,
                enabled = files.size >= 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
