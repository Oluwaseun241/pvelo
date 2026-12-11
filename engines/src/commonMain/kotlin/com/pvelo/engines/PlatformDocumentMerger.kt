package com.pvelo.engines

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.usecase.DocumentMerger

class PlatformDocumentMerger : DocumentMerger {
    override fun merge(
        files: List<CompressibleFile>,
        outputPath: String,
    ): Result<Long> {
        val paths = files.map { it.path }
        val kinds = files.map { file ->
            when (file.category) {
                FileCategory.Pdf -> "pdf"
                FileCategory.Image -> "image"
                else -> error("Cannot merge ${file.category.name.lowercase()} files")
            }
        }
        return PlatformCompression.mergeDocuments(paths, kinds, outputPath)
    }
}
