package com.pvelo.engines

import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.CompressionPreset
import com.pvelo.domain.model.ImageOutputFormat
import com.pvelo.domain.model.VideoContainer

data class ImageCompressParams(
    val quality: Int,
    val maxDimension: Int?,
    val targetSizeBytes: Long? = null,
    val outputFormat: ImageOutputFormat = ImageOutputFormat.Jpeg,
    val stripMetadata: Boolean = true,
)

data class ZipCompressParams(
    val level: Int,
)

data class PdfCompressParams(
    val imageQuality: Float,
    val maxImageDimension: Int?,
    val stripMetadata: Boolean,
    val targetSizeBytes: Long? = null,
)

data class OfficeCompressParams(
    val imageQuality: Int,
    val maxImageDimension: Int?,
    val zipLevel: Int,
    val targetSizeBytes: Long? = null,
)

data class VideoCompressParams(
    val videoCrf: Int,
    val audioBitrateKbps: Int,
    val maxHeight: Int?,
    val preset: String,
    val targetSizeBytes: Long? = null,
    val jobId: String? = null,
    val container: VideoContainer = VideoContainer.Mp4,
    val stripAudio: Boolean = false,
    val stripMetadata: Boolean = true,
)

fun CompressionOptions.toImageParams(): ImageCompressParams {
    val base = preset.toImageParams()
    return base.copy(
        targetSizeBytes = targetSizeBytes,
        outputFormat = imageOutputFormat,
        stripMetadata = stripMetadata,
    )
}

fun CompressionOptions.toZipParams(): ZipCompressParams = preset.toZipParams()

fun CompressionOptions.toPdfParams(): PdfCompressParams {
    val base = preset.toPdfParams()
    return base.copy(
        targetSizeBytes = targetSizeBytes,
        stripMetadata = stripMetadata,
    )
}

fun CompressionOptions.toOfficeParams(): OfficeCompressParams {
    val base = preset.toOfficeParams()
    return base.copy(targetSizeBytes = targetSizeBytes)
}

fun CompressionOptions.toVideoParams(jobId: String? = null): VideoCompressParams {
    val base = preset.toVideoParams()
    return base.copy(
        targetSizeBytes = targetSizeBytes,
        jobId = jobId,
        container = videoContainer,
        stripAudio = stripAudio,
        stripMetadata = stripMetadata,
    )
}

fun CompressionPreset.toImageParams(): ImageCompressParams = when (this) {
    CompressionPreset.Low -> ImageCompressParams(quality = 88, maxDimension = null)
    CompressionPreset.Medium -> ImageCompressParams(quality = 72, maxDimension = 2048)
    CompressionPreset.High -> ImageCompressParams(quality = 55, maxDimension = 1600)
    CompressionPreset.Maximum -> ImageCompressParams(quality = 40, maxDimension = 1280)
    CompressionPreset.Custom -> ImageCompressParams(quality = 65, maxDimension = 1920)
}

fun CompressionPreset.toZipParams(): ZipCompressParams = when (this) {
    CompressionPreset.Low -> ZipCompressParams(level = 1)
    CompressionPreset.Medium -> ZipCompressParams(level = 5)
    CompressionPreset.High -> ZipCompressParams(level = 7)
    CompressionPreset.Maximum -> ZipCompressParams(level = 9)
    CompressionPreset.Custom -> ZipCompressParams(level = 6)
}

fun CompressionPreset.toPdfParams(): PdfCompressParams = when (this) {
    CompressionPreset.Low -> PdfCompressParams(imageQuality = 0.85f, maxImageDimension = null, stripMetadata = false)
    CompressionPreset.Medium -> PdfCompressParams(imageQuality = 0.70f, maxImageDimension = 1600, stripMetadata = true)
    CompressionPreset.High -> PdfCompressParams(imageQuality = 0.55f, maxImageDimension = 1280, stripMetadata = true)
    CompressionPreset.Maximum -> PdfCompressParams(imageQuality = 0.40f, maxImageDimension = 1024, stripMetadata = true)
    CompressionPreset.Custom -> PdfCompressParams(imageQuality = 0.62f, maxImageDimension = 1440, stripMetadata = true)
}

