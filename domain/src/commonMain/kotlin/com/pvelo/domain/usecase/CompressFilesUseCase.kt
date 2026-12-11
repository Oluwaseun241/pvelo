package com.pvelo.domain.usecase

import com.pvelo.domain.engine.CompressionEngineEvent
import com.pvelo.domain.engine.CompressionEngineRegistry
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionResult
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.HistoryEntry
import com.pvelo.domain.model.JobStatus
import com.pvelo.domain.repository.HistoryRepository
import com.pvelo.domain.repository.JobQueueRepository
import com.pvelo.domain.repository.StorageProbe
import com.pvelo.domain.util.CompressionLimits
import com.pvelo.domain.util.FriendlyErrors
import com.pvelo.domain.util.OutputPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.random.Random

class CompressFilesUseCase(
    private val engineRegistry: CompressionEngineRegistry,
    private val jobQueue: JobQueueRepository,
    private val historyRepository: HistoryRepository,
    private val storageProbe: StorageProbe,
) {
    private val activeMutex = Mutex()
    private val activeJobs = mutableMapOf<String, Job>()

    suspend fun cancel(jobId: String) {
        activeMutex.withLock { activeJobs[jobId] }?.cancel(CancellationException("Cancelled by user"))
        val job = jobQueue.get(jobId) ?: return
        if (job.status == JobStatus.Completed || job.status == JobStatus.Cancelled) return
        jobQueue.update(
            job.copy(
                status = JobStatus.Cancelled,
                errorMessage = "Cancelled by user",
                progressMessage = "Cancelled",
            ),
        )
    }

    suspend fun cancelAll() {
        val snapshot = activeMutex.withLock { activeJobs.values.toList() }
        snapshot.forEach { it.cancel(CancellationException("Cancelled by user")) }
    }

    operator fun invoke(
        files: List<CompressibleFile>,
        options: CompressionOptions,
        outputDirectory: String,
        keepOriginal: Boolean = true,
    ): Flow<List<CompressionJob>> = channelFlow {
        val jobs = files.map { file ->
            CompressionJob(
                id = newId(),
                file = file,
                preset = options.preset,
                status = JobStatus.Queued,
                keepOriginal = keepOriginal,
                progressMessage = "Queued",
            )
        }
        jobQueue.enqueue(jobs)
        send(jobs)

        for (job in jobs) {
            currentCoroutineContext().ensureActive()
            val latest = jobQueue.get(job.id)
            if (latest?.status == JobStatus.Cancelled) {
                send(listOf(latest))
                continue
            }

            fun failed(message: String): CompressionJob = job.copy(
                status = JobStatus.Failed,
                progress = 0f,
                errorMessage = FriendlyErrors.of(message),
                progressMessage = "Failed",
            )

            if (job.file.category == FileCategory.Unsupported) {
                val item = failed("Unsupported file type")
                jobQueue.update(item)
                send(listOf(item))
                continue
            }

            val inputLimitReason = CompressionLimits.validateInput(job.file)
            if (inputLimitReason != null) {
                val item = failed(inputLimitReason)
                jobQueue.update(item)
                send(listOf(item))
                continue
            }

            val resolvedOutput = OutputPaths.resolveDirectory(
                file = job.file,
                mode = options.outputLocation,
                appDefaultDirectory = outputDirectory,
                customDirectory = options.customOutputDirectory,
            )
            val diskReason = CompressionLimits.validateDiskSpace(
                inputSizeBytes = job.file.sizeBytes,
                availableBytes = storageProbe.availableBytes(resolvedOutput),
            )
            if (diskReason != null) {
                val item = failed(diskReason)
                jobQueue.update(item)
                send(listOf(item))
                continue
            }

            val engine = engineRegistry.engineFor(job.file.category)
            if (engine == null) {
                val item = failed("No compression engine for ${job.file.category}")
                jobQueue.update(item)
                send(listOf(item))
                continue
            }

            val running = job.copy(
                status = JobStatus.Running,
                progress = 0f,
                progressMessage = "Starting…",
            )
            jobQueue.update(running)
            send(listOf(running))

            val child = launch {
                try {
                    engine.compress(
                        jobId = job.id,
                        file = job.file,
                        options = options,
                        outputDirectory = resolvedOutput,
                        keepOriginal = keepOriginal,
                    ).collect { event ->
                        ensureActive()
                        val cancelled = jobQueue.get(job.id)?.status == JobStatus.Cancelled
                        if (cancelled) throw CancellationException("Cancelled by user")

                        when (event) {
                            is CompressionEngineEvent.Progress -> {
                                val updated = running.copy(
                                    status = JobStatus.Running,
                                    progress = event.progress.fraction.coerceIn(0f, 1f),
                                    progressMessage = event.progress.message,
                                )
                                jobQueue.update(updated)
                                send(listOf(updated))
                            }

                            is CompressionEngineEvent.Success -> {
                                val completed = job.copy(
                                    status = JobStatus.Completed,
                                    progress = 1f,
                                    progressMessage = "Done",
                                    outputPath = event.result.outputPath,
                                    compressedSizeBytes = event.result.compressedSizeBytes,
                                )
                                jobQueue.update(completed)
                                persistHistory(event.result)
                                send(listOf(completed))
                            }

                            is CompressionEngineEvent.Failure -> {
                                val item = job.copy(
                                    status = JobStatus.Failed,
                                    errorMessage = FriendlyErrors.of(event.message),
                                    progressMessage = "Failed",
                                )
                                jobQueue.update(item)
                                send(listOf(item))
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    val cancelledJob = job.copy(
                        status = JobStatus.Cancelled,
                        errorMessage = "Cancelled by user",
                        progressMessage = "Cancelled",
                    )
                    jobQueue.update(cancelledJob)
                    send(listOf(cancelledJob))
                    throw cancelled
                } catch (error: Exception) {
                    val item = job.copy(
                        status = JobStatus.Failed,
                        errorMessage = FriendlyErrors.of(error.message),
                        progressMessage = "Failed",
                    )
                    jobQueue.update(item)
                    send(listOf(item))
                }
            }

            activeMutex.withLock { activeJobs[job.id] = child }
            try {
                child.join()
            } finally {
                activeMutex.withLock { activeJobs.remove(job.id) }
            }

            if (!isActive) break
        }
    }

    private suspend fun persistHistory(result: CompressionResult) {
        historyRepository.add(
            HistoryEntry(
                id = result.jobId,
                originalPath = result.originalPath,
                outputPath = result.outputPath,
                originalSizeBytes = result.originalSizeBytes,
                compressedSizeBytes = result.compressedSizeBytes,
                category = result.category,
                preset = result.preset,
                createdAtEpochMs = result.completedAtEpochMs,
            ),
        )
    }

    private fun newId(): String = buildString {
        append(Random.nextLong().toULong().toString(16))
        append('-')
        append(Random.nextInt().toUInt().toString(16))
    }
}
