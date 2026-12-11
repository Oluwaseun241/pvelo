package com.pvelo.engines

import com.pvelo.domain.engine.CompressionEngine
import com.pvelo.domain.engine.CompressionEngineEvent
import com.pvelo.domain.engine.CompressionProgress
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.CompressionResult
import com.pvelo.domain.model.FileCategory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

abstract class StubCompressionEngine(
    override val supportedCategory: FileCategory,
    private val engineLabel: String,
) : CompressionEngine {

    override fun compress(
        jobId: String,
        file: CompressibleFile,
        options: CompressionOptions,
        outputDirectory: String,
        keepOriginal: Boolean,
    ): Flow<CompressionEngineEvent> = flow {
        PlatformCompression.ensureDirectory(outputDirectory)
        val outputName = buildOutputName(file.displayName, engineLabel)
        val outputPath = outputDirectory.trimEnd('/', '\\') + "/" + outputName
        val preset = options.preset

        val steps = 5
        repeat(steps) { index ->
            delay(120)
            emit(
                CompressionEngineEvent.Progress(
                    CompressionProgress(
                        jobId = jobId,
                        fraction = (index + 1).toFloat() / steps.toFloat(),
                        message = "$engineLabel stub (${preset.name.lowercase()})",
                    ),
                ),
            )
        }

        val placeholder = buildString {
            appendLine("Pvelo stub output")
            appendLine("engine=$engineLabel")
            appendLine("source=${file.path}")
            appendLine("preset=${preset.name}")
            appendLine("originalBytes=${file.sizeBytes}")
        }

        val wrote = StubPlatformIO.writePlaceholderOutput(outputPath, placeholder)
        if (!wrote) {
            emit(
                CompressionEngineEvent.Failure(
                    jobId = jobId,
                    message = "Failed to write stub output to $outputPath",
                ),
            )
            return@flow
        }

        val ratio = presetRatio(preset)
        val compressedSize = (file.sizeBytes * ratio).toLong().coerceAtLeast(1L)

        emit(
            CompressionEngineEvent.Success(
                CompressionResult(
                    jobId = jobId,
                    originalPath = file.path,
                    outputPath = outputPath,
                    originalSizeBytes = file.sizeBytes,
                    compressedSizeBytes = compressedSize,
                    preset = preset,
                    category = supportedCategory,
                    completedAtEpochMs = PlatformCompression.currentTimeMillis(),
                ),
            ),
        )
    }

    private fun buildOutputName(displayName: String, label: String): String {
        val base = displayName.substringBeforeLast('.', displayName)
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "bin")
        return "${base}.${label.lowercase()}.compressed.$ext"
    }

    private fun presetRatio(preset: CompressionPreset): Double = when (preset) {
        CompressionPreset.Low -> 0.85
        CompressionPreset.Medium -> 0.65
        CompressionPreset.High -> 0.45
        CompressionPreset.Maximum -> 0.30
        CompressionPreset.Custom -> 0.55
    }
}
