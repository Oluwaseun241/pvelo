package com.pvelo.domain.usecase

import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.repository.JobQueueRepository
import kotlinx.coroutines.flow.Flow

class ObserveJobsUseCase(
    private val jobQueue: JobQueueRepository,
) {
    operator fun invoke(): Flow<List<CompressionJob>> = jobQueue.observeJobs()
}
