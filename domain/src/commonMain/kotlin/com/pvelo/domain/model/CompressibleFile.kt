package com.pvelo.domain.model

data class CompressibleFile(
    val id: String,
    val displayName: String,
    val path: String,
    val sizeBytes: Long,
    val category: FileCategory,
    val mimeType: String? = null,
)
