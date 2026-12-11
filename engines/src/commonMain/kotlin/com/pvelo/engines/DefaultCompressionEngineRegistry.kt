package com.pvelo.engines

import com.pvelo.domain.engine.CompressionEngine
import com.pvelo.domain.engine.CompressionEngineRegistry
import com.pvelo.domain.model.FileCategory

class DefaultCompressionEngineRegistry(
    private val engines: List<CompressionEngine> = listOf(
        ImageCompressionEngine(),
        PdfCompressionEngine(),
        ZipArchiveEngine(),
        VideoCompressionEngine(),
        OfficeCompressionEngine(),
    ),
) : CompressionEngineRegistry {
    private val byCategory = engines.associateBy { it.supportedCategory }

    override fun engineFor(category: FileCategory): CompressionEngine? = byCategory[category]

    override fun supportedCategories(): Set<FileCategory> = byCategory.keys
}
