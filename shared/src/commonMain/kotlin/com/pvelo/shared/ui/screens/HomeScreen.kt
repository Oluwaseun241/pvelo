package com.pvelo.shared.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory
import com.pvelo.shared.platform.FilePickerLauncher
import com.pvelo.shared.platform.PickedFile
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.platform.pveloFileDrop
import com.pvelo.shared.ui.components.PveloBrandMark
import com.pvelo.shared.ui.components.PveloPrimaryButton
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.components.PveloTextAction
import com.pvelo.shared.ui.util.formatBytes

@Composable
fun HomeScreen(
    files: List<CompressibleFile>,
    canMerge: Boolean,
    mergeUnavailableReason: String? = null,
    isImporting: Boolean = false,
    filePicker: FilePickerLauncher,
    onRemoveFile: (String) -> Unit,
    onClearFiles: () -> Unit,
    onContinue: () -> Unit,
    onMerge: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onFilesDropped: (List<PickedFile>) -> Unit = {},
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val compact = PlatformFeatures.compactTouchUi
    val gutter = if (compact) 18.dp else 28.dp

    PveloScreen {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val narrow = maxWidth < 420.dp || compact
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = gutter, vertical = gutter)
                    .pveloFileDrop(
                        enabled = PlatformFeatures.supportsFileDrop && !isImporting,
                        onFilesDropped = onFilesDropped,
                    ),
            ) {
                if (narrow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PveloBrandMark(
                            modifier = Modifier.weight(1f),
                            logoSize = 48.dp,
                            subtitle = null,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PveloTextAction(text = "History", onClick = onOpenHistory)
                            PveloTextAction(text = "Settings", onClick = onOpenSettings)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Offline compression. Files stay on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        PveloBrandMark(
                            modifier = Modifier.weight(1f),
                            logoSize = 76.dp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PveloTextAction(text = "History", onClick = onOpenHistory)
                            PveloTextAction(text = "Settings", onClick = onOpenSettings)
                        }
                    }
                }

                Spacer(Modifier.height(if (narrow) 20.dp else 36.dp))

                if (narrow) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PveloPrimaryButton(
                            text = if (isImporting) "Importing…" else "Add files",
                            onClick = filePicker::launch,
                            enabled = !isImporting,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (PlatformFeatures.showDemoFiles) {
                            PveloSecondaryButton(
                                text = "Demo files",
                                onClick = filePicker::addDemoFiles,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isImporting,
                            )
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PveloPrimaryButton(
                            text = if (isImporting) "Importing…" else "Add files",
                            onClick = filePicker::launch,
                            enabled = !isImporting,
                        )
                        if (PlatformFeatures.showDemoFiles) {
                            PveloSecondaryButton(
                                text = "Demo files",
                                onClick = filePicker::addDemoFiles,
                                enabled = !isImporting,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(if (narrow) 18.dp else 28.dp))

                if (files.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .drawBehind {
                                val step = 28.dp.toPx()
                                var x = 0f
                                while (x < size.width) {
                                    drawLine(
                                        color = line.copy(alpha = 0.55f),
                                        start = Offset(x, 0f),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1f,
                                    )
                                    x += step
                                }
                            }
                            .border(1.dp, line, RoundedCornerShape(2.dp))
                            .padding(if (narrow) 20.dp else 28.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (isImporting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp,
                                    color = accent,
                                )
                                Text(
                                    text = "Copying files into Pvelo…",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    text = if (PlatformFeatures.supportsFileDrop) {
                                        "Drop files here."
                                    } else {
                                        "Add files to compress."
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        PlatformFeatures.supportsFileDrop && PlatformFeatures.showDemoFiles ->
                                            "Images, PDFs, ZIP, and video. Drag & drop, Add files, or Demo files."
                                        PlatformFeatures.supportsFileDrop ->
                                            "Images, PDFs, ZIP, and video. Drag & drop or Add files."
                                        PlatformFeatures.showDemoFiles ->
                                            "Images, PDFs, ZIP, and video. Tap Add files or try Demo files."
                                        else ->
                                            "Images, PDFs, ZIP, and video. Tap Add files to get started."
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = muted,
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${files.size} selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = accent,
                        )
                        PveloTextAction(text = "Clear", onClick = onClearFiles)
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(files, key = { _, file -> file.id }) { index, file ->
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(
                                    animationSpec = androidx.compose.animation.core.tween(280 + index * 40),
                                ) + slideInVertically { it / 6 },
                                exit = fadeOut(),
                            ) {
                                FileRow(file = file, onRemove = { onRemoveFile(file.id) })
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                if (!mergeUnavailableReason.isNullOrBlank() && files.size >= 2 && !canMerge) {
                    Text(
                        text = mergeUnavailableReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (canMerge) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PveloSecondaryButton(
                            text = "Merge",
                            onClick = onMerge,
                            modifier = Modifier.weight(1f),
                            enabled = !isImporting,
                        )
                        PveloPrimaryButton(
                            text = "Compress",
                            onClick = onContinue,
                            enabled = files.isNotEmpty() && !isImporting,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    PveloPrimaryButton(
                        text = "Compress",
                        onClick = onContinue,
                        enabled = files.isNotEmpty() && !isImporting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun FileRow(
    file: CompressibleFile,
    onRemove: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, line, RoundedCornerShape(2.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(file.displayName, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${categoryLabel(file.category)}  ·  ${formatBytes(file.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
        PveloTextAction(text = "Remove", onClick = onRemove)
    }
}

private fun categoryLabel(category: FileCategory): String = when (category) {
    FileCategory.Image -> "IMAGE"
    FileCategory.Pdf -> "PDF"
    FileCategory.Archive -> "ARCHIVE"
    FileCategory.Video -> "VIDEO"
    FileCategory.Office -> "OFFICE"
    FileCategory.Unsupported -> "UNSUPPORTED"
}
