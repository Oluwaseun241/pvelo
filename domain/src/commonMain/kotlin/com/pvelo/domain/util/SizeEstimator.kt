package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.FileCategory

/**
 * Fallback heuristics when a live probe is unavailable (video / oversized / failed probe).
 * Tuned toward typical re-encode ratios rather than conservative keep-size guesses.
 */
object SizeEstimator {
    data class Estimate(
        val originalBytes: Long,
        val estimatedBytes: Long,
        val probing: Boolean = false,
        /** True when at least one file was measured with a real codec probe. */
        val measured: Boolean = false,
        /** True when any file fell back to heuristics (video, oversized, failure). */
        val usedHeuristicFallback: Boolean = false,
    ) {
        val savedBytes: Long get() = (originalBytes - estimatedBytes).coerceAtLeast(0)
    }

    fun estimateBatch(
        files: List<CompressibleFile>,
        preset: CompressionPreset,
        targetSizeBytes: Long? = null,
    ): Estimate {
        val original = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (original <= 0L || files.isEmpty()) {
            return Estimate(originalBytes = original, estimatedBytes = 0L)
        }
        val estimated = files.sumOf { file ->
            estimateFile(file, preset, targetSizeBytes)
        }
        return Estimate(originalBytes = original, estimatedBytes = estimated.coerceAtLeast(1L))
    }

    fun estimateFile(
        file: CompressibleFile,
        preset: CompressionPreset,
        targetSizeBytes: Long? = null,
    ): Long {
        val size = file.sizeBytes.coerceAtLeast(0L)
        if (size <= 0L) return 0L
        if (preset == CompressionPreset.Custom && targetSizeBytes != null && targetSizeBytes > 0L) {
            // Custom aims under target, but often lands lower — use target as ceiling fallback only.
            return minOf(size, targetSizeBytes)
        }
        val factor = factorFor(file.category, preset)
        return (size.toDouble() * factor).toLong().coerceIn(1L, size)
    }

    private fun factorFor(category: FileCategory, preset: CompressionPreset): Double = when (category) {
        FileCategory.Image -> when (preset) {
            CompressionPreset.Low -> 0.28
            CompressionPreset.Medium -> 0.08
            CompressionPreset.High -> 0.05
            CompressionPreset.Maximum -> 0.035
            CompressionPreset.Custom -> 0.07
        }
        FileCategory.Pdf -> when (preset) {
            CompressionPreset.Low -> 0.70
            CompressionPreset.Medium -> 0.40
            CompressionPreset.High -> 0.25
            CompressionPreset.Maximum -> 0.16
            CompressionPreset.Custom -> 0.35
        }
        FileCategory.Video -> when (preset) {
            CompressionPreset.Low -> 0.55
            CompressionPreset.Medium -> 0.28
            CompressionPreset.High -> 0.16
            CompressionPreset.Maximum -> 0.10
            CompressionPreset.Custom -> 0.22
        }
        FileCategory.Office -> when (preset) {
            CompressionPreset.Low -> 0.70
            CompressionPreset.Medium -> 0.42
            CompressionPreset.High -> 0.28
            CompressionPreset.Maximum -> 0.18
            CompressionPreset.Custom -> 0.35
        }
        FileCategory.Archive -> when (preset) {
            CompressionPreset.Low -> 0.95
            CompressionPreset.Medium -> 0.88
            CompressionPreset.High -> 0.82
            CompressionPreset.Maximum -> 0.78
            CompressionPreset.Custom -> 0.85
        }
        FileCategory.Unsupported -> 1.0
    }
}
