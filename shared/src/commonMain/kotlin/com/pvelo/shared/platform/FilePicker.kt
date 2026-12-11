package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import com.pvelo.domain.model.CompressibleFile

data class PickedFile(
    val displayName: String,
    val path: String,
    val sizeBytes: Long,
    val mimeType: String? = null,
)

/**
 * Platform file picker. Invoking [launch] opens the native picker when available.
 * On platforms without a picker hook, use [addDemoFiles] for shell testing.
 */
@Composable
expect fun rememberFilePickerLauncher(
    onFilesPicked: (List<PickedFile>) -> Unit,
    onBusyChanged: (Boolean) -> Unit = {},
): FilePickerLauncher

interface FilePickerLauncher {
    fun launch()
    fun addDemoFiles()
}

fun PickedFile.toCompressibleHint(): Pair<String, String?> = displayName to mimeType
