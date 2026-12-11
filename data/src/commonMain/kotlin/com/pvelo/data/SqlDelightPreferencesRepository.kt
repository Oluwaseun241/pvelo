package com.pvelo.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.pvelo.data.db.PveloDatabase
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.ThemeMode
import com.pvelo.domain.model.VideoContainer
import com.pvelo.domain.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SqlDelightPreferencesRepository(
    private val database: PveloDatabase,
) : PreferencesRepository {
    private val queries get() = database.pveloQueries

    override fun observeDefaultPreset(): Flow<CompressionPreset> =
        queries.getPreference(KEY_DEFAULT_PRESET)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.let { runCatching { CompressionPreset.valueOf(it) }.getOrNull() }
                    ?: CompressionPreset.Medium
            }

    override suspend fun setDefaultPreset(preset: CompressionPreset) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_DEFAULT_PRESET, preset.name)
        }
    }

    override fun observeTargetSizeMb(): Flow<Int> =
        queries.getPreference(KEY_TARGET_SIZE_MB)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.toIntOrNull()?.coerceIn(1, 1024) ?: DEFAULT_TARGET_MB
            }

    override suspend fun setTargetSizeMb(megabytes: Int) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_TARGET_SIZE_MB, megabytes.coerceIn(1, 1024).toString())
        }
    }

    override fun observeImageOutputFormat(): Flow<ImageOutputFormat> =
        queries.getPreference(KEY_IMAGE_FORMAT)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.let { runCatching { ImageOutputFormat.valueOf(it) }.getOrNull() }
                    ?: ImageOutputFormat.Jpeg
            }

    override suspend fun setImageOutputFormat(format: ImageOutputFormat) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_IMAGE_FORMAT, format.name)
        }
    }

    override fun observeVideoContainer(): Flow<VideoContainer> =
        queries.getPreference(KEY_VIDEO_CONTAINER)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.let { runCatching { VideoContainer.valueOf(it) }.getOrNull() }
                    ?: VideoContainer.Mp4
            }

    override suspend fun setVideoContainer(container: VideoContainer) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_VIDEO_CONTAINER, container.name)
        }
    }

    override fun observeStripAudio(): Flow<Boolean> =
        queries.getPreference(KEY_STRIP_AUDIO)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value -> value == "true" }

    override suspend fun setStripAudio(strip: Boolean) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_STRIP_AUDIO, strip.toString())
        }
    }

    override fun observeStripMetadata(): Flow<Boolean> =
        queries.getPreference(KEY_STRIP_METADATA)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value -> value != "false" }

    override suspend fun setStripMetadata(strip: Boolean) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_STRIP_METADATA, strip.toString())
        }
    }

    override fun observeOutputLocationMode(): Flow<OutputLocationMode> =
        queries.getPreference(KEY_OUTPUT_LOCATION)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.let { runCatching { OutputLocationMode.valueOf(it) }.getOrNull() }
                    ?: OutputLocationMode.AppDefault
            }

    override suspend fun setOutputLocationMode(mode: OutputLocationMode) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_OUTPUT_LOCATION, mode.name)
        }
    }

    override fun observeCustomOutputDirectory(): Flow<String?> =
        queries.getPreference(KEY_CUSTOM_OUTPUT_DIR)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)

    override suspend fun setCustomOutputDirectory(path: String?) {
        withContext(Dispatchers.IO) {
            if (path.isNullOrBlank()) {
                queries.deletePreference(KEY_CUSTOM_OUTPUT_DIR)
            } else {
                queries.setPreference(KEY_CUSTOM_OUTPUT_DIR, path)
            }
        }
    }

    override fun observeThemeMode(): Flow<ThemeMode> =
        queries.getPreference(KEY_THEME_MODE)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)
            .map { value ->
                value?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.System
            }

    override suspend fun setThemeMode(mode: ThemeMode) {
        withContext(Dispatchers.IO) {
            queries.setPreference(KEY_THEME_MODE, mode.name)
        }
    }

    override fun observeOutputDirectory(): Flow<String?> =
        queries.getPreference(KEY_OUTPUT_DIR)
            .asFlow()
            .mapToOneOrNull(Dispatchers.IO)

    override suspend fun setOutputDirectory(path: String?) {
        withContext(Dispatchers.IO) {
            if (path.isNullOrBlank()) {
                queries.deletePreference(KEY_OUTPUT_DIR)
            } else {
                queries.setPreference(KEY_OUTPUT_DIR, path)
            }
        }
    }

    private companion object {
        const val KEY_DEFAULT_PRESET = "default_preset"
        const val KEY_OUTPUT_DIR = "output_directory"
        const val KEY_TARGET_SIZE_MB = "target_size_mb"
        const val KEY_IMAGE_FORMAT = "image_output_format"
        const val KEY_VIDEO_CONTAINER = "video_container"
        const val KEY_STRIP_AUDIO = "strip_audio"
        const val KEY_STRIP_METADATA = "strip_metadata"
        const val KEY_OUTPUT_LOCATION = "output_location_mode"
        const val KEY_CUSTOM_OUTPUT_DIR = "custom_output_directory"
        const val KEY_THEME_MODE = "theme_mode"
        const val DEFAULT_TARGET_MB = 5
    }
}
