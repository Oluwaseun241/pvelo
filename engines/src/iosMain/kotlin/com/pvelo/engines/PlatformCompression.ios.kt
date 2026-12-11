package com.pvelo.engines

import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.VideoContainer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.AVFoundation.AVAssetExportPreset1280x720
import platform.AVFoundation.AVAssetExportPreset1920x1080
import platform.AVFoundation.AVAssetExportPreset640x480
import platform.AVFoundation.AVAssetExportPresetHighestQuality
import platform.AVFoundation.AVAssetExportPresetLowQuality
import platform.AVFoundation.AVAssetExportPresetMediumQuality
import platform.AVFoundation.AVAssetExportSession
import platform.AVFoundation.AVAssetExportSessionStatusCompleted
import platform.AVFoundation.AVAssetExportSessionStatusFailed
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMutableComposition
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.exportAsynchronouslyWithCompletionHandler
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.PDFKit.PDFDocument
import platform.PDFKit.kPDFDisplayBoxMediaBox
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsBeginPDFContextToFile
import platform.UIKit.UIGraphicsBeginPDFPageWithInfo
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsEndPDFContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePNGRepresentation
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_time
import platform.posix.memcpy
import kotlin.math.max

/**
 * Real iOS codecs: UIImage (HEIC/JPEG/PNG), ZIP via zlib, PDFKit page rasterize,
 * AVAssetExportSession for MP4. Written for Apple targets (build on macOS).
 */
