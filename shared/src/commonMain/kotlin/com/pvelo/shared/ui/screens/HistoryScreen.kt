package com.pvelo.shared.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.HistoryEntry
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.components.PveloTextAction
import com.pvelo.shared.ui.util.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    filter: FileCategory?,
    canRerun: Boolean,
    hasAnyHistory: Boolean,
    onFilterSelected: (FileCategory?) -> Unit,
    onRerunLast: () -> Unit,
    onClear: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    "History",
                    style = if (PlatformFeatures.compactTouchUi) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.displayLarge
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (canRerun) {
                        PveloTextAction(text = "Re-run", onClick = onRerunLast)
                    }
                    if (hasAnyHistory) {
                        PveloTextAction(text = "Clear", onClick = onClear)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Stored locally. Nothing is uploaded.",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(16.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    label = "ALL",
                    selected = filter == null,
                    onClick = { onFilterSelected(null) },
                )
                listOf(
                    FileCategory.Image,
                    FileCategory.Pdf,
                    FileCategory.Video,
                    FileCategory.Archive,
                    FileCategory.Office,
                ).forEach { category ->
                    FilterChip(
                        label = category.name.uppercase(),
                        selected = filter == category,
                        onClick = { onFilterSelected(category) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))

            if (entries.isEmpty()) {
                Text(
                    text = if (filter == null) "No compressions yet." else "No ${filter.name.lowercase()} jobs yet.",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                    color = muted,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, line, RoundedCornerShape(2.dp))
                                .padding(16.dp),
                        ) {
                            Text(
                                text = entry.originalPath.substringAfterLast('/').substringAfterLast('\\'),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "${entry.category.name} · ${entry.preset.name}",
                                style = MaterialTheme.typography.labelLarge,
                                color = muted,
                            )
                            Text(
                                text = "${formatBytes(entry.originalSizeBytes)} → ${formatBytes(entry.compressedSizeBytes)} · saved ${formatBytes(entry.savedBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = accent,
                            )
                            Text(
                                text = entry.outputPath,
                                style = MaterialTheme.typography.bodyMedium,
                                color = muted,
                            )
                        }
                    }
                }
            }

            PveloSecondaryButton(
                text = "Back",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) accent else muted,
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else line,
                shape = RoundedCornerShape(2.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
