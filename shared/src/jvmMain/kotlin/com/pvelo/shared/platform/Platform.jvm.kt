package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.formdev.flatlaf.FlatLightLaf
import com.pvelo.data.db.DriverFactory
import java.io.File
import javax.swing.JFileChooser
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

actual class PlatformContext

actual fun defaultOutputDirectory(platformContext: PlatformContext): String =
    File(System.getProperty("user.home"), "Pvelo/output").apply { mkdirs() }.absolutePath

actual fun createDriverFactory(platformContext: PlatformContext): DriverFactory = DriverFactory()

@Composable
actual fun rememberFilePickerLauncher(
    onFilesPicked: (List<PickedFile>) -> Unit,
    onBusyChanged: (Boolean) -> Unit,
): FilePickerLauncher {
    val latestCallback by rememberUpdatedState(onFilesPicked)
    val latestBusy by rememberUpdatedState(onBusyChanged)
    val scope = rememberCoroutineScope()

    return remember {
        object : FilePickerLauncher {
            override fun launch() {
                scope.launch {
                    latestBusy(true)
                    val picked = try {
                        withContext(Dispatchers.IO) {
                            openDesktopFileChooser()
                        }
                    } finally {
                        latestBusy(false)
                    }
                    if (picked.isNotEmpty()) {
                        latestCallback(picked)
                    }
                }
            }
        }
    }
}

private fun openDesktopFileChooser(): List<PickedFile> {
    val files = when (val outcome = NativeFileDialogs.openMultiFilePicker()) {
        is NativeFileDialogs.Outcome.Selected -> outcome.files
        is NativeFileDialogs.Outcome.Cancelled -> emptyList()
        is NativeFileDialogs.Outcome.Unavailable -> {
            // Only fall back to Swing when no native dialog tool exists.
            withContextBlockingSwing { openSwingFileChooser() }
        }
    }
    return files.map { file ->
        PickedFile(
            displayName = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
        )
    }
}

private fun <T> withContextBlockingSwing(block: () -> T): T {
    // Keep Swing on EDT when we must fall back.
    if (javax.swing.SwingUtilities.isEventDispatchThread()) return block()
    var result: T? = null
    var error: Throwable? = null
    javax.swing.SwingUtilities.invokeAndWait {
        try {
            result = block()
        } catch (t: Throwable) {
            error = t
        }
    }
    error?.let { throw it }
    @Suppress("UNCHECKED_CAST")
    return result as T
}

private fun openSwingFileChooser(): List<File> {
    runCatching { FlatLightLaf.setup() }
        .recoverCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }

    val compressible = FileNameExtensionFilter(
        "Compressible files",
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "tif", "tiff", "avif",
        "pdf",
        "zip", "tar", "gz", "tgz", "7z",
        "mp4", "mov", "mkv", "webm", "m4v", "avi",
        "docx", "pptx", "xlsx",
    )
    val chooser = JFileChooser(File(System.getProperty("user.home"))).apply {
        dialogTitle = "Select files to compress"
        isMultiSelectionEnabled = true
        fileSelectionMode = JFileChooser.FILES_ONLY
        isAcceptAllFileFilterUsed = true
        addChoosableFileFilter(compressible)
        fileFilter = compressible
    }

    val result = chooser.showOpenDialog(null)
    if (result != JFileChooser.APPROVE_OPTION) return emptyList()
    return chooser.selectedFiles.filter { it.isFile }.toList()
}
