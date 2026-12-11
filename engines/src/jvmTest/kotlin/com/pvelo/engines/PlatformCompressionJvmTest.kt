package com.pvelo.engines

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

class PlatformCompressionJvmTest {
    @Test
    fun compressesJpegAndReportsSmallerOrEqualSize() {
        val dir = Files.createTempDirectory("pvelo-img-").toFile()
        val input = File(dir, "source.jpg")
        val buffered = BufferedImage(1600, 1200, BufferedImage.TYPE_INT_RGB)
        val g = buffered.createGraphics()
        g.color = Color(20, 120, 90)
        g.fillRect(0, 0, 1600, 1200)
        g.color = Color.WHITE
        repeat(40) { i ->
            g.drawString("Pvelo compression sample $i", 40, 40 + i * 28)
        }
        g.dispose()
        ImageIO.write(buffered, "jpg", input)

        val output = File(dir, "out.pvelo.jpg")
        val result = PlatformCompression.compressImage(
            inputPath = input.absolutePath,
            outputPath = output.absolutePath,
            params = CompressionPresetParams.mediumImage(),
        )
        assertTrue(result.isSuccess, result.exceptionOrNull()?.message)
        val compressed = result.getOrThrow()
        assertTrue(output.exists() && compressed > 0L)
        assertTrue(compressed <= input.length(), "expected $compressed <= ${input.length()}")
    }

    @Test
    fun compressesPdfWithEmbeddedImage() {
        val dir = Files.createTempDirectory("pvelo-pdf-").toFile()
        val input = File(dir, "source.pdf")
        createSamplePdf(input)
        val output = File(dir, "out.pvelo.pdf")
        val result = PlatformCompression.compressPdf(
            inputPath = input.absolutePath,
            outputPath = output.absolutePath,
            params = PdfCompressParams(imageQuality = 0.5f, maxImageDimension = 800, stripMetadata = true),
        )
        assertTrue(result.isSuccess, result.exceptionOrNull()?.message)
        assertTrue(output.exists() && result.getOrThrow() > 0L)
    }

    @Test
    fun compressesVideoWhenFfmpegAvailable() {
        val ffmpeg = System.getenv("PATH").orEmpty().split(java.io.File.pathSeparator)
            .any { java.io.File(it, "ffmpeg").canExecute() }
        if (!ffmpeg) return

        val dir = Files.createTempDirectory("pvelo-vid-").toFile()
        val input = File(dir, "clip.mp4")
        val encoder = when {
            ffmpegEncoderAvailable("libx264") -> "libx264"
            ffmpegEncoderAvailable("libopenh264") -> "libopenh264"
            else -> return
        }
        val code = ProcessBuilder(
            "ffmpeg", "-y",
            "-f", "lavfi", "-i", "color=c=blue:s=320x240:d=1",
            "-c:v", encoder, "-pix_fmt", "yuv420p",
            input.absolutePath,
        ).redirectErrorStream(true).start().waitFor()
        assertTrue(code == 0 && input.exists() && input.length() > 0L, "failed to create sample with $encoder")

        val output = File(dir, "out.pvelo.mp4")
        val result = PlatformCompression.compressVideo(
            inputPath = input.absolutePath,
            outputPath = output.absolutePath,
            params = VideoCompressParams(videoCrf = 36, audioBitrateKbps = 64, maxHeight = 240, preset = "ultrafast"),
        )
        assertTrue(result.isSuccess, result.exceptionOrNull()?.message)
        assertTrue(output.exists() && result.getOrThrow() > 0L)
    }

    @Test
    fun reportsAvailableBytesForTempDir() {
        val dir = Files.createTempDirectory("pvelo-space-").toFile()
        val available = PlatformCompression.availableBytes(dir.absolutePath)
        assertTrue(available != null && available > 0L, "expected positive free space")
        assertTrue(PlatformCompression.pathExists(dir.absolutePath))
    }

    @Test
    fun compressesZip() {
        val dir = Files.createTempDirectory("pvelo-zip-").toFile()
        val input = File(dir, "source.zip")
        ZipOutputStream(FileOutputStream(input)).use { zos ->
            zos.putNextEntry(ZipEntry("payload.txt"))
            zos.write("abcdefghijklmnopqrstuvwxyz\n".repeat(2000).toByteArray())
            zos.closeEntry()
        }
        val output = File(dir, "out.pvelo.zip")
        val result = PlatformCompression.compressToZip(
            inputPath = input.absolutePath,
            outputPath = output.absolutePath,
            entryName = "source.zip",
            params = ZipCompressParams(level = 9),
        )
        assertTrue(result.isSuccess, result.exceptionOrNull()?.message)
        assertTrue(output.exists() && result.getOrThrow() > 0L)
    }
}

private object CompressionPresetParams {
    fun mediumImage() = ImageCompressParams(quality = 55, maxDimension = 1280)
}

private fun ffmpegEncoderAvailable(name: String): Boolean {
    val listed = ProcessBuilder("ffmpeg", "-hide_banner", "-encoders")
        .redirectErrorStream(true)
        .start()
        .inputStream.bufferedReader().readText()
    return listed.contains(name)
}

private fun createSamplePdf(target: File) {
    org.apache.pdfbox.pdmodel.PDDocument().use { document ->
        val page = org.apache.pdfbox.pdmodel.PDPage()
        document.addPage(page)
        val image = BufferedImage(1200, 900, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        g.color = Color(30, 60, 90)
        g.fillRect(0, 0, 1200, 900)
        g.color = Color.WHITE
        repeat(30) { i -> g.drawString("PDF sample line $i", 40, 40 + i * 28) }
        g.dispose()
        val pdImage = org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory.createFromImage(document, image, 0.95f)
        org.apache.pdfbox.pdmodel.PDPageContentStream(document, page).use { content ->
            content.drawImage(pdImage, 50f, 150f, 500f, 375f)
        }
        document.save(target)
    }
}
