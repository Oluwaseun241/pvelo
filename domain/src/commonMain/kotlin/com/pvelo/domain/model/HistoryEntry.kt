package com.pvelo.domain.model

data class HistoryEntry(
    val id: String,
    val originalPath: String,
    val outputPath: String,
    val originalSizeBytes: Long,
    val compressedSizeBytes: Long,
    val category: FileCategory,
    val preset: CompressionPreset,
    val createdAtEpochMs: Long,
) {
    val savedBytes: Long get() = (originalSizeBytes - compressedSizeBytes).coerceAtLeast(0)
}