fun CompressionPreset.toOfficeParams(): OfficeCompressParams = when (this) {
    CompressionPreset.Low -> OfficeCompressParams(imageQuality = 85, maxImageDimension = null, zipLevel = 5)
    CompressionPreset.Medium -> OfficeCompressParams(imageQuality = 70, maxImageDimension = 1600, zipLevel = 7)
    CompressionPreset.High -> OfficeCompressParams(imageQuality = 55, maxImageDimension = 1280, zipLevel = 8)
    CompressionPreset.Maximum -> OfficeCompressParams(imageQuality = 40, maxImageDimension = 1024, zipLevel = 9)
    CompressionPreset.Custom -> OfficeCompressParams(imageQuality = 60, maxImageDimension = 1440, zipLevel = 8)
}

fun CompressionPreset.toVideoParams(): VideoCompressParams = when (this) {
    CompressionPreset.Low -> VideoCompressParams(videoCrf = 28, audioBitrateKbps = 128, maxHeight = null, preset = "veryfast")
    CompressionPreset.Medium -> VideoCompressParams(videoCrf = 32, audioBitrateKbps = 96, maxHeight = 1080, preset = "veryfast")
    CompressionPreset.High -> VideoCompressParams(videoCrf = 36, audioBitrateKbps = 64, maxHeight = 720, preset = "faster")
    CompressionPreset.Maximum -> VideoCompressParams(videoCrf = 40, audioBitrateKbps = 48, maxHeight = 480, preset = "faster")
    CompressionPreset.Custom -> VideoCompressParams(videoCrf = 34, audioBitrateKbps = 80, maxHeight = 900, preset = "veryfast")
}

fun ImageOutputFormat.fileExtension(): String = when (this) {
    ImageOutputFormat.Jpeg -> "jpg"
    ImageOutputFormat.Png -> "png"
    ImageOutputFormat.Webp -> "webp"
}

fun VideoContainer.fileExtension(): String = when (this) {
    VideoContainer.Mp4 -> "mp4"
    VideoContainer.Webm -> "webm"
}

/**
 * Platform codecs. Android, Desktop, and iOS implement real compression paths.
 * Desktop HEIC/AVIF depend on ImageIO plugins; Android uses ImageDecoder; iOS uses UIImage.
 */
expect object PlatformCompression {
    fun ensureDirectory(path: String): Boolean
    fun currentTimeMillis(): Long
    fun fileSize(path: String): Long?
    fun availableBytes(path: String): Long?
    fun pathExists(path: String): Boolean
    fun createTempDirectory(prefix: String): String
    fun deleteRecursively(path: String)

    fun cancelActive(jobId: String)

    fun compressImage(
        inputPath: String,
        outputPath: String,
        params: ImageCompressParams,
    ): Result<Long>

    fun compressToZip(
        inputPath: String,
        outputPath: String,
        entryName: String,
        params: ZipCompressParams,
    ): Result<Long>

    fun compressPdf(
        inputPath: String,
        outputPath: String,
        params: PdfCompressParams,
    ): Result<Long>

    fun compressVideo(
        inputPath: String,
        outputPath: String,
        params: VideoCompressParams,
        onProgress: ((Float) -> Unit)? = null,
    ): Result<Long>

    fun compressOfficeDocument(
        inputPath: String,
        outputPath: String,
        params: OfficeCompressParams,
    ): Result<Long>

    /**
     * Merge PDFs and/or images into a single PDF, in list order.
     * [kinds] is parallel to [inputPaths]: "pdf" or "image".
     */
    fun mergeDocuments(
        inputPaths: List<String>,
        kinds: List<String>,
        outputPath: String,
    ): Result<Long>
}
