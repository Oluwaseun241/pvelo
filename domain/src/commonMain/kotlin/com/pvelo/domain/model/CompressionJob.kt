package com.pvelo.domain.model

data class CompressionJob(
    val id: String,
    val file: CompressibleFile,
    val preset: CompressionPreset,
    val status: JobStatus = JobStatus.Queued,
    val progress: Float = 0f,
    val progressMessage: String? = null,
    val keepOriginal: Boolean = true,
    val outputPath: String? = null,
    val compressedSizeBytes: Long? = null,
    val errorMessage: String? = null,
) {
    val savedBytes: Long
        get() = compressedSizeBytes?.let { (file.sizeBytes - it).coerceAtLeast(0) } ?: 0L
}
