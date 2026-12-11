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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.JobStatus
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloPrimaryButton
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.components.PveloTextAction
import com.pvelo.shared.ui.util.formatBytes

@Composable
fun ResultsScreen(
    jobs: List<CompressionJob>,
    onHome: () -> Unit,
    onHistory: () -> Unit,
    onOpenOutput: (String) -> Unit = {},
) {
    val completed = jobs.filter { it.status == JobStatus.Completed && it.outputPath != null }
    val failed = jobs.filter { it.status == JobStatus.Failed || it.status == JobStatus.Cancelled }
    val originalTotal = completed.sumOf { it.file.sizeBytes }
    val compressedTotal = completed.sumOf { it.compressedSizeBytes ?: it.file.sizeBytes }
    val saved = (originalTotal - compressedTotal).coerceAtLeast(0)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val gutter = if (PlatformFeatures.compactTouchUi) 18.dp else 28.dp
    val openLabel = if (PlatformFeatures.compactTouchUi) "Open" else "Open folder"

    PveloScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(gutter),
        ) {
            Text(
                "Results",
                style = if (PlatformFeatures.compactTouchUi) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displayLarge
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = buildString {
                    append("Saved ${formatBytes(saved)} across ${completed.size} file(s).")
                    if (failed.isNotEmpty()) {
                        append(" ${failed.size} did not finish.")
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(24.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(completed, key = { it.id }) { job ->
                    val compressed = job.compressedSizeBytes ?: 0L
                    val ratio = if (job.file.sizeBytes > 0L) {
                        (job.savedBytes.toFloat() / job.file.sizeBytes.toFloat()) * 100f
                    } else {
                        0f
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, line, RoundedCornerShape(2.dp))
                            .padding(16.dp),
                    ) {
                        Text(job.file.displayName, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${formatBytes(job.file.sizeBytes)} → ${formatBytes(compressed)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent,
                        )
                        Text(
                            text = "saved ${formatBytes(job.savedBytes)} (${ratio.toInt()}%)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = job.outputPath.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                        val output = job.outputPath
                        if (!output.isNullOrBlank()) {
                            PveloTextAction(
                                text = openLabel,
                                onClick = { onOpenOutput(output) },
                            )
                        }
                    }
                }

                items(failed, key = { "fail-${it.id}" }) { job ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, line, RoundedCornerShape(2.dp))
                            .padding(16.dp),
                    ) {
                        Text(job.file.displayName, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = job.status.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent,
                        )
                        Text(
                            text = job.errorMessage ?: "Couldn’t compress this file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = muted,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                PveloSecondaryButton(
                    text = "History",
                    onClick = onHistory,
                    modifier = Modifier.weight(1f),
                )
                PveloPrimaryButton(
                    text = "New batch",
                    onClick = onHome,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
