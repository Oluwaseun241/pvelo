package com.pvelo.domain.usecase

import com.pvelo.domain.model.HistoryEntry
import com.pvelo.domain.repository.HistoryRepository
import kotlinx.coroutines.flow.Flow

class ObserveHistoryUseCase(
    private val historyRepository: HistoryRepository,
) {
    operator fun invoke(): Flow<List<HistoryEntry>> = historyRepository.observeHistory()
}
