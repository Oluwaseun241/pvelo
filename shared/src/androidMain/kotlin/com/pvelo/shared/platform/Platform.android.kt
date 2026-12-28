package com.pvelo.shared.platform

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.pvelo.data.db.DriverFactory
import com.pvelo.engines.EnginesAndroid
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

actual class PlatformContext(val context: Context)

actual fun defaultOutputDirectory(platformContext: PlatformContext): String {
    val context = platformContext.context
    val dir = context.getExternalFilesDir("output")
        ?: context.filesDir.resolve("output")
    if (!dir.exists()) dir.mkdirs()
    return dir.absolutePath
}

actual fun createDriverFactory(platformContext: PlatformContext): DriverFactory {
    EnginesAndroid.init(platformContext.context)
    return DriverFactory(platformContext.context)
}

@Composable
actual fun rememberFilePickerLauncher(
    onFilesPicked: (List<PickedFile>) -> Unit,
    onBusyChanged: (Boolean) -> Unit,
): FilePickerLauncher {
    val context = LocalContext.current
    val latestCallback by rememberUpdatedState(onFilesPicked)
    val latestBusy by rememberUpdatedState(onBusyChanged)
    val scope = rememberCoroutineScope()

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents(),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            latestBusy(true)
            val picked = try {
                withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri -> uri.copyToCache(context) }
                }
            } finally {
                latestBusy(false)
            }
            if (picked.isNotEmpty()) latestCallback(picked)
        }
    }

    return remember(launcher) {
        object : FilePickerLauncher {
            override fun launch() {
                // MIME wildcard opens the system document picker reliably.
                launcher.launch("*/*")
            }
        }
    }
}

private fun Uri.copyToCache(context: Context): PickedFile? {
    val resolver = context.contentResolver
    val name = resolver.query(this, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && index >= 0) cursor.getString(index) else null
    } ?: lastPathSegment?.substringAfterLast('/') ?: "file"
    val mime = resolver.getType(this)
    val dir = File(context.cacheDir, "pvelo-imports").apply { mkdirs() }
    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val target = File(dir, "${System.currentTimeMillis()}_$safeName")
    return runCatching {
        resolver.openInputStream(this)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: return null
        PickedFile(
            displayName = name,
            path = target.absolutePath,
            sizeBytes = target.length(),
            mimeType = mime,
        )
    }.getOrNull()
}
