package com.pvelo.engines

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.VideoContainer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object EnginesAndroid {
    @Volatile
    var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        PDFBoxResourceLoader.init(context.applicationContext)
    }
}

@OptIn(UnstableApi::class)
actual object PlatformCompression {
    actual fun ensureDirectory(path: String): Boolean =
        File(path).let { it.exists() || it.mkdirs() }

    actual fun currentTimeMillis(): Long = System.currentTimeMillis()

    actual fun fileSize(path: String): Long? {
        resolveFile(path)?.let { file ->
            return if (file.isFile) file.length() else null
        }
        return probeContentLength(path)
    }

    actual fun availableBytes(path: String): Long? = runCatching {
        val target = resolveFile(path) ?: File(path)
        val root = when {
            target.isDirectory -> target
            target.parentFile != null -> target.parentFile
            else -> EnginesAndroid.appContext?.filesDir ?: File(".")
        }
        val usable = root.usableSpace
        if (usable > 0L) usable else null
    }.getOrNull()

    actual fun pathExists(path: String): Boolean =
        resolveFile(path)?.exists() == true || File(path).exists()

    actual fun createTempDirectory(prefix: String): String {
        val base = EnginesAndroid.appContext?.cacheDir ?: File(System.getProperty("java.io.tmpdir"))
        val dir = File(base, "$prefix-${System.nanoTime()}")
        dir.mkdirs()
        return dir.absolutePath
    }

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
        File(outputPath).parentFile?.mkdirs()
        val target = params.targetSizeBytes
        if (target == null || params.outputFormat == ImageOutputFormat.Png) {
            encodeImageOnce(inputPath, outputPath, params.outputFormat, params.quality, params.maxDimension)
        } else {
            var quality = params.quality.coerceIn(20, 95)
            var best = 0L
            while (quality >= 20) {
                best = encodeImageOnce(inputPath, outputPath, params.outputFormat, quality, params.maxDimension)
                if (best <= target) break
                quality -= 10
            }
            best
        }.also { require(it > 0L) { "Empty image output" } }
    }

    actual fun compressToZip(
        inputPath: String,
        outputPath: String,
        entryName: String,
        params: ZipCompressParams,
    ): Result<Long> = runCatching {
        File(outputPath).parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(File(outputPath)))).use { zos ->
            zos.setLevel(params.level.coerceIn(Deflater.NO_COMPRESSION, Deflater.BEST_COMPRESSION))
            val file = resolveFile(inputPath)
            val isZip = inputPath.substringAfterLast('/').endsWith(".zip", ignoreCase = true) ||
                entryName.endsWith(".zip", ignoreCase = true)
            when {
                file != null && file.isDirectory -> zipDirectory(file, file.name, zos)
                isZip -> {
                    openInput(inputPath).use { stream ->
                        requireNotNull(stream) { "Cannot open zip: $inputPath" }
                        recompressZip(stream, zos)
                    }
                }
                else -> {
                    zos.putNextEntry(ZipEntry(entryName))
                    openInput(inputPath).use { stream ->
                        requireNotNull(stream) { "Cannot open file: $inputPath" }
                        BufferedInputStream(stream).copyTo(zos)
                    }
                    zos.closeEntry()
                }
            }
        }
        File(outputPath).length().also { require(it > 0L) { "Empty ZIP output" } }
    }

    actual fun compressPdf(
        inputPath: String,
        outputPath: String,
        params: PdfCompressParams,
    ): Result<Long> = runCatching {
        File(outputPath).parentFile?.mkdirs()
        var quality = params.imageQuality
        var dimension = params.maxImageDimension
        var lastSize = 0L
        val target = params.targetSizeBytes
        repeat(if (target != null) 4 else 1) { attempt ->
            openInput(inputPath).use { stream ->
                requireNotNull(stream) { "Cannot open PDF: $inputPath" }
                PDDocument.load(stream).use { document ->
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
        val context = EnginesAndroid.appContext
            ?: error("Android engines not initialized")
        require(params.container == VideoContainer.Mp4) {
            "Android video currently exports MP4 only. Choose MP4 container."
        }
        File(outputPath).parentFile?.mkdirs()
        File(outputPath).delete()

        val attempts = buildVideoAttempts(params)
        var lastSize = 0L
        for ((index, attempt) in attempts.withIndex()) {
            lastSize = transformVideo(context, inputPath, outputPath, attempt, onProgress)
            val target = params.targetSizeBytes
            if (target == null || lastSize <= target || index == attempts.lastIndex) {
                onProgress?.invoke(1f)
                return@runCatching lastSize
            }
        }
        lastSize.also { require(it > 0L) { "Empty video output" } }
    }

    actual fun compressOfficeDocument(
        inputPath: String,
        outputPath: String,
        params: OfficeCompressParams,
    ): Result<Long> = runCatching {
        File(outputPath).parentFile?.mkdirs()
        openInput(inputPath).use { stream ->
            requireNotNull(stream) { "Cannot open Office document: $inputPath" }
            var quality = params.imageQuality
            var maxDim = params.maxImageDimension
            var lastSize = 0L
            val target = params.targetSizeBytes
            val sourceBytes = stream.readBytes()
            repeat(if (target != null) 4 else 1) { attempt ->
                lastSize = rewriteOfficeZip(
                    input = ByteArrayInputStream(sourceBytes),
                    output = File(outputPath),
                    imageQuality = quality,
                    maxDimension = maxDim,
                    zipLevel = params.zipLevel,
                )
                if (target == null || lastSize <= target || attempt == 3) return@runCatching lastSize
                quality = (quality - 15).coerceAtLeast(25)
                maxDim = maxDim?.let { (it * 0.85).roundToInt().coerceAtLeast(640) } ?: 1280
            }
            lastSize
        }.also { require(it > 0L) { "Empty Office output" } }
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
                        openInput(path).use { stream ->
                            requireNotNull(stream) { "PDF not found: $path" }
                            PDDocument.load(stream).use { source ->
                                for (page in source.pages) {
                                    output.importPage(page)
                                }
                            }
                        }
                    }
                    "image" -> {
                        val bitmap = decodeBitmap(path, maxDimension = null)
                            ?: error("Unsupported image for merge: $path")
                        try {
                            val page = PDPage(
                                com.tom_roush.pdfbox.pdmodel.common.PDRectangle(
                                    bitmap.width.toFloat().coerceAtLeast(1f),
                                    bitmap.height.toFloat().coerceAtLeast(1f),
                                ),
                            )
                            output.addPage(page)
                            val pdImage = JPEGFactory.createFromImage(output, bitmap, 0.92f)
                            com.tom_roush.pdfbox.pdmodel.PDPageContentStream(output, page).use { content ->
                                content.drawImage(
                                    pdImage,
                                    0f,
                                    0f,
                                    page.mediaBox.width,
                                    page.mediaBox.height,
                                )
                            }
                        } finally {
                            if (!bitmap.isRecycled) bitmap.recycle()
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
        params.targetSizeBytes ?: return listOf(params)
        return listOf(
            params,
            params.copy(videoCrf = (params.videoCrf + 4).coerceAtMost(45), maxHeight = params.maxHeight ?: 720),
            params.copy(videoCrf = (params.videoCrf + 8).coerceAtMost(48), maxHeight = 480, audioBitrateKbps = 48),
            params.copy(videoCrf = 42, maxHeight = 360, audioBitrateKbps = 32),
        )
    }

    private fun transformVideo(
        context: Context,
        inputPath: String,
        outputPath: String,
        params: VideoCompressParams,
        onProgress: ((Float) -> Unit)?,
    ): Long {
        val uri = when {
            inputPath.startsWith("content://") || inputPath.startsWith("file://") -> Uri.parse(inputPath)
            else -> Uri.fromFile(File(inputPath))
        }
        val height = params.maxHeight ?: 1080
        val bitrate = when {
            params.videoCrf <= 28 -> 2_500_000
            params.videoCrf <= 32 -> 1_500_000
            params.videoCrf <= 36 -> 900_000
            params.videoCrf <= 40 -> 500_000
            else -> 300_000
        }

        val latch = CountDownLatch(1)
        val errorRef = AtomicReference<Throwable?>()
        val transformerRef = AtomicReference<Transformer?>()
        val finishedFlag = AtomicBoolean(false)

        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder().setBitrate(bitrate).build(),
                )
                .build()
            val builder = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setEncoderFactory(encoderFactory)
                .addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            finishedFlag.set(true)
                            latch.countDown()
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            errorRef.set(exportException)
                            finishedFlag.set(true)
                            latch.countDown()
                        }
                    },
                )
            if (!params.stripAudio) {
                builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            }
            val transformer = builder.build()
            transformerRef.set(transformer)

            val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                .setRemoveAudio(params.stripAudio)
                .setEffects(
                    Effects(
                        /* audioProcessors = */ emptyList(),
                        /* videoEffects = */ listOf(Presentation.createForHeight(height)),
                    ),
                )
                .build()

            val cancelHandle = AutoCloseable {
                runCatching { transformer.cancel() }
            }
            params.jobId?.let { ActiveProcessRegistry.register(it, cancelHandle) }
            transformer.start(edited, outputPath)

            if (onProgress != null) {
                val holder = ProgressHolder()
                val poll = object : Runnable {
                    override fun run() {
                        if (finishedFlag.get()) return
                        val state = transformer.getProgress(holder)
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        mainHandler.postDelayed(this, 400)
                    }
                }
                mainHandler.post(poll)
            }
        }

        val finished = latch.await(30, TimeUnit.MINUTES)
        params.jobId?.let { ActiveProcessRegistry.unregister(it) }
        if (!finished) {
            transformerRef.get()?.cancel()
            error("Video compression timed out")
        }
        errorRef.get()?.let { throw it }
        return File(outputPath).length().also { require(it > 0L) { "Empty video output" } }
    }

    private fun encodeImageOnce(
        inputPath: String,
        outputPath: String,
        format: ImageOutputFormat,
        quality: Int,
        maxDimension: Int?,
    ): Long {
        val bitmap = decodeBitmap(inputPath, maxDimension)
            ?: error(heicAwareError(inputPath))

        val scaled = scaleIfNeeded(bitmap, maxDimension)
        if (scaled !== bitmap) bitmap.recycle()

        val compressFormat = when (format) {
            ImageOutputFormat.Jpeg -> Bitmap.CompressFormat.JPEG
            ImageOutputFormat.Png -> Bitmap.CompressFormat.PNG
            ImageOutputFormat.Webp -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
        }

        FileOutputStream(File(outputPath)).use { out ->
            val ok = scaled.compress(
                compressFormat,
                if (format == ImageOutputFormat.Png) 100 else quality.coerceIn(1, 100),
                out,
            )
            require(ok) { "${format.name} compress failed" }
        }
        scaled.recycle()
        return File(outputPath).length()
    }

    private fun decodeBitmap(inputPath: String, maxDimension: Int?): Bitmap? {
        // ImageDecoder handles HEIC/HEIF (and AVIF on newer APIs) more reliably than BitmapFactory.
        if (Build.VERSION.SDK_INT >= 28) {
            val decoded = runCatching {
                val source = when {
                    inputPath.startsWith("content://") || inputPath.startsWith("file://") -> {
                        val context = EnginesAndroid.appContext ?: return@runCatching null
                        ImageDecoder.createSource(context.contentResolver, Uri.parse(inputPath))
                    }
                    else -> ImageDecoder.createSource(File(inputPath))
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.isMutableRequired = false
                    if (maxDimension != null) {
                        val largest = max(info.size.width, info.size.height)
                        if (largest > maxDimension) {
                            val scale = maxDimension.toFloat() / largest.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * scale).toInt().coerceAtLeast(1),
                                (info.size.height * scale).toInt().coerceAtLeast(1),
                            )
                        }
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openInput(inputPath).use { stream ->
            if (stream == null) return null
            BitmapFactory.decodeStream(stream, null, options)
        }
        val sample = calculateInSampleSize(options.outWidth, options.outHeight, maxDimension)
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sample }
        return openInput(inputPath).use { stream ->
            if (stream == null) null
            else BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    }

    private fun heicAwareError(inputPath: String): String {
        val lower = inputPath.lowercase()
        return when {
            lower.endsWith(".heic") || lower.endsWith(".heif") ->
                "Could not decode HEIC/HEIF on this device. Try converting to JPEG first."
            lower.endsWith(".avif") ->
                "Could not decode AVIF on this device (needs a newer Android image decoder)."
            else -> "Unsupported or corrupt image: $inputPath"
        }
    }

    private fun rewriteOfficeZip(
        input: InputStream,
        output: File,
        imageQuality: Int,
        maxDimension: Int?,
        zipLevel: Int,
    ): Long {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(output))).use { zos ->
            zos.setLevel(zipLevel.coerceIn(Deflater.NO_COMPRESSION, Deflater.BEST_COMPRESSION))
            ZipInputStream(BufferedInputStream(input)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    zos.putNextEntry(ZipEntry(name))
                    if (!entry.isDirectory) {
                        val bytes = zis.readBytes()
                        if (isOfficeMediaImage(name)) {
                            zos.write(recompressImageBytes(bytes, imageQuality, maxDimension))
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
        return output.length()
    }

    private fun isOfficeMediaImage(entryName: String): Boolean {
        val lower = entryName.lowercase()
        if (!lower.contains("/media/")) return false
        return lower.endsWith(".png") ||
            lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".bmp") ||
            lower.endsWith(".gif")
    }

    private fun recompressImageBytes(
        bytes: ByteArray,
        quality: Int,
        maxDimension: Int?,
    ): ByteArray {
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        val scaled = scaleIfNeeded(bitmap, maxDimension)
        if (scaled !== bitmap) bitmap.recycle()
        val out = ByteArrayOutputStream()
        val ok = scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)
        scaled.recycle()
        return if (ok) out.toByteArray() else bytes
    }

    private fun compressPageImages(
        document: PDDocument,
        page: PDPage,
        params: PdfCompressParams,
    ) {
        val resources = page.resources ?: return
        val names = resources.xObjectNames?.toList().orEmpty()
        for (name: COSName in names) {
            val xObject = resources.getXObject(name) ?: continue
            if (xObject !is PDImageXObject) continue
            val source = runCatching { xObject.image }.getOrNull() ?: continue
            val scaled = scaleIfNeeded(source, params.maxImageDimension)
            val replacement = JPEGFactory.createFromImage(
                document,
                scaled,
                params.imageQuality.coerceIn(0.1f, 1f),
            )
            resources.put(name, replacement)
            if (scaled !== source) scaled.recycle()
            source.recycle()
        }
    }

    private fun openInput(path: String): InputStream? {
        if (path.startsWith("content://") || path.startsWith("file://")) {
            val context = EnginesAndroid.appContext ?: return null
            return context.contentResolver.openInputStream(Uri.parse(path))
        }
        val file = File(path)
        return if (file.isFile) FileInputStream(file) else null
    }

    private fun resolveFile(path: String): File? {
        if (path.startsWith("content://") || path.startsWith("file://")) return null
        val file = File(path)
        return if (file.exists()) file else null
    }

    private fun probeContentLength(path: String): Long? {
        if (!path.startsWith("content://")) return null
        val context = EnginesAndroid.appContext ?: return null
        return context.contentResolver.query(Uri.parse(path), null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
            if (cursor.moveToFirst() && index >= 0) cursor.getLong(index) else null
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int?): Int {
        if (maxDimension == null || width <= 0 || height <= 0) return 1
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun scaleIfNeeded(source: Bitmap, maxDimension: Int?): Bitmap {
        if (maxDimension == null) return source
        val largest = max(source.width, source.height)
        if (largest <= maxDimension) return source
        val scale = maxDimension.toDouble() / largest.toDouble()
        val w = max(1, (source.width * scale).roundToInt())
        val h = max(1, (source.height * scale).roundToInt())
        return Bitmap.createScaledBitmap(source, w, h, true)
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

    private fun recompressZip(input: InputStream, zos: ZipOutputStream) {
        ZipInputStream(BufferedInputStream(input)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                zos.putNextEntry(ZipEntry(entry.name))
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
