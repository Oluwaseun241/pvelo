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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.JobStatus
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.components.PveloTextAction

@Composable
fun ProgressScreen(
    jobs: List<CompressionJob>,
    isCompressing: Boolean,
    onCancelJob: (String) -> Unit,
    onCancelAll: () -> Unit,
    onViewResults: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val gutter = if (PlatformFeatures.compactTouchUi) 18.dp else 28.dp

    PveloScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(gutter),
        ) {
            Text(
                "Progress",
                style = if (PlatformFeatures.compactTouchUi) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displayLarge
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (isCompressing) "Working locally…" else "Batch finished",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(24.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(jobs, key = { it.id }) { job ->
                    JobProgressRow(job = job, onCancel = { onCancelJob(job.id) })
                }
            }

            if (isCompressing) {
                PveloSecondaryButton(
                    text = "Cancel all",
                    onClick = onCancelAll,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                PveloSecondaryButton(
                    text = "View results",
                    onClick = onViewResults,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun JobProgressRow(
    job: CompressionJob,
    onCancel: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, line, RoundedCornerShape(2.dp))
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(job.file.displayName, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = buildString {
                        append(job.status.name)
                        val detail = job.progressMessage?.takeIf { job.status == JobStatus.Running || job.status == JobStatus.Queued }
                            ?: job.errorMessage
                        if (!detail.isNullOrBlank()) {
                            append(" · ")
                            append(detail)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                )
            }
            if (job.status == JobStatus.Running || job.status == JobStatus.Queued) {
                PveloTextAction(text = "Cancel", onClick = onCancel)
            }
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { job.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = accent,
            trackColor = track,
            strokeCap = StrokeCap.Butt,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "${(job.progress * 100).toInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = accent,
        )
    }
}
