package com.pvelo.data

import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.JobStatus
import com.pvelo.domain.repository.JobQueueRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class InMemoryJobQueueRepository : JobQueueRepository {
    private val mutex = Mutex()
    private val jobs = MutableStateFlow<List<CompressionJob>>(emptyList())

    override fun observeJobs(): Flow<List<CompressionJob>> = jobs.asStateFlow()

    override suspend fun enqueue(jobs: List<CompressionJob>) {
        mutex.withLock {
            this.jobs.update { current -> current + jobs }
        }
    }

    override suspend fun update(job: CompressionJob) {
        mutex.withLock {
            jobs.update { current ->
                val index = current.indexOfFirst { it.id == job.id }
                if (index < 0) {
                    current + job
                } else {
                    current.toMutableList().also { it[index] = job }
                }
            }
        }
    }

    override suspend fun get(jobId: String): CompressionJob? =
        jobs.value.firstOrNull { it.id == jobId }

    override suspend fun clearCompleted() {
        mutex.withLock {
            jobs.update { current ->
                current.filterNot {
                    it.status == JobStatus.Completed ||
                        it.status == JobStatus.Failed ||
                        it.status == JobStatus.Cancelled
                }
            }
        }
    }
}
