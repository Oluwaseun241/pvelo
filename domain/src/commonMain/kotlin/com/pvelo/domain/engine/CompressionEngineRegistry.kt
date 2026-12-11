package com.pvelo.domain.engine

import com.pvelo.domain.model.FileCategory

interface CompressionEngineRegistry {
    fun engineFor(category: FileCategory): CompressionEngine?
    fun supportedCategories(): Set<FileCategory>
}
