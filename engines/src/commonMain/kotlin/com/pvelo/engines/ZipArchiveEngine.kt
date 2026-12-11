package com.pvelo.engines

import com.pvelo.domain.engine.CompressionEngine
import com.pvelo.domain.engine.CompressionEngineEvent
import com.pvelo.domain.engine.CompressionProgress
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionResult
import com.pvelo.domain.model.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class ZipArchiveEngine : CompressionEngine {
    override val supportedCategory: FileCategory = FileCategory.Archive

    override fun compress(
        jobId: String,
        file: CompressibleFile,
        options: CompressionOptions,
        outputDirectory: String,
        keepOriginal: Boolean,
    ): Flow<CompressionEngineEvent> = flow {
        emit(progress(jobId, 0.05f, "Preparing archive"))
        PlatformCompression.ensureDirectory(outputDirectory)

        val base = file.displayName.substringBeforeLast('.', file.displayName)
        val outputPath = outputDirectory.trimEnd('/', '\\') + "/$base.pvelo.zip"
        val params = options.toZipParams()

        emit(progress(jobId, 0.25f, "Zipping (${options.preset.name.lowercase()})"))

        val result = withContext(Dispatchers.Default) {
            PlatformCompression.compressToZip(
                inputPath = file.path,
                outputPath = outputPath,
                entryName = file.displayName,
                params = params,
            )
        }

        result.fold(
            onSuccess = { compressedSize ->
                emit(progress(jobId, 1f, "Done"))
                emit(
                    CompressionEngineEvent.Success(
                        CompressionResult(
                            jobId = jobId,
                            originalPath = file.path,
                            outputPath = outputPath,
                            originalSizeBytes = file.sizeBytes.takeIf { it > 0 }
                                ?: PlatformCompression.fileSize(file.path)
                                ?: compressedSize,
                            compressedSizeBytes = compressedSize,
                            preset = options.preset,
                            category = FileCategory.Archive,
                            completedAtEpochMs = PlatformCompression.currentTimeMillis(),
                        ),
                    ),
                )
            },
            onFailure = { error ->
                emit(
                    CompressionEngineEvent.Failure(
                        jobId = jobId,
                        message = error.message ?: "ZIP compression failed",
                    ),
                )
            },
        )
    }.flowOn(Dispatchers.Default)

    private fun progress(jobId: String, fraction: Float, message: String) =
        CompressionEngineEvent.Progress(
            CompressionProgress(jobId = jobId, fraction = fraction, message = message),
        )
}
