package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory

object MergeEligibility {
    fun isMergeable(file: CompressibleFile): Boolean =
        file.category == FileCategory.Pdf || file.category == FileCategory.Image

    fun canMerge(files: List<CompressibleFile>): Boolean =
        files.size >= 2 && files.all(::isMergeable)

    fun mergeableCount(files: List<CompressibleFile>): Int =
        files.count(::isMergeable)

    /**
     * Human-readable reason merge is unavailable, or null when [canMerge] is true.
     * Used to explain Office / video / single-file selections on Home.
     */
    fun unavailableReason(files: List<CompressibleFile>): String? {
        if (canMerge(files)) return null
        if (files.size < 2) {
            return if (files.isEmpty()) null else "Add at least two PDFs or images to merge."
        }
        val blockers = files
            .filterNot(::isMergeable)
            .map { it.category }
            .distinct()
        val labels = blockers.joinToString(", ") { categoryLabel(it) }
        return when {
            FileCategory.Office in blockers ->
                "Merge supports PDFs and images. Remove Office files ($labels) to merge."
            blockers.isNotEmpty() ->
                "Merge supports PDFs and images. Remove unsupported types ($labels)."
            else -> "Merge supports PDFs and images."
        }
    }

    private fun categoryLabel(category: FileCategory): String = when (category) {
        FileCategory.Image -> "image"
        FileCategory.Pdf -> "PDF"
        FileCategory.Archive -> "ZIP"
        FileCategory.Video -> "video"
        FileCategory.Office -> "Office"
        FileCategory.Unsupported -> "other"
    }
}
