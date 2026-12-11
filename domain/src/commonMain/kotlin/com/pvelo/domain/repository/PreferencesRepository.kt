package com.pvelo.domain.repository

import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.ThemeMode
import com.pvelo.domain.model.VideoContainer
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    fun observeDefaultPreset(): Flow<CompressionPreset>
    suspend fun setDefaultPreset(preset: CompressionPreset)

    fun observeTargetSizeMb(): Flow<Int>
    suspend fun setTargetSizeMb(megabytes: Int)

    fun observeImageOutputFormat(): Flow<ImageOutputFormat>
    suspend fun setImageOutputFormat(format: ImageOutputFormat)

    fun observeVideoContainer(): Flow<VideoContainer>
    suspend fun setVideoContainer(container: VideoContainer)

    fun observeStripAudio(): Flow<Boolean>
    suspend fun setStripAudio(strip: Boolean)

    fun observeStripMetadata(): Flow<Boolean>
    suspend fun setStripMetadata(strip: Boolean)

    fun observeOutputLocationMode(): Flow<OutputLocationMode>
    suspend fun setOutputLocationMode(mode: OutputLocationMode)

    fun observeCustomOutputDirectory(): Flow<String?>
    suspend fun setCustomOutputDirectory(path: String?)

    fun observeThemeMode(): Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)

    fun observeOutputDirectory(): Flow<String?>
    suspend fun setOutputDirectory(path: String?)
}
