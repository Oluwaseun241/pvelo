package com.pvelo.engines

import com.pvelo.domain.engine.CompressionEngine
import com.pvelo.domain.engine.CompressionEngineEvent
import com.pvelo.domain.engine.CompressionProgress
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionResult
import com.pvelo.domain.model.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VideoCompressionEngine : CompressionEngine {
    override val supportedCategory: FileCategory = FileCategory.Video

    override fun compress(
        jobId: String,
        file: CompressibleFile,
        options: CompressionOptions,
        outputDirectory: String,
        keepOriginal: Boolean,
    ): Flow<CompressionEngineEvent> = callbackFlow {
        trySend(progress(jobId, 0.05f, "Preparing video"))
        PlatformCompression.ensureDirectory(outputDirectory)

        val params = options.toVideoParams(jobId = jobId)
        val base = file.displayName.substringBeforeLast('.', file.displayName)
        val ext = params.container.fileExtension()
        val outputPath = outputDirectory.trimEnd('/', '\\') + "/$base.pvelo.$ext"
        val label = buildString {
            append("Transcoding → ")
            append(params.container.name.uppercase())
            if (params.stripAudio) append(" (no audio)")
            if (params.targetSizeBytes != null) append(" · target size")
        }
        trySend(progress(jobId, 0.08f, label))

        val job = launch(Dispatchers.IO) {
            val result = PlatformCompression.compressVideo(
                inputPath = file.path,
                outputPath = outputPath,
                params = params,
                onProgress = { fraction ->
                    if (isActive) {
                        val mapped = (0.08f + fraction.coerceIn(0f, 1f) * 0.9f).coerceIn(0.08f, 0.98f)
                        trySend(progress(jobId, mapped, label))
                    }
                },
            )

            result.fold(
                onSuccess = { compressedSize ->
                    trySend(progress(jobId, 1f, "Done"))
                    trySend(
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
                                category = FileCategory.Video,
                                completedAtEpochMs = PlatformCompression.currentTimeMillis(),
                            ),
                        ),
                    )
                },
                onFailure = { error ->
                    trySend(
                        CompressionEngineEvent.Failure(
                            jobId = jobId,
                            message = error.message ?: "Video compression failed",
                        ),
                    )
                },
            )
            close()
        }

        awaitClose {
            job.cancel()
            PlatformCompression.cancelActive(jobId)
        }
    }.flowOn(Dispatchers.IO)

    private fun progress(jobId: String, fraction: Float, message: String) =
        CompressionEngineEvent.Progress(
            CompressionProgress(jobId = jobId, fraction = fraction, message = message),
        )
}
