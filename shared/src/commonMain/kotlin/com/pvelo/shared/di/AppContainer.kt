package com.pvelo.shared.di

import com.pvelo.data.InMemoryJobQueueRepository
import com.pvelo.data.SqlDelightHistoryRepository
import com.pvelo.data.SqlDelightPreferencesRepository
import com.pvelo.data.db.DriverFactory
import com.pvelo.data.db.createDatabase
import com.pvelo.domain.detection.DefaultFileTypeDetector
import com.pvelo.domain.detection.FileTypeDetector
import com.pvelo.domain.engine.CompressionEngineRegistry
import com.pvelo.domain.repository.HistoryRepository
import com.pvelo.domain.repository.JobQueueRepository
import com.pvelo.domain.repository.PreferencesRepository
import com.pvelo.domain.repository.StorageProbe
import com.pvelo.domain.usecase.CancelJobUseCase
import com.pvelo.domain.usecase.CompressFilesUseCase
import com.pvelo.domain.usecase.MergeDocumentsUseCase
import com.pvelo.domain.usecase.ObserveHistoryUseCase
import com.pvelo.domain.usecase.ObserveJobsUseCase
import com.pvelo.engines.DefaultCompressionEngineRegistry
import com.pvelo.engines.PlatformCompression
import com.pvelo.engines.PlatformDocumentMerger
import com.pvelo.engines.PlatformStorageProbe

class AppContainer(
    driverFactory: DriverFactory,
    val outputDirectory: String,
) {
    private val database = createDatabase(driverFactory)

    val historyRepository: HistoryRepository = SqlDelightHistoryRepository(database)
    val preferencesRepository: PreferencesRepository = SqlDelightPreferencesRepository(database)
    val jobQueueRepository: JobQueueRepository = InMemoryJobQueueRepository()
    val fileTypeDetector: FileTypeDetector = DefaultFileTypeDetector()
    val engineRegistry: CompressionEngineRegistry = DefaultCompressionEngineRegistry()
    val storageProbe: StorageProbe = PlatformStorageProbe()

    val compressFiles: CompressFilesUseCase = CompressFilesUseCase(
        engineRegistry = engineRegistry,
        jobQueue = jobQueueRepository,
        historyRepository = historyRepository,
        storageProbe = storageProbe,
    )
    val mergeDocuments: MergeDocumentsUseCase = MergeDocumentsUseCase(
        jobQueue = jobQueueRepository,
        historyRepository = historyRepository,
        merger = PlatformDocumentMerger(),
        nowMillis = { PlatformCompression.currentTimeMillis() },
    )
    val observeJobs: ObserveJobsUseCase = ObserveJobsUseCase(jobQueueRepository)
    val observeHistory: ObserveHistoryUseCase = ObserveHistoryUseCase(historyRepository)
    val cancelJob: CancelJobUseCase = CancelJobUseCase(jobQueueRepository)
}
