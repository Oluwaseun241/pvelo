package com.pvelo.shared.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionJob
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.model.HistoryEntry
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.JobStatus
import com.pvelo.domain.model.OutputLocationMode
import com.pvelo.domain.model.ThemeMode
import com.pvelo.domain.model.VideoContainer
import com.pvelo.domain.util.MergeEligibility
import com.pvelo.domain.util.SizeEstimator
import com.pvelo.engines.OutputSizeProber
import com.pvelo.engines.PlatformCompression
import com.pvelo.shared.di.AppContainer
import com.pvelo.shared.navigation.AppScreen
import com.pvelo.shared.platform.PickedFile
import com.pvelo.shared.platform.PlatformFeatures
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

data class AppUiState(
    val screen: AppScreen = AppScreen.Home,
    val selectedFiles: List<CompressibleFile> = emptyList(),
    val preset: CompressionPreset = CompressionPreset.Medium,
    val targetSizeMb: Int = 5,
    val imageOutputFormat: ImageOutputFormat = ImageOutputFormat.Jpeg,
    val videoContainer: VideoContainer = VideoContainer.Mp4,
    val stripAudio: Boolean = false,
    val stripMetadata: Boolean = true,
    val outputLocation: OutputLocationMode = OutputLocationMode.AppDefault,
    val customOutputDirectory: String? = null,
    val themeMode: ThemeMode = ThemeMode.System,
    val historyFilter: FileCategory? = null,
    val keepOriginal: Boolean = true,
    val isCompressing: Boolean = false,
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val estimatedOriginalBytes: Long = 0L,
    val estimatedOutputBytes: Long = 0L,
    val estimateProbing: Boolean = false,
    val estimateMeasured: Boolean = false,
    val estimateUsedFallback: Boolean = false,
) {
    val categories: Set<FileCategory>
        get() = selectedFiles.map { it.category }.toSet()

    val showImageOptions: Boolean get() = FileCategory.Image in categories
    val showVideoOptions: Boolean get() = FileCategory.Video in categories
    val showStripMetadata: Boolean
        get() = categories.any {
            it == FileCategory.Image || it == FileCategory.Pdf || it == FileCategory.Video
        }

    val canMerge: Boolean get() = MergeEligibility.canMerge(selectedFiles)
    val mergeUnavailableReason: String? get() = MergeEligibility.unavailableReason(selectedFiles)
}

class AppViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val jobs: StateFlow<List<CompressionJob>> = container.observeJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val history: StateFlow<List<HistoryEntry>> = container.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var compressJob: Job? = null
    private var estimateJob: Job? = null

    init {
        viewModelScope.launch {
            container.preferencesRepository.observeDefaultPreset().collect { preset ->
                _uiState.update { it.copy(preset = preset) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeTargetSizeMb().collect { mb ->
                _uiState.update { it.copy(targetSizeMb = mb) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeImageOutputFormat().collect { format ->
                _uiState.update { it.copy(imageOutputFormat = format) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeVideoContainer().collect { containerOption ->
                _uiState.update { it.copy(videoContainer = containerOption) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeStripAudio().collect { strip ->
                _uiState.update { it.copy(stripAudio = strip) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeStripMetadata().collect { strip ->
                _uiState.update { it.copy(stripMetadata = strip) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeOutputLocationMode().collect { mode ->
                _uiState.update { it.copy(outputLocation = mode) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeCustomOutputDirectory().collect { path ->
                _uiState.update { it.copy(customOutputDirectory = path) }
            }
        }
        viewModelScope.launch {
            container.preferencesRepository.observeThemeMode().collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }
        // Keep mobile on supported output/video modes even if desktop prefs leak in.
        _uiState.update { state ->
            val video = state.videoContainer.takeIf { it in PlatformFeatures.videoContainers }
                ?: PlatformFeatures.videoContainers.first()
            val output = state.outputLocation.takeIf { it in PlatformFeatures.outputLocationModes }
                ?: PlatformFeatures.outputLocationModes.first()
            state.copy(videoContainer = video, outputLocation = output)
        }
    }

    fun navigate(screen: AppScreen) {
        _uiState.update { it.copy(screen = screen) }
        if (screen == AppScreen.CompressOptions) {
            scheduleSizeEstimate()
        }
    }

    fun setImporting(busy: Boolean) {
        _uiState.update {
            it.copy(
                isImporting = busy,
                statusMessage = if (busy) "Importing files…" else it.statusMessage,
            )
        }
    }

    fun addPickedFiles(picked: List<PickedFile>) {
        val detected = picked.map { file ->
            CompressibleFile(
                id = Random.nextLong().toULong().toString(16),
                displayName = file.displayName,
                path = file.path,
                sizeBytes = file.sizeBytes,
                category = container.fileTypeDetector.detect(file.displayName, file.mimeType),
                mimeType = file.mimeType,
            )
        }
        _uiState.update { state ->
            val merged = (state.selectedFiles + detected)
                .distinctBy { it.path }
            state.copy(selectedFiles = merged, statusMessage = null)
        }
        if (_uiState.value.screen == AppScreen.CompressOptions) {
            scheduleSizeEstimate()
        }
    }

    fun removeFile(fileId: String) {
        _uiState.update { state ->
            state.copy(selectedFiles = state.selectedFiles.filterNot { it.id == fileId })
        }
        if (_uiState.value.screen == AppScreen.CompressOptions) {
            scheduleSizeEstimate()
        }
    }

    fun clearFiles() {
        estimateJob?.cancel()
        _uiState.update {
            it.copy(
                selectedFiles = emptyList(),
                estimatedOriginalBytes = 0L,
                estimatedOutputBytes = 0L,
                estimateProbing = false,
                estimateMeasured = false,
                estimateUsedFallback = false,
            )
        }
    }

    fun measureExactSize() {
        val state = _uiState.value
        if (state.screen != AppScreen.CompressOptions || state.selectedFiles.isEmpty() || state.estimateProbing) {
            return
        }
        estimateJob?.cancel()
        estimateJob = viewModelScope.launch {
            _uiState.update { it.copy(estimateProbing = true, statusMessage = "Measuring output size…") }
            val snapshot = _uiState.value
            val options = CompressionOptions.from(
                preset = snapshot.preset,
                targetSizeMb = snapshot.targetSizeMb.takeIf { snapshot.preset == CompressionPreset.Custom },
                imageOutputFormat = snapshot.imageOutputFormat,
                videoContainer = snapshot.videoContainer,
                stripAudio = snapshot.stripAudio,
                stripMetadata = snapshot.stripMetadata,
                outputLocation = snapshot.outputLocation,
                customOutputDirectory = snapshot.customOutputDirectory,
            )
            val files = snapshot.selectedFiles
            try {
                val estimate = withContext(Dispatchers.Default) {
                    OutputSizeProber.probeBatch(
                        files = files,
                        options = options,
                        isActive = { coroutineContext.isActive },
                    )
                }
                ensureActive()
                val latest = _uiState.value
                if (latest.selectedFiles != files ||
                    latest.preset != snapshot.preset ||
                    latest.targetSizeMb != snapshot.targetSizeMb ||
                    latest.imageOutputFormat != snapshot.imageOutputFormat ||
                    latest.videoContainer != snapshot.videoContainer ||
                    latest.stripAudio != snapshot.stripAudio
                ) {
                    scheduleSizeEstimate()
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        estimatedOriginalBytes = estimate.originalBytes,
                        estimatedOutputBytes = estimate.estimatedBytes,
                        estimateProbing = false,
                        estimateMeasured = estimate.measured,
                        estimateUsedFallback = estimate.usedHeuristicFallback,
                        statusMessage = null,
                    )
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(estimateProbing = false, statusMessage = null) }
                scheduleSizeEstimate()
                throw cancelled
            } catch (error: Exception) {
                scheduleSizeEstimate()
                _uiState.update {
                    it.copy(
                        estimateProbing = false,
                        statusMessage = error.message ?: "Could not measure size",
                    )
                }
            }
        }
    }

    fun cancelSizeMeasurement() {
        estimateJob?.cancel()
        estimateJob = null
        _uiState.update { it.copy(estimateProbing = false, statusMessage = null) }
        scheduleSizeEstimate()
    }

    fun moveSelectedFile(index: Int, delta: Int) {
        _uiState.update { state ->
            val list = state.selectedFiles.toMutableList()
            val target = index + delta
            if (index !in list.indices || target !in list.indices) return@update state
            val item = list.removeAt(index)
            list.add(target, item)
            state.copy(selectedFiles = list)
        }
    }

    fun setPreset(preset: CompressionPreset) {
        _uiState.update { it.copy(preset = preset) }
        viewModelScope.launch {
            container.preferencesRepository.setDefaultPreset(preset)
        }
        scheduleSizeEstimate()
    }

    fun setTargetSizeMb(megabytes: Int) {
        val clamped = megabytes.coerceIn(1, 1024)
        _uiState.update { it.copy(targetSizeMb = clamped) }
        viewModelScope.launch {
            container.preferencesRepository.setTargetSizeMb(clamped)
        }
        scheduleSizeEstimate()
    }

    fun setImageOutputFormat(format: ImageOutputFormat) {
        _uiState.update { it.copy(imageOutputFormat = format) }
        viewModelScope.launch {
            container.preferencesRepository.setImageOutputFormat(format)
        }
        scheduleSizeEstimate()
    }

    fun setVideoContainer(videoContainer: VideoContainer) {
        _uiState.update { it.copy(videoContainer = videoContainer) }
        viewModelScope.launch {
            container.preferencesRepository.setVideoContainer(videoContainer)
        }
        scheduleSizeEstimate()
    }

    fun setStripAudio(strip: Boolean) {
        _uiState.update { it.copy(stripAudio = strip) }
        viewModelScope.launch {
            container.preferencesRepository.setStripAudio(strip)
        }
        scheduleSizeEstimate()
    }

    fun setStripMetadata(strip: Boolean) {
        _uiState.update { it.copy(stripMetadata = strip) }
        viewModelScope.launch {
            container.preferencesRepository.setStripMetadata(strip)
        }
        scheduleSizeEstimate()
    }

    fun setOutputLocation(mode: OutputLocationMode) {
        _uiState.update { it.copy(outputLocation = mode) }
        viewModelScope.launch {
            container.preferencesRepository.setOutputLocationMode(mode)
        }
    }

    fun setCustomOutputDirectory(path: String?) {
        val cleaned = path?.trim()?.takeIf { it.isNotEmpty() }
        _uiState.update { it.copy(customOutputDirectory = cleaned) }
        viewModelScope.launch {
            container.preferencesRepository.setCustomOutputDirectory(cleaned)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch {
            container.preferencesRepository.setThemeMode(mode)
        }
    }

    fun setHistoryFilter(category: FileCategory?) {
        _uiState.update { it.copy(historyFilter = category) }
    }

    fun rerunLastJob() {
        val last = history.value.firstOrNull() ?: return
        val file = CompressibleFile(
            id = Random.nextLong().toULong().toString(16),
            displayName = last.originalPath.substringAfterLast('/').substringAfterLast('\\'),
            path = last.originalPath,
            sizeBytes = last.originalSizeBytes,
            category = last.category,
            mimeType = null,
        )
        _uiState.update {
            it.copy(
                selectedFiles = listOf(file),
                preset = last.preset,
                screen = AppScreen.CompressOptions,
                statusMessage = "Re-running last job",
            )
        }
        viewModelScope.launch {
            container.preferencesRepository.setDefaultPreset(last.preset)
        }
    }

    fun startCompression() {
        val state = _uiState.value
        if (state.selectedFiles.isEmpty() || state.isCompressing) return
        if (state.estimateProbing) cancelSizeMeasurement()

        val options = CompressionOptions.from(
            preset = state.preset,
            targetSizeMb = state.targetSizeMb.takeIf { state.preset == CompressionPreset.Custom },
            imageOutputFormat = state.imageOutputFormat,
            videoContainer = state.videoContainer,
            stripAudio = state.stripAudio,
            stripMetadata = state.stripMetadata,
            outputLocation = state.outputLocation,
            customOutputDirectory = state.customOutputDirectory,
        )
        val outputDir = container.outputDirectory
        _uiState.update {
            it.copy(
                isCompressing = true,
                screen = AppScreen.Progress,
                statusMessage = "Compressing…",
            )
        }

        compressJob?.cancel()
        compressJob = viewModelScope.launch {
            try {
                container.compressFiles(
                    files = state.selectedFiles,
                    options = options,
                    outputDirectory = outputDir,
                    keepOriginal = state.keepOriginal,
                ).collect { /* job queue drives UI */ }

                val failed = jobs.value.count { it.status == JobStatus.Failed }
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        screen = AppScreen.Results,
                        statusMessage = if (failed > 0) {
                            "Finished with $failed issue(s)"
                        } else {
                            "Compression finished"
                        },
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        statusMessage = error.message ?: "Compression failed",
                    )
                }
            }
        }
    }

    fun startMerge() {
        val state = _uiState.value
        if (!state.canMerge || state.isCompressing) return

        _uiState.update {
            it.copy(
                isCompressing = true,
                screen = AppScreen.Progress,
                statusMessage = "Merging…",
            )
        }

        compressJob?.cancel()
        compressJob = viewModelScope.launch {
            try {
                container.mergeDocuments(
                    files = state.selectedFiles,
                    outputDirectory = container.outputDirectory,
                ).collect { /* job queue drives UI */ }

                val failed = jobs.value.count { it.status == JobStatus.Failed }
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        screen = AppScreen.Results,
                        statusMessage = if (failed > 0) {
                            "Merge failed"
                        } else {
                            "Merge finished"
                        },
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isCompressing = false,
                        statusMessage = error.message ?: "Merge failed",
                    )
                }
            }
        }
    }

    fun cancelJob(jobId: String) {
        viewModelScope.launch {
            container.compressFiles.cancel(jobId)
            PlatformCompression.cancelActive(jobId)
            container.cancelJob(jobId)
        }
    }

    fun cancelAll() {
        compressJob?.cancel()
        viewModelScope.launch {
            container.compressFiles.cancelAll()
            jobs.value
                .filter { it.status == JobStatus.Running || it.status == JobStatus.Queued }
                .forEach { job ->
                    PlatformCompression.cancelActive(job.id)
                    container.cancelJob(job.id)
                }
            _uiState.update { it.copy(isCompressing = false, statusMessage = "Cancelled") }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            container.historyRepository.clear()
        }
    }

    fun completedResults(): List<CompressionJob> =
        jobs.value.filter { it.status == JobStatus.Completed }

    private fun scheduleSizeEstimate() {
        // Instant heuristics by default. Exact codec probing is opt-in via measureExactSize().
        estimateJob?.cancel()
        estimateJob = null
        val state = _uiState.value
        if (state.screen != AppScreen.CompressOptions || state.selectedFiles.isEmpty()) {
            _uiState.update {
                it.copy(
                    estimatedOriginalBytes = state.selectedFiles.sumOf { file -> file.sizeBytes.coerceAtLeast(0L) },
                    estimatedOutputBytes = 0L,
                    estimateProbing = false,
                    estimateMeasured = false,
                    estimateUsedFallback = false,
                )
            }
            return
        }
        val estimate = SizeEstimator.estimateBatch(
            files = state.selectedFiles,
            preset = state.preset,
            targetSizeBytes = state.targetSizeMb.takeIf { state.preset == CompressionPreset.Custom }
                ?.let { it.toLong() * 1024L * 1024L },
        )
        _uiState.update {
            it.copy(
                estimatedOriginalBytes = estimate.originalBytes,
                estimatedOutputBytes = estimate.estimatedBytes,
                estimateProbing = false,
                estimateMeasured = false,
                estimateUsedFallback = false,
            )
        }
    }

    fun onClearedPublic() {
        compressJob?.cancel()
        estimateJob?.cancel()
        onCleared()
    }
}
