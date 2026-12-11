package com.pvelo.domain.usecase

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.HistoryEntry
import com.pvelo.domain.model.JobStatus
import com.pvelo.domain.repository.HistoryRepository
import com.pvelo.domain.repository.JobQueueRepository
import com.pvelo.domain.util.FriendlyErrors
import com.pvelo.domain.util.MergeEligibility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlin.random.Random

interface DocumentMerger {
    fun merge(
        files: List<CompressibleFile>,
        outputPath: String,
    ): Result<Long>
}

class MergeDocumentsUseCase(
    private val jobQueue: JobQueueRepository,
    private val historyRepository: HistoryRepository,
    private val merger: DocumentMerger,
    private val nowMillis: () -> Long,
) {
    operator fun invoke(
        files: List<CompressibleFile>,
        outputDirectory: String,
    ): Flow<List<CompressionJob>> = flow {
        require(MergeEligibility.canMerge(files)) {
            "Select at least two PDFs and/or images to merge."
        }

        val job = CompressionJob(
            id = newId(),
            file = CompressibleFile(
                id = "merge",
                displayName = "merged.pdf",
                path = files.joinToString(" + ") { it.displayName },
                sizeBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) },
                category = FileCategory.Pdf,
                mimeType = "application/pdf",
            ),
            preset = CompressionPreset.Medium,
            status = JobStatus.Queued,
            keepOriginal = true,
            progressMessage = "Queued",
        )
        jobQueue.enqueue(listOf(job))
        emit(listOf(job))

        val running = job.copy(
            status = JobStatus.Running,
            progress = 0.15f,
            progressMessage = "Merging documents…",
        )
        jobQueue.update(running)
        emit(listOf(running))

        val dir = outputDirectory.trimEnd('/', '\\')
        val outputPath = "$dir/merged.pvelo.pdf"

        val result = withContext(Dispatchers.Default) {
            merger.merge(files, outputPath)
        }

        result.fold(
            onSuccess = { size ->
                val completed = job.copy(
                    status = JobStatus.Completed,
                    progress = 1f,
                    progressMessage = "Done",
                    outputPath = outputPath,
                    compressedSizeBytes = size,
                )
                jobQueue.update(completed)
                historyRepository.add(
                    HistoryEntry(
                        id = job.id,
                        originalPath = files.joinToString(" + ") { it.path },
                        outputPath = outputPath,
                        originalSizeBytes = job.file.sizeBytes,
                        compressedSizeBytes = size,
                        category = FileCategory.Pdf,
                        preset = CompressionPreset.Medium,
                        createdAtEpochMs = nowMillis(),
                    ),
                )
                emit(listOf(completed))
            },
            onFailure = { error ->
                val failed = job.copy(
                    status = JobStatus.Failed,
                    errorMessage = FriendlyErrors.of(error.message),
                    progressMessage = "Failed",
                )
                jobQueue.update(failed)
                emit(listOf(failed))
            },
        )
    }

    private fun newId(): String = buildString {
        append(Random.nextLong().toULong().toString(16))
        append('-')
        append(Random.nextInt().toUInt().toString(16))
    }
}
