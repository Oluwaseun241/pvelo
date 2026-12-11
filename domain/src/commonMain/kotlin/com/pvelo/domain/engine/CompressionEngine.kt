package com.pvelo.domain.engine

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionResult
import com.pvelo.domain.model.FileCategory
import kotlinx.coroutines.flow.Flow

data class CompressionProgress(
    val jobId: String,
    val fraction: Float,
    val message: String? = null,
)

interface CompressionEngine {
    val supportedCategory: FileCategory

    fun compress(
        jobId: String,
        file: CompressibleFile,
        options: CompressionOptions,
        outputDirectory: String,
        keepOriginal: Boolean = true,
    ): Flow<CompressionEngineEvent>
}

sealed interface CompressionEngineEvent {
    data class Progress(val progress: CompressionProgress) : CompressionEngineEvent
    data class Success(val result: CompressionResult) : CompressionEngineEvent
    data class Failure(val jobId: String, val message: String) : CompressionEngineEvent
}
