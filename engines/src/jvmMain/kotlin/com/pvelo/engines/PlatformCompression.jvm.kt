package com.pvelo.engines

import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.VideoContainer
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.ImageWriter
import kotlin.math.max
import kotlin.math.roundToInt
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDDocumentInformation
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject

actual object PlatformCompression {
    actual fun ensureDirectory(path: String): Boolean =
        File(path).let { it.exists() || it.mkdirs() }

    actual fun currentTimeMillis(): Long = System.currentTimeMillis()

    actual fun fileSize(path: String): Long? {
        val file = File(path)
        return if (file.isFile) file.length() else null
    }

    actual fun availableBytes(path: String): Long? = runCatching {
        val target = File(path)
        val root = when {
            target.isDirectory -> target
            target.parentFile != null -> target.parentFile
            else -> File(".")
        }
        val usable = root.usableSpace
        if (usable > 0L) usable else null
    }.getOrNull()

    actual fun pathExists(path: String): Boolean = File(path).exists()

    actual fun createTempDirectory(prefix: String): String =
        Files.createTempDirectory(prefix).toAbsolutePath().toString()

    actual fun deleteRecursively(path: String) {
        File(path).deleteRecursively()
    }

    actual fun cancelActive(jobId: String) {
        ActiveProcessRegistry.cancel(jobId)
    }

    actual fun compressImage(
        inputPath: String,
        outputPath: String,
        params: ImageCompressParams,
    ): Result<Long> = runCatching {
        val input = File(inputPath)
        require(input.isFile) { "Image not found: $inputPath" }
        val decoded = decodeDesktopImage(input)
        val source = decoded.image
        File(outputPath).parentFile?.mkdirs()

        try {
            val format = resolveWritableFormat(params.outputFormat)
            val target = params.targetSizeBytes
            if (target == null || format == ImageOutputFormat.Png) {
                writeImage(source, outputPath, format, params.quality, params.maxDimension)
            } else {
                var quality = params.quality.coerceIn(20, 95)
                var bestSize = Long.MAX_VALUE
                while (quality >= 20) {
                    val size = writeImage(source, outputPath, format, quality, params.maxDimension)
                    bestSize = minOf(bestSize, size)
                    if (size <= target) break
                    quality -= 10
                }
                if (bestSize == Long.MAX_VALUE) error("Empty image output")
                File(outputPath).length()
            }.also { require(it > 0L) { "Empty image output" } }
        } finally {
            decoded.cleanup()
        }
    }

    actual fun compressToZip(
        inputPath: String,
        outputPath: String,
        entryName: String,
        params: ZipCompressParams,
    ): Result<Long> = runCatching {
        val input = File(inputPath)
        require(input.exists()) { "Input not found: $inputPath" }
        File(outputPath).parentFile?.mkdirs()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(File(outputPath)))).use { zos ->
            zos.setLevel(params.level.coerceIn(Deflater.NO_COMPRESSION, Deflater.BEST_COMPRESSION))
            if (input.isDirectory) {
                zipDirectory(input, input.name, zos)
            } else if (input.name.endsWith(".zip", ignoreCase = true)) {
                recompressZip(input, zos)
            } else {
                zos.putNextEntry(ZipEntry(entryName))
                BufferedInputStream(FileInputStream(input)).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        File(outputPath).length().also { require(it > 0L) { "Empty ZIP output" } }
    }

    actual fun compressPdf(
        inputPath: String,
        outputPath: String,
        params: PdfCompressParams,
    ): Result<Long> = runCatching {
        val input = File(inputPath)
        require(input.isFile) { "PDF not found: $inputPath" }
        File(outputPath).parentFile?.mkdirs()

        var quality = params.imageQuality
        var dimension = params.maxImageDimension
        var lastSize = Long.MAX_VALUE
        val target = params.targetSizeBytes

        repeat(if (target != null) 4 else 1) { attempt ->
            PDDocument.load(input).use { document ->
                val attemptParams = params.copy(
                    imageQuality = quality,
                    maxImageDimension = dimension,
                )
                for (page in document.pages) {
                    compressPageImages(document, page, attemptParams)
                }
                if (params.stripMetadata) {
                    document.documentInformation = PDDocumentInformation()
                    document.documentCatalog.metadata = null
                }
                document.save(File(outputPath))
            }
            lastSize = File(outputPath).length()
            if (target == null || lastSize <= target || attempt == 3) return@runCatching lastSize
            quality = (quality * 0.75f).coerceAtLeast(0.25f)
            dimension = dimension?.let { (it * 0.85).roundToInt().coerceAtLeast(640) } ?: 1280
        }
        lastSize.also { require(it > 0L) { "Empty PDF output" } }
    }

    actual fun compressVideo(
        inputPath: String,
        outputPath: String,
        params: VideoCompressParams,
        onProgress: ((Float) -> Unit)?,
    ): Result<Long> = runCatching {
        val input = File(inputPath)
        require(input.isFile) { "Video not found: $inputPath" }
        File(outputPath).parentFile?.mkdirs()
        val ffmpeg = DesktopTooling.resolveFfmpeg()
            ?: error(DesktopTooling.ffmpegMissingMessage())

        val durationSec = probeDurationSeconds(input)
        val encoder = detectVideoEncoder(ffmpeg, params.container)
        val attempts = buildVideoAttempts(params)
        var lastError: String? = null
        for ((index, attempt) in attempts.withIndex()) {
            val size = runFfmpeg(
                ffmpeg = ffmpeg,
                input = input,
                outputPath = outputPath,
                encoder = encoder,
                params = attempt,
                jobId = params.jobId,
                durationSec = durationSec,
                onProgress = onProgress,
            )
            if (size != null) {
                val target = params.targetSizeBytes
                if (target == null || size <= target || index == attempts.lastIndex) {
                    onProgress?.invoke(1f)
                    return@runCatching size
                }
            } else {
                lastError = "ffmpeg encode attempt failed"
            }
        }
        error(lastError ?: "Video compression failed")
    }

    actual fun compressOfficeDocument(
        inputPath: String,
        outputPath: String,
        params: OfficeCompressParams,
    ): Result<Long> = runCatching {
        val input = File(inputPath)
        require(input.isFile) { "Office document not found: $inputPath" }
        File(outputPath).parentFile?.mkdirs()

        var quality = params.imageQuality
        var maxDim = params.maxImageDimension
        var lastSize = Long.MAX_VALUE
        val target = params.targetSizeBytes
        repeat(if (target != null) 4 else 1) { attempt ->
            lastSize = rewriteOfficeZip(
                input = input,
                output = File(outputPath),
                imageQuality = quality,
                maxDimension = maxDim,
                zipLevel = params.zipLevel,
            )
            if (target == null || lastSize <= target || attempt == 3) return@runCatching lastSize
            quality = (quality - 15).coerceAtLeast(25)
            maxDim = maxDim?.let { (it * 0.85).roundToInt().coerceAtLeast(640) } ?: 1280
        }
        lastSize.also { require(it > 0L) { "Empty Office output" } }
    }

    actual fun mergeDocuments(
        inputPaths: List<String>,
        kinds: List<String>,
        outputPath: String,
    ): Result<Long> = runCatching {
        require(inputPaths.isNotEmpty()) { "Nothing to merge" }
        require(inputPaths.size == kinds.size) { "Merge paths/kinds mismatch" }
        File(outputPath).parentFile?.mkdirs()

        PDDocument().use { output ->
            inputPaths.zip(kinds).forEach { (path, kind) ->
                when (kind.lowercase()) {
                    "pdf" -> {
                        val file = File(path)
                        require(file.isFile) { "PDF not found: $path" }
                        PDDocument.load(file).use { source ->
                            for (page in source.pages) {
                                output.importPage(page)
                            }
                        }
                    }
                    "image" -> {
                        val file = File(path)
                        require(file.isFile) { "Image not found: $path" }
                        val buffered = ImageIO.read(file)
                            ?: error("Unsupported image for merge: $path")
                        val page = PDPage(
                            org.apache.pdfbox.pdmodel.common.PDRectangle(
                                buffered.width.toFloat().coerceAtLeast(1f),
                                buffered.height.toFloat().coerceAtLeast(1f),
                            ),
                        )
                        output.addPage(page)
                        val pdImage = JPEGFactory.createFromImage(output, buffered, 0.92f)
                        org.apache.pdfbox.pdmodel.PDPageContentStream(output, page).use { content ->
                            content.drawImage(
                                pdImage,
                                0f,
                                0f,
                                page.mediaBox.width,
                                page.mediaBox.height,
                            )
                        }
                    }
                    else -> error("Unsupported merge kind: $kind")
                }
            }
            require(output.numberOfPages > 0) { "Merged PDF has no pages" }
            output.save(File(outputPath))
        }
        File(outputPath).length().also { require(it > 0L) { "Empty merge output" } }
    }

    private fun buildVideoAttempts(params: VideoCompressParams): List<VideoCompressParams> {
        val target = params.targetSizeBytes ?: return listOf(params)
        // Progressively smaller bitrate/height toward the target.
        return listOf(
            params,
            params.copy(videoCrf = (params.videoCrf + 4).coerceAtMost(45), maxHeight = params.maxHeight ?: 720),
            params.copy(videoCrf = (params.videoCrf + 8).coerceAtMost(48), maxHeight = 480, audioBitrateKbps = 48),
            params.copy(videoCrf = 42, maxHeight = 360, audioBitrateKbps = 32),
        ).distinct()
    }

    private fun runFfmpeg(
        ffmpeg: String,
        input: File,
        outputPath: String,
        encoder: String,
        params: VideoCompressParams,
        jobId: String?,
        durationSec: Double?,
        onProgress: ((Float) -> Unit)?,
    ): Long? {
        val args = mutableListOf(
            ffmpeg,
            "-y",
            "-hide_banner",
            "-i", input.absolutePath,
            "-progress", "pipe:1",
            "-nostats",
        )
        args += videoEncoderArgs(encoder, params)
        params.maxHeight?.let { height ->
            args += listOf("-vf", "scale=-2:min(ih\\,$height)")
        }
        if (params.stripMetadata) {
            args += listOf("-map_metadata", "-1")
        }
        if (params.stripAudio) {
            args += listOf("-an")
        } else {
            when (params.container) {
                VideoContainer.Mp4 -> args += listOf(
                    "-c:a", "aac",
                    "-b:a", "${params.audioBitrateKbps}k",
                    "-movflags", "+faststart",
                )
                VideoContainer.Webm -> args += listOf(
                    "-c:a", "libopus",
                    "-b:a", "${params.audioBitrateKbps}k",
                )
            }
        }
        args += outputPath

        val process = ProcessBuilder(args).start()
        val handle = AutoCloseable { process.destroyForcibly() }
        if (jobId != null) ActiveProcessRegistry.register(jobId, handle)
        val errorBuffer = StringBuilder()
        val stderrDone = AtomicBoolean(false)
        val stderrThread = Thread {
            runCatching {
                process.errorStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        errorBuffer.appendLine(line)
                    }
                }
            }
            stderrDone.set(true)
        }.also { it.isDaemon = true; it.start() }

        return try {
            process.inputStream.bufferedReader().use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (jobId != null && Thread.interrupted()) {
                        process.destroyForcibly()
                        error("Cancelled by user")
                    }
                    parseFfmpegProgress(line, durationSec)?.let { fraction ->
                        onProgress?.invoke(fraction)
                    }
                }
            }
            val code = process.waitFor()
            stderrThread.join(2_000)
            if (code != 0) {
                null
            } else {
                File(outputPath).length().takeIf { it > 0L }
            }
        } finally {
            if (jobId != null) ActiveProcessRegistry.unregister(jobId)
            if (process.isAlive) process.destroyForcibly()
            if (!stderrDone.get()) stderrThread.interrupt()
        }
    }

    private fun parseFfmpegProgress(line: String, durationSec: Double?): Float? {
        val trimmed = line.trim()
        if (trimmed == "progress=end") return 1f
        if (!trimmed.startsWith("out_time_ms=")) return null
        val micros = trimmed.removePrefix("out_time_ms=").toLongOrNull() ?: return null
        if (durationSec == null || durationSec <= 0.0) {
            return (micros / 1_000_000.0 / 60.0).toFloat().coerceIn(0f, 0.95f)
        }
        val seconds = micros / 1_000_000.0
        return (seconds / durationSec).toFloat().coerceIn(0f, 0.99f)
    }

    private fun probeDurationSeconds(input: File): Double? {
        val ffprobe = DesktopTooling.resolveFfprobe()
        val ffmpeg = DesktopTooling.resolveFfmpeg()
        if (ffprobe == null && ffmpeg == null) return null
        val command = if (ffprobe != null) {
            listOf(
                ffprobe, "-v", "error",
                "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1",
                input.absolutePath,
            )
        } else {
            listOf(
                ffmpeg!!, "-i", input.absolutePath, "-f", "null", "-",
            )
        }
        val text = runCatching {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
                .inputStream.bufferedReader().readText()
        }.getOrDefault("")
        val direct = text.trim().lineSequence().mapNotNull { it.trim().toDoubleOrNull() }.firstOrNull()
        if (direct != null && direct > 0.0) return direct
        val match = Regex("""Duration:\s*(\d+):(\d+):(\d+(?:\.\d+)?)""").find(text) ?: return null
        val h = match.groupValues[1].toDouble()
        val m = match.groupValues[2].toDouble()
        val s = match.groupValues[3].toDouble()
        return h * 3600.0 + m * 60.0 + s
    }

    private fun detectVideoEncoder(ffmpeg: String, container: VideoContainer): String {
        val listed = runCatching {
            ProcessBuilder(ffmpeg, "-hide_banner", "-encoders")
                .redirectErrorStream(true)
                .start()
                .inputStream.bufferedReader().readText()
        }.getOrDefault("")
        return when (container) {
            VideoContainer.Webm -> when {
                listed.contains("libvpx-vp9") -> "libvpx-vp9"
                listed.contains("libvpx ") -> "libvpx"
                else -> error("WebM needs libvpx-vp9 (or libvpx). Install ffmpeg with VP9 support.")
            }
            VideoContainer.Mp4 -> when {
                listed.contains("libx264") -> "libx264"
                listed.contains("libopenh264") -> "libopenh264"
                listed.contains("libvpx-vp9") -> "libvpx-vp9"
                listed.contains(" mpeg4 ") || listed.contains("V.S..D mpeg4") -> "mpeg4"
                else -> error("No supported video encoder found (need libx264, libopenh264, or libvpx-vp9)")
            }
        }
    }

    private fun videoEncoderArgs(encoder: String, params: VideoCompressParams): List<String> {
        return when (encoder) {
            "libx264" -> listOf(
                "-c:v", "libx264",
                "-preset", params.preset,
                "-crf", params.videoCrf.toString(),
                "-pix_fmt", "yuv420p",
            )
            "libopenh264" -> {
                val bitrate = when {
                    params.videoCrf <= 28 -> "2500k"
                    params.videoCrf <= 32 -> "1500k"
                    params.videoCrf <= 36 -> "900k"
                    params.videoCrf <= 40 -> "500k"
                    else -> "300k"
                }
                listOf(
                    "-c:v", "libopenh264",
                    "-b:v", bitrate,
                    "-pix_fmt", "yuv420p",
                )
            }
            "libvpx-vp9" -> listOf(
                "-c:v", "libvpx-vp9",
                "-b:v", "0",
                "-crf", params.videoCrf.coerceIn(20, 45).toString(),
                "-pix_fmt", "yuv420p",
            )
            "libvpx" -> listOf(
                "-c:v", "libvpx",
                "-b:v", "1M",
                "-crf", params.videoCrf.coerceIn(20, 45).toString(),
                "-pix_fmt", "yuv420p",
            )
            else -> listOf("-c:v", "mpeg4", "-q:v", "8")
        }
    }

    private fun resolveWritableFormat(requested: ImageOutputFormat): ImageOutputFormat {
        return when (requested) {
            ImageOutputFormat.Jpeg -> ImageOutputFormat.Jpeg
            ImageOutputFormat.Png -> ImageOutputFormat.Png
            ImageOutputFormat.Webp -> {
                if (ImageIO.getImageWritersByFormatName("webp").hasNext()) {
                    ImageOutputFormat.Webp
                } else {
                    error("WebP writer not available on this Desktop JDK. Choose JPEG or PNG.")
                }
            }
        }
    }

    private data class DecodedImage(
        val image: BufferedImage,
        val cleanup: () -> Unit = {},
    )

    private fun decodeDesktopImage(input: File): DecodedImage {
        ImageIO.read(input)?.let { return DecodedImage(it) }
        val converted = convertWithNativeHelper(input)
            ?: error(desktopImageDecodeError(input.name))
        val image = ImageIO.read(converted)
            ?: run {
                converted.delete()
                error(desktopImageDecodeError(input.name))
            }
        return DecodedImage(image) { converted.delete() }
    }

    /**
     * Optional helpers: heif-convert, ImageMagick, or ffmpeg → temporary JPEG.
     */
    private fun convertWithNativeHelper(input: File): File? {
        val lower = input.name.lowercase()
        val needsHelper = lower.endsWith(".heic") || lower.endsWith(".heif") ||
            lower.endsWith(".avif") || lower.endsWith(".tif") || lower.endsWith(".tiff")
        if (!needsHelper) return null

        val temp = Files.createTempFile("pvelo-decode-", ".jpg").toFile()
        val attempts = buildList {
            DesktopTooling.resolveHeifConvert()?.let { tool ->
                if (lower.endsWith(".heic") || lower.endsWith(".heif")) {
                    add(listOf(tool, input.absolutePath, temp.absolutePath))
                }
            }
            DesktopTooling.resolveMagick()?.let { tool ->
                add(listOf(tool, input.absolutePath, temp.absolutePath))
            }
            DesktopTooling.resolveFfmpeg()?.let { tool ->
                add(
                    listOf(
                        tool, "-y", "-hide_banner", "-loglevel", "error",
                        "-i", input.absolutePath,
                        "-frames:v", "1",
                        temp.absolutePath,
                    ),
                )
            }
        }
        for (command in attempts) {
            val ok = runCatching {
                val code = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start()
                    .waitFor()
                code == 0 && temp.isFile && temp.length() > 0L
            }.getOrDefault(false)
            if (ok) return temp
        }
        temp.delete()
        return null
    }

    private fun desktopImageDecodeError(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".heic") || lower.endsWith(".heif") ->
                "HEIC/HEIF needs a helper on Desktop (heif-convert, ImageMagick, or ffmpeg). " +
                    "Install one of those, or convert to JPEG/PNG first."
            lower.endsWith(".avif") ->
                "AVIF needs ffmpeg or ImageMagick on Desktop. Install one, or convert to JPEG/PNG first."
            lower.endsWith(".tif") || lower.endsWith(".tiff") ->
                "TIFF could not be decoded. Install ImageMagick/ffmpeg, or convert to JPEG/PNG first."
            else -> "Unsupported or corrupt image: $fileName"
        }
    }

    private fun writeImage(
        source: BufferedImage,
        outputPath: String,
        format: ImageOutputFormat,
        quality: Int,
        maxDimension: Int?,
    ): Long {
        val scaled = scaleIfNeeded(source, maxDimension)
        val rgb = toRgb(scaled)
        when (format) {
            ImageOutputFormat.Jpeg, ImageOutputFormat.Webp -> {
                val formatName = if (format == ImageOutputFormat.Jpeg) "jpg" else "webp"
                FileOutputStream(File(outputPath)).use { stream ->
                    val writers = ImageIO.getImageWritersByFormatName(formatName)
                    require(writers.hasNext()) { "No $formatName writer available" }
                    val writer: ImageWriter = writers.next()
                    val param = writer.defaultWriteParam
                    if (param.canWriteCompressed()) {
                        param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                        param.compressionQuality = (quality.coerceIn(1, 100) / 100f)
                    }
                    val ios = ImageIO.createImageOutputStream(stream)
                    writer.output = ios
                    writer.write(null, IIOImage(rgb, null, null), param)
                    writer.dispose()
                    ios.close()
                }
            }
            ImageOutputFormat.Png -> {
                ImageIO.write(rgb, "png", File(outputPath))
            }
        }
        if (scaled !== source) scaled.flush()
        if (rgb !== scaled) rgb.flush()
        return File(outputPath).length()
    }

    private fun rewriteOfficeZip(
        input: File,
        output: File,
        imageQuality: Int,
        maxDimension: Int?,
        zipLevel: Int,
    ): Long {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(output))).use { zos ->
            zos.setLevel(zipLevel.coerceIn(Deflater.NO_COMPRESSION, Deflater.BEST_COMPRESSION))
            ZipInputStream(BufferedInputStream(FileInputStream(input))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    zos.putNextEntry(ZipEntry(name))
                    if (!entry.isDirectory) {
                        val bytes = zis.readBytes()
                        if (isOfficeMediaImage(name)) {
                            val compressed = recompressImageBytes(bytes, imageQuality, maxDimension)
                            zos.write(compressed)
                        } else {
                            zos.write(bytes)
                        }
                    }
                    zos.closeEntry()
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return output.length().also { require(it > 0L) { "Empty Office output" } }
    }

    private fun isOfficeMediaImage(entryName: String): Boolean {
        val lower = entryName.lowercase()
        if (!lower.contains("/media/")) return false
        return lower.endsWith(".png") ||
            lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".bmp") ||
            lower.endsWith(".gif") ||
            lower.endsWith(".tif") ||
            lower.endsWith(".tiff")
    }

    private fun recompressImageBytes(
        bytes: ByteArray,
        quality: Int,
        maxDimension: Int?,
    ): ByteArray {
        val image = runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()
            ?: return bytes
        val scaled = scaleIfNeeded(image, maxDimension)
        val rgb = toRgb(scaled)
        val out = ByteArrayOutputStream()
        val writers = ImageIO.getImageWritersByFormatName("jpg")
        if (!writers.hasNext()) return bytes
        val writer = writers.next()
        val param = writer.defaultWriteParam
        if (param.canWriteCompressed()) {
            param.compressionMode = ImageWriteParam.MODE_EXPLICIT
            param.compressionQuality = quality.coerceIn(1, 100) / 100f
        }
        val ios = ImageIO.createImageOutputStream(out)
        writer.output = ios
        writer.write(null, IIOImage(rgb, null, null), param)
        writer.dispose()
        ios.close()
        if (scaled !== image) scaled.flush()
        if (rgb !== scaled) rgb.flush()
        image.flush()
        return out.toByteArray()
    }

    private fun compressPageImages(
        document: PDDocument,
        page: PDPage,
        params: PdfCompressParams,
    ) {
        val resources = page.resources ?: return
        val names = resources.xObjectNames?.toList().orEmpty()
        for (name in names) {
            val xObject = resources.getXObject(name) ?: continue
            if (xObject !is PDImageXObject) continue
            val source = runCatching { xObject.image }.getOrNull() ?: continue
            val scaled = scaleIfNeeded(source, params.maxImageDimension)
            val rgb = toRgb(scaled)
            val replacement = JPEGFactory.createFromImage(
                document,
                rgb,
                params.imageQuality.coerceIn(0.1f, 1f),
            )
            resources.put(name, replacement)
            if (scaled !== source) scaled.flush()
            source.flush()
            if (rgb !== scaled) rgb.flush()
        }
    }

    private fun scaleIfNeeded(source: BufferedImage, maxDimension: Int?): BufferedImage {
        if (maxDimension == null) return source
        val largest = max(source.width, source.height)
        if (largest <= maxDimension) return source
        val scale = maxDimension.toDouble() / largest.toDouble()
        val w = max(1, (source.width * scale).roundToInt())
        val h = max(1, (source.height * scale).roundToInt())
        val scaled = source.getScaledInstance(w, h, Image.SCALE_SMOOTH)
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.drawImage(scaled, 0, 0, null)
        g.dispose()
        return out
    }

    private fun toRgb(source: BufferedImage): BufferedImage {
        if (source.type == BufferedImage.TYPE_INT_RGB) return source
        val rgb = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        val g = rgb.createGraphics()
        g.drawImage(source, 0, 0, java.awt.Color.WHITE, null)
        g.dispose()
        return rgb
    }

    private fun zipDirectory(dir: File, basePath: String, zos: ZipOutputStream) {
        val children = dir.listFiles().orEmpty()
        if (children.isEmpty()) {
            zos.putNextEntry(ZipEntry("$basePath/"))
            zos.closeEntry()
            return
        }
        for (child in children) {
            val name = "$basePath/${child.name}"
            if (child.isDirectory) {
                zipDirectory(child, name, zos)
            } else {
                zos.putNextEntry(ZipEntry(name))
                BufferedInputStream(FileInputStream(child)).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    private fun recompressZip(input: File, zos: ZipOutputStream) {
        ZipInputStream(BufferedInputStream(FileInputStream(input))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val copy = ZipEntry(entry.name)
                zos.putNextEntry(copy)
                if (!entry.isDirectory) {
                    zis.copyTo(zos)
                }
                zos.closeEntry()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
