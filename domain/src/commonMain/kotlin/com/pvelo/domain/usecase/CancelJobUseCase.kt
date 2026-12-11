package com.pvelo.domain.usecase

import com.pvelo.domain.model.JobStatus
import com.pvelo.domain.repository.JobQueueRepository

class CancelJobUseCase(
    private val jobQueue: JobQueueRepository,
) {
    suspend operator fun invoke(jobId: String) {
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
}
