package com.pvelo.domain.repository

import com.pvelo.domain.model.CompressionJob
import kotlinx.coroutines.flow.Flow

interface JobQueueRepository {
    fun observeJobs(): Flow<List<CompressionJob>>
    suspend fun enqueue(jobs: List<CompressionJob>)
    suspend fun update(job: CompressionJob)
    suspend fun get(jobId: String): CompressionJob?
    suspend fun clearCompleted()
}
