package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory

/**
 * Soft/hard limits to avoid OOM and disk-full failures on large batches.
 */
object CompressionLimits {
    const val IMAGE_MAX_BYTES: Long = 250L * 1024L * 1024L // in-memory decode
    const val PDF_MAX_BYTES: Long = 500L * 1024L * 1024L
    const val OFFICE_MAX_BYTES: Long = 500L * 1024L * 1024L
    const val ARCHIVE_MAX_BYTES: Long = 2L * 1024L * 1024L * 1024L
    const val VIDEO_MAX_BYTES: Long = 8L * 1024L * 1024L * 1024L
    const val DISK_HEADROOM_BYTES: Long = 64L * 1024L * 1024L

    fun validateInput(file: CompressibleFile): String? {
        val size = file.sizeBytes
        if (size <= 0L) return null
        val limit = when (file.category) {
            FileCategory.Image -> IMAGE_MAX_BYTES
            FileCategory.Pdf -> PDF_MAX_BYTES
            FileCategory.Office -> OFFICE_MAX_BYTES
            FileCategory.Archive -> ARCHIVE_MAX_BYTES
            FileCategory.Video -> VIDEO_MAX_BYTES
            FileCategory.Unsupported -> return "Unsupported file type"
        }
        if (size > limit) {
            return "File is too large for ${file.category.name.lowercase()} compression " +
                "(${formatMb(size)} > ${formatMb(limit)} limit)."
        }
        return null
    }

    fun validateDiskSpace(inputSizeBytes: Long, availableBytes: Long?): String? {
        if (availableBytes == null) return null
        val needed = (inputSizeBytes.coerceAtLeast(1L) / 2L) + DISK_HEADROOM_BYTES
        if (availableBytes < needed) {
            return "Not enough free disk space (need ~${formatMb(needed)}, have ${formatMb(availableBytes)})."
        }
        return null
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            "${(mb / 1024.0).toInt()} GB"
        } else {
            "${mb.toInt()} MB"
        }
    }
}
