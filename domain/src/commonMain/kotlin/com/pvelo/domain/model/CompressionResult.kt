package com.pvelo.domain.model

data class CompressionResult(
    val jobId: String,
    val originalPath: String,
    val outputPath: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val preset: CompressionPreset,
    val category: FileCategory,
    val completedAtEpochMs: Long,
) {
    val savedBytes: Long get() = (originalSizeBytes - compressedSizeBytes).coerceAtLeast(0)
    val compressionRatioPercent: Float
        get() = if (originalSizeBytes <= 0L) {
            0f
        } else {
            (savedBytes.toFloat() / originalSizeBytes.toFloat()) * 100f
        }
}
