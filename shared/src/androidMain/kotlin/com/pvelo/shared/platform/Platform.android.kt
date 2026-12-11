package com.pvelo.shared.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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

            override fun addDemoFiles() {
                scope.launch {
                    latestBusy(true)
                    val demos = try {
                        withContext(Dispatchers.IO) { createAndroidDemoFiles(context) }
                    } finally {
                        latestBusy(false)
                    }
                    if (demos.isNotEmpty()) latestCallback(demos)
                }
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

private fun createAndroidDemoFiles(context: Context): List<PickedFile> {
    val dir = File(context.cacheDir, "pvelo-demo").apply { mkdirs() }
    val image = File(dir, "vacation.jpg")
    if (!image.exists() || image.length() == 0L) {
        val bitmap = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(16, 20, 26))
        val paint = Paint().apply {
            color = Color.rgb(31, 169, 113)
            textSize = 64f
            isAntiAlias = true
        }
        canvas.drawText("Pvelo demo", 80f, 400f, paint)
        FileOutputStream(image).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
    }
    val zip = File(dir, "archive.zip")
    if (!zip.exists() || zip.length() == 0L) {
        ZipOutputStream(FileOutputStream(zip)).use { zos ->
            repeat(3) { index ->
                zos.putNextEntry(ZipEntry("note-$index.txt"))
                zos.write("Pvelo demo payload $index\n".repeat(200).toByteArray())
                zos.closeEntry()
            }
        }
    }
    val pdf = File(dir, "report.pdf")
    if (!pdf.exists() || pdf.length() == 0L) {
        runCatching {
            com.tom_roush.pdfbox.pdmodel.PDDocument().use { document ->
                val page = com.tom_roush.pdfbox.pdmodel.PDPage()
                document.addPage(page)
                val bitmap = BitmapFactory.decodeFile(image.absolutePath)
                    ?: Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).also { blank ->
                        Canvas(blank).drawColor(Color.rgb(16, 20, 26))
                    }
                val pdImage = com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
                    .createFromImage(document, bitmap, 0.92f)
                com.tom_roush.pdfbox.pdmodel.PDPageContentStream(document, page).use { content ->
                    content.drawImage(pdImage, 36f, 200f, 540f, 360f)
                }
                document.save(pdf)
                bitmap.recycle()
            }
        }
    }
    return buildList {
        add(PickedFile("vacation.jpg", image.absolutePath, image.length(), "image/jpeg"))
        if (pdf.exists() && pdf.length() > 0L) {
            add(PickedFile("report.pdf", pdf.absolutePath, pdf.length(), "application/pdf"))
        }
        add(PickedFile("archive.zip", zip.absolutePath, zip.length(), "application/zip"))
    }
}
