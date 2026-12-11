package com.pvelo.domain.repository

import com.pvelo.domain.model.HistoryEntry
import kotlinx.coroutines.flow.Flow

interface HistoryRepository {
    fun observeHistory(): Flow<List<HistoryEntry>>
    suspend fun add(entry: HistoryEntry)
    suspend fun clear()
}
