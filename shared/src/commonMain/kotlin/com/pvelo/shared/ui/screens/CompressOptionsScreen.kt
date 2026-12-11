package com.pvelo.shared.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.VideoContainer
import com.pvelo.shared.platform.PlatformFeatures
import com.pvelo.shared.ui.components.PveloPrimaryButton
import com.pvelo.shared.ui.components.PveloScreen
import com.pvelo.shared.ui.components.PveloSecondaryButton
import com.pvelo.shared.ui.util.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompressOptionsScreen(
    preset: CompressionPreset,
    targetSizeMb: Int,
    imageOutputFormat: ImageOutputFormat,
    videoContainer: VideoContainer,
    stripAudio: Boolean,
    stripMetadata: Boolean,
    outputLocation: OutputLocationMode,
    customOutputDirectory: String?,
    fileCount: Int,
    showImageOptions: Boolean,
    showVideoOptions: Boolean,
    showStripMetadata: Boolean,
    originalBytes: Long,
    estimatedBytes: Long,
    estimateProbing: Boolean,
    estimateMeasured: Boolean = false,
    estimateUsedFallback: Boolean = false,
    onPresetSelected: (CompressionPreset) -> Unit,
    onTargetSizeMbChanged: (Int) -> Unit,
    onImageFormatSelected: (ImageOutputFormat) -> Unit,
    onVideoContainerSelected: (VideoContainer) -> Unit,
    onStripAudioChanged: (Boolean) -> Unit,
    onStripMetadataChanged: (Boolean) -> Unit,
    onOutputLocationSelected: (OutputLocationMode) -> Unit,
    onCustomOutputDirectoryChanged: (String) -> Unit,
    onMeasureExact: () -> Unit = {},
    onCancelMeasure: () -> Unit = {},
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    val gutter = if (PlatformFeatures.compactTouchUi) 18.dp else 28.dp
    val showOutputPicker = PlatformFeatures.outputLocationModes.size > 1
    val videoChoices = PlatformFeatures.videoContainers

    PveloScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(gutter),
        ) {
            Text(
                "Compress",
                style = if (PlatformFeatures.compactTouchUi) {
                    MaterialTheme.typography.headlineMedium
                } else {
                    MaterialTheme.typography.displayLarge
                },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "How hard should Pvelo squeeze $fileCount file(s)? Originals stay untouched.",
                style = MaterialTheme.typography.bodyLarge,
                color = muted,
            )
            Spacer(Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("PRESET", style = MaterialTheme.typography.labelLarge, color = accent)
                Spacer(Modifier.height(12.dp))
                ChoiceRow(
                    values = CompressionPreset.entries,
                    selected = preset,
                    label = { it.name.uppercase() },
                    onSelected = onPresetSelected,
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    text = presetDescription(preset, targetSizeMb),
                    style = MaterialTheme.typography.bodyMedium,
                    color = muted,
                )

                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surface,
                            RoundedCornerShape(2.dp),
                        )
                        .border(1.dp, line, RoundedCornerShape(2.dp))
                        .padding(14.dp),
                ) {
                    Text(
                        text = "FILE SIZE",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (estimateProbing) {
                            "${formatBytes(originalBytes)} → …"
                        } else {
                            "${formatBytes(originalBytes)} → ${formatBytes(estimatedBytes)}"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when {
                            estimateProbing -> "Measuring with current preset…"
                            estimateMeasured && estimateUsedFallback ->
                                "Measured (some files used estimates)"
                            estimateMeasured -> "Measured with current preset"
                            else -> "Estimated for current preset"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    if (estimateProbing) {
                        PveloSecondaryButton(
                            text = "Cancel measure",
                            onClick = onCancelMeasure,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        PveloSecondaryButton(
                            text = "Measure exact size",
                            onClick = onMeasureExact,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (preset == CompressionPreset.Custom) {
                    Spacer(Modifier.height(20.dp))
                    Text("TARGET SIZE (MB)", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(10.dp))
                    BasicTextField(
                        value = targetSizeMb.toString(),
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }
                            if (digits.isEmpty()) {
                                onTargetSizeMbChanged(1)
                            } else {
                                onTargetSizeMbChanged(digits.toIntOrNull()?.coerceIn(1, 1024) ?: 1)
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(
                            color = MaterialTheme.colorScheme.onBackground,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, line, RoundedCornerShape(2.dp))
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                    )
                }

                if (showImageOptions) {
                    Spacer(Modifier.height(28.dp))
                    Text("IMAGE OUTPUT", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(12.dp))
                    ChoiceRow(
                        values = ImageOutputFormat.entries,
                        selected = imageOutputFormat,
                        label = { it.name.uppercase() },
                        onSelected = onImageFormatSelected,
                    )
                }

                if (showVideoOptions) {
                    Spacer(Modifier.height(24.dp))
                    Text("VIDEO OUTPUT", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(12.dp))
                    ChoiceRow(
                        values = videoChoices,
                        selected = videoContainer,
                        label = { it.name.uppercase() },
                        onSelected = onVideoContainerSelected,
                    )
                    Spacer(Modifier.height(12.dp))
                    ToggleChip(
                        label = if (stripAudio) "STRIP AUDIO · ON" else "STRIP AUDIO · OFF",
                        enabled = stripAudio,
                        onClick = { onStripAudioChanged(!stripAudio) },
                    )
                }

                if (showStripMetadata) {
                    Spacer(Modifier.height(24.dp))
                    Text("PRIVACY", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(12.dp))
                    ToggleChip(
                        label = if (stripMetadata) "STRIP METADATA · ON" else "STRIP METADATA · OFF",
                        enabled = stripMetadata,
                        onClick = { onStripMetadataChanged(!stripMetadata) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Removes EXIF/PDF info and video tags when enabled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }

                if (showOutputPicker) {
                    Spacer(Modifier.height(24.dp))
                    Text("OUTPUT FOLDER", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(12.dp))
                    ChoiceRow(
                        values = PlatformFeatures.outputLocationModes,
                        selected = outputLocation,
                        label = {
                            when (it) {
                                OutputLocationMode.AppDefault -> "APP FOLDER"
                                OutputLocationMode.SameFolder -> "SAME FOLDER"
                                OutputLocationMode.Custom -> "CUSTOM"
                            }
                        },
                        onSelected = onOutputLocationSelected,
                    )
                    if (outputLocation == OutputLocationMode.Custom) {
                        Spacer(Modifier.height(12.dp))
                        BasicTextField(
                            value = customOutputDirectory.orEmpty(),
                            onValueChange = onCustomOutputDirectoryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, line, RoundedCornerShape(2.dp))
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            decorationBox = { inner ->
                                if (customOutputDirectory.isNullOrBlank()) {
                                    Text("Absolute path to output folder", color = muted)
                                }
                                inner()
                            },
                        )
                    }
                } else {
                    Spacer(Modifier.height(24.dp))
                    Text("OUTPUT", style = MaterialTheme.typography.labelLarge, color = accent)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Saved to Pvelo’s app folder on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }

                Spacer(Modifier.height(16.dp))
            }

            PveloSecondaryButton(
                text = "Back",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                enabled = !estimateProbing,
            )
            Spacer(Modifier.height(10.dp))
            PveloPrimaryButton(
                text = if (estimateProbing) "Measuring…" else "Start compression",
                onClick = onStart,
                enabled = !estimateProbing,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ToggleChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) accent else muted,
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .border(
                width = if (enabled) 2.dp else 1.dp,
                color = if (enabled) accent else line,
                shape = RoundedCornerShape(2.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelected: (T) -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.colorScheme.outline
    val accent = MaterialTheme.colorScheme.primary
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        values.forEach { value ->
            val isSelected = selected == value
            Text(
                text = label(value),
                style = MaterialTheme.typography.labelLarge,
                color = if (isSelected) accent else muted,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) accent else line,
                        shape = RoundedCornerShape(2.dp),
                    )
                    .clickable(role = Role.Button) { onSelected(value) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
    }
}

private fun presetDescription(preset: CompressionPreset, targetSizeMb: Int): String = when (preset) {
    CompressionPreset.Low -> "Light touch — keep most quality."
    CompressionPreset.Medium -> "Balanced size and quality."
    CompressionPreset.High -> "Smaller files, more visible tradeoffs."
    CompressionPreset.Maximum -> "Smallest practical output."
    CompressionPreset.Custom -> "Smart target — aim for under ${targetSizeMb} MB per file."
}
