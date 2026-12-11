package com.pvelo.shared.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import com.formdev.flatlaf.FlatLightLaf
import com.pvelo.data.db.DriverFactory
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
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

            override fun addDemoFiles() {
                latestCallback(createDesktopDemoFiles())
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

private fun createDesktopDemoFiles(): List<PickedFile> {
    val dir = File(System.getProperty("java.io.tmpdir"), "pvelo-demo").apply { mkdirs() }
    val image = File(dir, "vacation.jpg")
    if (!image.exists() || image.length() == 0L) {
        val buffered = BufferedImage(1200, 800, BufferedImage.TYPE_INT_RGB)
        val g = buffered.createGraphics()
        g.color = Color(12, 24, 38)
        g.fillRect(0, 0, 1200, 800)
        g.color = Color(43, 214, 123)
        g.font = g.font.deriveFont(48f)
        g.drawString("Pvelo demo", 80, 420)
        g.dispose()
        ImageIO.write(buffered, "jpg", image)
    }
    val pdf = File(dir, "report.pdf")
    if (!pdf.exists() || pdf.length() == 0L) {
        createDemoPdf(pdf, image)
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
    val video = File(dir, "clip.mp4")
    if (!video.exists() || video.length() == 0L) {
        createDemoVideo(video)
    }
    return buildList {
        add(PickedFile("vacation.jpg", image.absolutePath, image.length(), "image/jpeg"))
        add(PickedFile("report.pdf", pdf.absolutePath, pdf.length(), "application/pdf"))
        add(PickedFile("archive.zip", zip.absolutePath, zip.length(), "application/zip"))
        if (video.exists() && video.length() > 0L) {
            add(PickedFile("clip.mp4", video.absolutePath, video.length(), "video/mp4"))
        }
    }
}

private fun createDemoPdf(target: File, imageFile: File) {
    org.apache.pdfbox.pdmodel.PDDocument().use { document ->
        val page = org.apache.pdfbox.pdmodel.PDPage()
        document.addPage(page)
        val buffered = ImageIO.read(imageFile) ?: BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB)
        val pdImage = org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory.createFromImage(document, buffered, 0.92f)
        org.apache.pdfbox.pdmodel.PDPageContentStream(document, page).use { content ->
            content.drawImage(pdImage, 36f, 200f, 540f, 360f)
        }
        document.save(target)
    }
}

private fun createDemoVideo(target: File) {
    // Requires system ffmpeg; pick an encoder available on this distro.
    runCatching {
        val listed = ProcessBuilder("ffmpeg", "-hide_banner", "-encoders")
            .redirectErrorStream(true).start()
            .inputStream.bufferedReader().readText()
        val encoder = when {
            listed.contains("libx264") -> "libx264"
            listed.contains("libopenh264") -> "libopenh264"
            else -> return
        }
        ProcessBuilder(
            "ffmpeg",
            "-y",
            "-f", "lavfi",
            "-i", "color=c=0x0C1826:s=640x360:d=2",
            "-c:v", encoder,
            "-pix_fmt", "yuv420p",
            target.absolutePath,
        ).redirectErrorStream(true).start().waitFor()
    }
}
