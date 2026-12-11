package com.pvelo.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.pvelo.data.db.PveloDatabase
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.HistoryEntry
import com.pvelo.domain.repository.HistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SqlDelightHistoryRepository(
    private val database: PveloDatabase,
) : HistoryRepository {
    private val queries get() = database.pveloQueries

    override fun observeHistory(): Flow<List<HistoryEntry>> =
        queries.selectAllHistory()
            .asFlow()
            .mapToList(Dispatchers.IO)
            .map { rows -> rows.map { it.toDomain() } }

    override suspend fun add(entry: HistoryEntry) {
        withContext(Dispatchers.IO) {
            queries.insertHistory(
                id = entry.id,
                original_path = entry.originalPath,
                output_path = entry.outputPath,
                original_size_bytes = entry.originalSizeBytes,
                compressed_size_bytes = entry.compressedSizeBytes,
                category = entry.category.name,
                preset = entry.preset.name,
                created_at_epoch_ms = entry.createdAtEpochMs,
            )
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            queries.clearHistory()
        }
    }

    private fun com.pvelo.data.db.Compression_history.toDomain(): HistoryEntry =
        HistoryEntry(
            id = id,
            originalPath = original_path,
            outputPath = output_path,
            originalSizeBytes = original_size_bytes,
            compressedSizeBytes = compressed_size_bytes,
            category = runCatching { FileCategory.valueOf(category) }.getOrDefault(FileCategory.Unsupported),
            preset = runCatching { CompressionPreset.valueOf(preset) }.getOrDefault(CompressionPreset.Medium),
            createdAtEpochMs = created_at_epoch_ms,
        )
}