@OptIn(ExperimentalForeignApi::class)
actual object PlatformCompression {
    actual fun ensureDirectory(path: String): Boolean {
        val fm = NSFileManager.defaultManager
        return if (fm.fileExistsAtPath(path)) {
            true
        } else {
            fm.createDirectoryAtPath(
                path = path,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
    }

    actual fun currentTimeMillis(): Long =
        (NSDate().timeIntervalSince1970 * 1000.0).toLong()

    actual fun fileSize(path: String): Long? {
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, null) ?: return null
        val size = attrs[NSFileSize] as? NSNumber ?: return null
        return size.longValue
    }

    actual fun availableBytes(path: String): Long? {
        val fm = NSFileManager.defaultManager
        val attrs = fm.attributesOfFileSystemForPath(path, null)
            ?: fm.attributesOfFileSystemForPath(NSTemporaryDirectory(), null)
            ?: return null
        val free = attrs[platform.Foundation.NSFileSystemFreeSize] as? NSNumber ?: return null
        return free.longValue.takeIf { it > 0L }
    }

    actual fun pathExists(path: String): Boolean =
        NSFileManager.defaultManager.fileExistsAtPath(path)

    actual fun createTempDirectory(prefix: String): String {
        val root = NSTemporaryDirectory().trimEnd('/')
        val path = "$root/$prefix-${(NSDate().timeIntervalSince1970 * 1_000_000.0).toLong()}"
        ensureDirectory(path)
        return path
    }

    actual fun deleteRecursively(path: String) {
        NSFileManager.defaultManager.removeItemAtPath(path, null)
    }

    actual fun cancelActive(jobId: String) {
        ActiveProcessRegistry.cancel(jobId)
    }

    actual fun compressImage(
        inputPath: String,
        outputPath: String,
        params: ImageCompressParams,
    ): Result<Long> = runCatching {
        ensureParent(outputPath)
        val original = UIImage.imageWithContentsOfFile(inputPath)
            ?: error("Unsupported or corrupt image (HEIC/JPEG/PNG/…): $inputPath")
        val format = params.outputFormat
        val target = params.targetSizeBytes
        if (target == null || format == ImageOutputFormat.Png) {
            writeImage(original, outputPath, format, params.quality, params.maxDimension)
        } else {
            var quality = params.quality.coerceIn(20, 95)
            var best = 0L
            while (quality >= 20) {
                best = writeImage(original, outputPath, format, quality, params.maxDimension)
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
        ensureParent(outputPath)
        require(NSFileManager.defaultManager.fileExistsAtPath(inputPath)) {
            "Input not found: $inputPath"
        }
        val entries = if (inputPath.endsWith(".zip", ignoreCase = true)) {
            IosZipSupport.readEntries(readAllBytes(inputPath)).ifEmpty {
                listOf(IosZipSupport.Entry(entryName, readAllBytes(inputPath), false))
            }
        } else {
            listOf(IosZipSupport.Entry(entryName, readAllBytes(inputPath), false))
        }
        writeAllBytes(outputPath, IosZipSupport.writeEntries(entries, params.level))
        fileSize(outputPath)?.also { require(it > 0L) { "Empty ZIP output" } }
            ?: error("Empty ZIP output")
    }

    actual fun compressPdf(
        inputPath: String,
        outputPath: String,
        params: PdfCompressParams,
    ): Result<Long> = runCatching {
        ensureParent(outputPath)
        val document = PDFDocument(uRL = NSURL.fileURLWithPath(inputPath))
            ?: error("Cannot open PDF: $inputPath")
        val pageCount = document.pageCount.toInt()
        require(pageCount > 0) { "PDF has no pages" }

        val maxDim = (params.maxImageDimension ?: 1600).toDouble()
        val jpegQuality = params.imageQuality.toDouble().coerceIn(0.25, 0.95)

        UIGraphicsBeginPDFContextToFile(outputPath, CGRectMake(0.0, 0.0, 0.0, 0.0), null)
        try {
            for (index in 0 until pageCount) {
                val page = document.pageAtIndex(index.toULong()) ?: continue
                val (width, height) = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents {
                    size.width to size.height
                }
                val largest = max(width, height).coerceAtLeast(1.0)
                val scale = if (largest > maxDim) maxDim / largest else 1.0
                val targetW = width * scale
                val targetH = height * scale
                val pageRect = CGRectMake(0.0, 0.0, targetW, targetH)
                val thumb = page.thumbnailOfSize(
                    CGSizeMake(targetW, targetH),
                    forBox = kPDFDisplayBoxMediaBox,
                )
                val jpeg = UIImageJPEGRepresentation(thumb, jpegQuality)
                    ?: error("PDF page encode failed at $index")
                val image = UIImage(data = jpeg) ?: error("PDF page decode failed at $index")
                UIGraphicsBeginPDFPageWithInfo(pageRect, null)
                image.drawInRect(pageRect)
            }
        } finally {
            UIGraphicsEndPDFContext()
        }

        fileSize(outputPath)?.also { require(it > 0L) { "Empty PDF output" } }
            ?: error("Empty PDF output")
    }

    actual fun compressVideo(
        inputPath: String,
        outputPath: String,
        params: VideoCompressParams,
        onProgress: ((Float) -> Unit)?,
    ): Result<Long> = runCatching {
        require(params.container == VideoContainer.Mp4) {
            "iOS video export currently supports MP4 only."
        }
        ensureParent(outputPath)
        NSFileManager.defaultManager.removeItemAtPath(outputPath, null)

        val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(inputPath), options = null)
        val preset = videoPreset(params)
        val exportAsset = if (params.stripAudio) {
            val composition = AVMutableComposition()
            asset.tracksWithMediaType(AVMediaTypeVideo).forEach { track ->
                val compTrack = composition.addMutableTrackWithMediaType(
                    mediaType = AVMediaTypeVideo,
                    preferredTrackID = 0,
                )
                compTrack?.insertTimeRange(
                    timeRange = track.timeRange,
                    ofTrack = track,
                    atTime = kCMTimeZero,
                    error = null,
                )
            }
            composition
        } else {
            asset
        }

        val session = AVAssetExportSession(asset = exportAsset, presetName = preset)
            ?: error("Cannot create AVAssetExportSession for $inputPath")
        session.outputURL = NSURL.fileURLWithPath(outputPath)
        session.outputFileType = AVFileTypeMPEG4
        runExport(session, params.jobId, onProgress)
        onProgress?.invoke(1f)
        fileSize(outputPath)?.also { require(it > 0L) { "Empty video output" } }
            ?: error("Empty video output")
    }

    actual fun compressOfficeDocument(
        inputPath: String,
        outputPath: String,
        params: OfficeCompressParams,
    ): Result<Long> = runCatching {
        ensureParent(outputPath)
        var quality = params.imageQuality
        var maxDim = params.maxImageDimension
        var lastSize = 0L
        val target = params.targetSizeBytes
        val sourceBytes = readAllBytes(inputPath)
        repeat(if (target != null) 4 else 1) { attempt ->
            val entries = IosZipSupport.readEntries(sourceBytes)
            require(entries.isNotEmpty()) { "Not a valid Office Open XML package: $inputPath" }
            val rewritten = entries.map { entry ->
                if (!entry.isDirectory && isOfficeMediaImage(entry.name)) {
                    entry.copy(data = recompressImageBytes(entry.data, quality, maxDim))
                } else {
                    entry
                }
            }
            writeAllBytes(outputPath, IosZipSupport.writeEntries(rewritten, params.zipLevel))
            lastSize = fileSize(outputPath) ?: 0L
            if (target == null || lastSize <= target || attempt == 3) {
                return@runCatching lastSize.also { require(it > 0L) { "Empty Office output" } }
            }
            quality = (quality - 15).coerceAtLeast(25)
            maxDim = maxDim?.let { (it * 0.85).toInt().coerceAtLeast(640) } ?: 1280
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
        ensureParent(outputPath)
        NSFileManager.defaultManager.removeItemAtPath(outputPath, null)

        UIGraphicsBeginPDFContextToFile(outputPath, CGRectMake(0.0, 0.0, 0.0, 0.0), null)
        var pages = 0
        try {
            inputPaths.zip(kinds).forEach { (path, kind) ->
                when (kind.lowercase()) {
                    "pdf" -> {
                        val document = PDFDocument(uRL = NSURL.fileURLWithPath(path))
                            ?: error("Cannot open PDF: $path")
                        val count = document.pageCount.toInt()
                        for (index in 0 until count) {
                            val page = document.pageAtIndex(index.toULong()) ?: continue
                            val (width, height) = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents {
                                size.width to size.height
                            }
                            val pageRect = CGRectMake(0.0, 0.0, width.coerceAtLeast(1.0), height.coerceAtLeast(1.0))
                            val thumb = page.thumbnailOfSize(
                                CGSizeMake(width, height),
                                forBox = kPDFDisplayBoxMediaBox,
                            )
                            UIGraphicsBeginPDFPageWithInfo(pageRect, null)
                            thumb.drawInRect(pageRect)
                            pages++
                        }
                    }
                    "image" -> {
                        val image = UIImage.imageWithContentsOfFile(path)
                            ?: error("Unsupported image for merge: $path")
                        val (width, height) = image.size.useContents {
                            this.width.coerceAtLeast(1.0) to this.height.coerceAtLeast(1.0)
                        }
                        val pageRect = CGRectMake(0.0, 0.0, width, height)
                        UIGraphicsBeginPDFPageWithInfo(pageRect, null)
                        image.drawInRect(pageRect)
                        pages++
                    }
                    else -> error("Unsupported merge kind: $kind")
                }
            }
        } finally {
            UIGraphicsEndPDFContext()
        }
        require(pages > 0) { "Merged PDF has no pages" }
        fileSize(outputPath)?.also { require(it > 0L) { "Empty merge output" } }
            ?: error("Empty merge output")
    }

    private fun runExport(
        session: AVAssetExportSession,
        jobId: String?,
        onProgress: ((Float) -> Unit)?,
    ) {
        val semaphore = dispatch_semaphore_create(0)
        val handle = AutoCloseable {
            session.cancelExport()
            dispatch_semaphore_signal(semaphore)
        }
        if (jobId != null) ActiveProcessRegistry.register(jobId, handle)
        try {
            session.exportAsynchronouslyWithCompletionHandler {
                onProgress?.invoke(0.95f)
                dispatch_semaphore_signal(semaphore)
            }
            while (
                dispatch_semaphore_wait(
                    semaphore,
                    dispatch_time(DISPATCH_TIME_NOW, 200_000_000),
                ) != 0L
            ) {
                onProgress?.invoke(session.progress.coerceIn(0f, 0.95f))
            }
            when (session.status) {
                AVAssetExportSessionStatusCompleted -> Unit
                AVAssetExportSessionStatusFailed ->
                    error(session.error?.localizedDescription ?: "Video export failed")
                else -> error("Video export cancelled or incomplete (status=${session.status})")
            }
        } finally {
            if (jobId != null) ActiveProcessRegistry.unregister(jobId)
        }
    }

    private fun videoPreset(params: VideoCompressParams): String {
        val height = params.maxHeight
        return when {
            height != null && height <= 480 -> AVAssetExportPreset640x480
            height != null && height <= 720 -> AVAssetExportPreset1280x720
            height != null && height <= 1080 -> AVAssetExportPreset1920x1080
            params.videoCrf >= 40 -> AVAssetExportPresetLowQuality
            params.videoCrf >= 34 -> AVAssetExportPresetMediumQuality
            params.videoCrf >= 30 -> AVAssetExportPreset1280x720
            else -> AVAssetExportPresetHighestQuality
        }
    }

    private fun writeImage(
        source: UIImage,
        outputPath: String,
        format: ImageOutputFormat,
        quality: Int,
        maxDimension: Int?,
    ): Long {
        val scaled = scaleIfNeeded(source, maxDimension)
        val data: NSData = when (format) {
            ImageOutputFormat.Png -> UIImagePNGRepresentation(scaled)
                ?: error("PNG encode failed")
            ImageOutputFormat.Jpeg, ImageOutputFormat.Webp -> {
                // UIKit has no WebP encoder — JPEG is the portable lossy output.
                UIImageJPEGRepresentation(scaled, quality.coerceIn(1, 100) / 100.0)
                    ?: error("JPEG encode failed")
            }
        }
        require(data.writeToFile(outputPath, atomically = true)) {
            "Failed to write image: $outputPath"
        }
        return fileSize(outputPath) ?: data.length.toLong()
    }

    private fun scaleIfNeeded(source: UIImage, maxDimension: Int?): UIImage {
        if (maxDimension == null) return source
        val (width, height) = source.size.useContents { this.width to this.height }
        val largest = max(width, height)
        if (largest <= maxDimension) return source
        val scale = maxDimension.toDouble() / largest
        val newW = width * scale
        val newH = height * scale
        val newSize = CGSizeMake(newW, newH)
        UIGraphicsBeginImageContextWithOptions(newSize, false, 1.0)
        source.drawInRect(CGRectMake(0.0, 0.0, newW, newH))
        val out = UIGraphicsGetImageFromCurrentImageContext()
        UIGraphicsEndImageContext()
        return out ?: source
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
            lower.endsWith(".tiff") ||
            lower.endsWith(".heic")
    }

    private fun recompressImageBytes(
        bytes: ByteArray,
        quality: Int,
        maxDimension: Int?,
    ): ByteArray {
        val tmpIn = NSTemporaryDirectory() + "pvelo-office-in-${currentTimeMillis()}.img"
        val tmpOut = NSTemporaryDirectory() + "pvelo-office-out-${currentTimeMillis()}.jpg"
        return try {
            writeAllBytes(tmpIn, bytes)
            val image = UIImage.imageWithContentsOfFile(tmpIn) ?: return bytes
            writeImage(image, tmpOut, ImageOutputFormat.Jpeg, quality, maxDimension)
            readAllBytes(tmpOut)
        } catch (_: Throwable) {
            bytes
        } finally {
            NSFileManager.defaultManager.removeItemAtPath(tmpIn, null)
            NSFileManager.defaultManager.removeItemAtPath(tmpOut, null)
        }
    }

    private fun ensureParent(path: String) {
        val parent = path.substringBeforeLast('/', missingDelimiterValue = "")
        if (parent.isNotEmpty()) ensureDirectory(parent)
    }

    private fun readAllBytes(path: String): ByteArray {
        val data = NSData.dataWithContentsOfFile(path) ?: error("Cannot read: $path")
        return ByteArray(data.length.toInt()).also { out ->
            out.usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
        }
    }

    private fun writeAllBytes(path: String, bytes: ByteArray) {
        bytes.usePinned { pinned ->
            val data = NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
            require(data.writeToFile(path, atomically = true)) { "Failed to write: $path" }
        }
    }
}
