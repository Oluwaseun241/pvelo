package com.pvelo.shared.platform

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import com.pvelo.engines.EnginesAndroid
import java.io.File

actual fun openPath(path: String) {
    val context = EnginesAndroid.appContext ?: return
    val file = File(path)
    if (!file.exists()) return
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, context.contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}

actual fun openContainingFolder(path: String) {
    openPath(path)
}

@Composable
actual fun Modifier.pveloFileDrop(
    enabled: Boolean,
    onFilesDropped: (List<PickedFile>) -> Unit,
): Modifier = this
