package com.pvelo.domain.model

/**
 * Runtime compression knobs. [targetSizeBytes] enables smart/target-size mode
 * (typically with [CompressionPreset.Custom]).
 */
data class CompressionOptions(
    val preset: CompressionPreset,
    val targetSizeBytes: Long? = null,
    val imageOutputFormat: ImageOutputFormat = ImageOutputFormat.Jpeg,
    val videoContainer: VideoContainer = VideoContainer.Mp4,
    val stripAudio: Boolean = false,
    val stripMetadata: Boolean = true,
    val outputLocation: OutputLocationMode = OutputLocationMode.AppDefault,
    val customOutputDirectory: String? = null,
) {
    companion object {
        fun from(
            preset: CompressionPreset,
            targetSizeMb: Int? = null,
            imageOutputFormat: ImageOutputFormat = ImageOutputFormat.Jpeg,
            videoContainer: VideoContainer = VideoContainer.Mp4,
            stripAudio: Boolean = false,
            stripMetadata: Boolean = true,
            outputLocation: OutputLocationMode = OutputLocationMode.AppDefault,
            customOutputDirectory: String? = null,
        ): CompressionOptions {
            val bytes = targetSizeMb
                ?.takeIf { preset == CompressionPreset.Custom && it > 0 }
                ?.toLong()
                ?.times(1024L * 1024L)
            return CompressionOptions(
                preset = preset,
                targetSizeBytes = bytes,
                imageOutputFormat = imageOutputFormat,
                videoContainer = videoContainer,
                stripAudio = stripAudio,
                stripMetadata = stripMetadata,
                outputLocation = outputLocation,
                customOutputDirectory = customOutputDirectory,
            )
        }
    }
}
