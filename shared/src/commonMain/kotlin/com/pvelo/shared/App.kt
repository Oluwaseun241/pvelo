package com.pvelo.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pvelo.shared.di.AppContainer
import com.pvelo.shared.navigation.AppScreen
import com.pvelo.shared.platform.PlatformBackHandler
import com.pvelo.shared.platform.PlatformContext
import com.pvelo.shared.platform.createDriverFactory
import com.pvelo.shared.platform.rememberFilePickerLauncher
import com.pvelo.shared.ui.AppViewModel
import com.pvelo.shared.ui.screens.AppSettingsScreen
import com.pvelo.shared.ui.screens.CompressOptionsScreen
import com.pvelo.shared.ui.screens.HistoryScreen
import com.pvelo.shared.ui.screens.HomeScreen
import com.pvelo.shared.ui.screens.MergeScreen
import com.pvelo.shared.ui.screens.ProgressScreen
import com.pvelo.shared.ui.screens.ResultsScreen
import com.pvelo.shared.ui.theme.PveloTheme

@Composable
fun App(
    platformContext: PlatformContext,
) {
    val container = remember(platformContext) {
        AppContainer(
            driverFactory = createDriverFactory(platformContext),
            outputDirectory = com.pvelo.shared.platform.defaultOutputDirectory(platformContext),
        )
    }
    val viewModel = remember(container) { AppViewModel(container) }
    DisposableEffect(viewModel) {
        onDispose { viewModel.onClearedPublic() }
    }
    val uiState by viewModel.uiState.collectAsState()
    val jobs by viewModel.jobs.collectAsState()
    val history by viewModel.history.collectAsState()
    val filePicker = rememberFilePickerLauncher(
        onFilesPicked = viewModel::addPickedFiles,
        onBusyChanged = viewModel::setImporting,
    )
    val filteredHistory = remember(history, uiState.historyFilter) {
        if (uiState.historyFilter == null) history
        else history.filter { it.category == uiState.historyFilter }
    }

    val canGoBack = when (uiState.screen) {
        AppScreen.Home, AppScreen.Progress -> false
        else -> true
    }
    PlatformBackHandler(enabled = canGoBack) {
        when (uiState.screen) {
            AppScreen.CompressOptions,
            AppScreen.AppSettings,
            AppScreen.Merge,
            AppScreen.History,
            -> viewModel.navigate(AppScreen.Home)
            AppScreen.Results -> {
                viewModel.clearFiles()
                viewModel.navigate(AppScreen.Home)
            }
            else -> Unit
        }
    }

    PveloTheme(themeMode = uiState.themeMode) {
        Box {
            when (uiState.screen) {
                AppScreen.Home -> HomeScreen(
                    files = uiState.selectedFiles,
                    canMerge = uiState.canMerge,
                    mergeUnavailableReason = uiState.mergeUnavailableReason,
                    isImporting = uiState.isImporting,
                    filePicker = filePicker,
                    onRemoveFile = viewModel::removeFile,
                    onClearFiles = viewModel::clearFiles,
                    onContinue = { viewModel.navigate(AppScreen.CompressOptions) },
                    onMerge = { viewModel.navigate(AppScreen.Merge) },
                    onOpenHistory = { viewModel.navigate(AppScreen.History) },
                    onOpenSettings = { viewModel.navigate(AppScreen.AppSettings) },
                    onFilesDropped = viewModel::addPickedFiles,
                )

                AppScreen.CompressOptions -> CompressOptionsScreen(
                    preset = uiState.preset,
                    targetSizeMb = uiState.targetSizeMb,
                    imageOutputFormat = uiState.imageOutputFormat,
                    videoContainer = uiState.videoContainer,
                    stripAudio = uiState.stripAudio,
                    stripMetadata = uiState.stripMetadata,
                    outputLocation = uiState.outputLocation,
                    customOutputDirectory = uiState.customOutputDirectory,
                    fileCount = uiState.selectedFiles.size,
                    showImageOptions = uiState.showImageOptions,
                    showVideoOptions = uiState.showVideoOptions,
                    showStripMetadata = uiState.showStripMetadata,
                    originalBytes = uiState.estimatedOriginalBytes,
                    estimatedBytes = uiState.estimatedOutputBytes,
                    estimateProbing = uiState.estimateProbing,
                    estimateMeasured = uiState.estimateMeasured,
                    estimateUsedFallback = uiState.estimateUsedFallback,
                    onPresetSelected = viewModel::setPreset,
                    onTargetSizeMbChanged = viewModel::setTargetSizeMb,
                    onImageFormatSelected = viewModel::setImageOutputFormat,
                    onVideoContainerSelected = viewModel::setVideoContainer,
                    onStripAudioChanged = viewModel::setStripAudio,
                    onStripMetadataChanged = viewModel::setStripMetadata,
                    onOutputLocationSelected = viewModel::setOutputLocation,
                    onCustomOutputDirectoryChanged = viewModel::setCustomOutputDirectory,
                    onMeasureExact = viewModel::measureExactSize,
                    onCancelMeasure = viewModel::cancelSizeMeasurement,
                    onBack = { viewModel.navigate(AppScreen.Home) },
                    onStart = viewModel::startCompression,
                )

                AppScreen.AppSettings -> AppSettingsScreen(
                    themeMode = uiState.themeMode,
                    onThemeModeSelected = viewModel::setThemeMode,
                    onBack = { viewModel.navigate(AppScreen.Home) },
                )

                AppScreen.Merge -> MergeScreen(
                    files = uiState.selectedFiles,
                    onMoveUp = { index -> viewModel.moveSelectedFile(index, -1) },
                    onMoveDown = { index -> viewModel.moveSelectedFile(index, 1) },
                    onBack = { viewModel.navigate(AppScreen.Home) },
                    onStart = viewModel::startMerge,
                )

                AppScreen.Progress -> ProgressScreen(
                    jobs = jobs,
                    isCompressing = uiState.isCompressing,
                    onCancelJob = viewModel::cancelJob,
                    onCancelAll = viewModel::cancelAll,
                    onViewResults = { viewModel.navigate(AppScreen.Results) },
                )

                AppScreen.Results -> ResultsScreen(
                    jobs = jobs,
                    onHome = {
                        viewModel.clearFiles()
                        viewModel.navigate(AppScreen.Home)
                    },
                    onHistory = { viewModel.navigate(AppScreen.History) },
                    onOpenOutput = { path ->
                        com.pvelo.shared.platform.openContainingFolder(path)
                    },
                )

                AppScreen.History -> HistoryScreen(
                    entries = filteredHistory,
                    filter = uiState.historyFilter,
                    canRerun = history.isNotEmpty(),
                    hasAnyHistory = history.isNotEmpty(),
                    onFilterSelected = viewModel::setHistoryFilter,
                    onRerunLast = viewModel::rerunLastJob,
                    onClear = viewModel::clearHistory,
                    onBack = { viewModel.navigate(AppScreen.Home) },
                )
            }

            val banner = when {
                uiState.isImporting -> "Importing files…"
                !uiState.statusMessage.isNullOrBlank() &&
                    uiState.screen != AppScreen.Progress -> uiState.statusMessage
                else -> null
            }
            if (banner != null) {
                Text(
                    text = banner,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}
