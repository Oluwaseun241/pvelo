package com.pvelo.engines

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.CompressionOptions
import com.pvelo.domain.model.FileCategory
import com.pvelo.domain.util.SizeEstimator
import kotlin.coroutines.cancellation.CancellationException

/**
 * Measures real compressed size by running the same codecs into a temp folder.
 * Falls back to heuristics for video (too slow) or when a probe fails.
 */
object OutputSizeProber {
    private const val MaxProbeFiles = 8
    private const val MaxProbeBytesPerFile = 80L * 1024L * 1024L

    fun probeBatch(
        files: List<CompressibleFile>,
        options: CompressionOptions,
        isActive: () -> Boolean = { true },
    ): SizeEstimator.Estimate {
        val original = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (files.isEmpty()) {
            return SizeEstimator.Estimate(originalBytes = 0L, estimatedBytes = 0L)
        }

        val tempRoot = PlatformCompression.createTempDirectory("pvelo-estimate")
        try {
            var estimated = 0L
            var measuredAny = false
            var usedFallback = false
            files.forEachIndexed { index, file ->
                if (!isActive()) throw CancellationException("Size probe cancelled")
                val result = probeFile(file, options, tempRoot, index)
                estimated += result.bytes
                if (result.measured) measuredAny = true
                if (result.fallback) usedFallback = true
            }
            return SizeEstimator.Estimate(
                originalBytes = original,
                estimatedBytes = estimated.coerceAtLeast(1L),
                measured = measuredAny,
                usedHeuristicFallback = usedFallback,
            )
        } finally {
            PlatformCompression.deleteRecursively(tempRoot)
        }
    }

    private data class ProbeResult(
        val bytes: Long,
        val measured: Boolean,
        val fallback: Boolean,
    )

    private fun probeFile(
        file: CompressibleFile,
        options: CompressionOptions,
        tempRoot: String,
        index: Int,
    ): ProbeResult {
        val fallback = SizeEstimator.estimateFile(
            file = file,
            preset = options.preset,
            targetSizeBytes = options.targetSizeBytes,
        )
        if (file.category == FileCategory.Video) {
            return ProbeResult(fallback, measured = false, fallback = true)
        }
        if (file.category == FileCategory.Unsupported) {
            return ProbeResult(file.sizeBytes.coerceAtLeast(0L), measured = false, fallback = true)
        }
        if (index >= MaxProbeFiles || file.sizeBytes > MaxProbeBytesPerFile) {
            return ProbeResult(fallback, measured = false, fallback = true)
        }

        val out = "$tempRoot/probe-$index"
        val probed = when (file.category) {
            FileCategory.Image -> {
                val params = options.toImageParams()
                val path = "$out.${params.outputFormat.fileExtension()}"
                PlatformCompression.compressImage(file.path, path, params).getOrNull()
            }
            FileCategory.Pdf -> {
                val path = "$out.pdf"
                PlatformCompression.compressPdf(file.path, path, options.toPdfParams()).getOrNull()
            }
            FileCategory.Archive -> {
                val path = "$out.zip"
                PlatformCompression.compressToZip(
                    inputPath = file.path,
                    outputPath = path,
                    entryName = file.displayName,
                    params = options.toZipParams(),
                ).getOrNull()
            }
            FileCategory.Office -> {
                val path = "$out.${file.displayName.substringAfterLast('.', "bin")}"
                PlatformCompression.compressOfficeDocument(
                    inputPath = file.path,
                    outputPath = path,
                    params = options.toOfficeParams(),
                ).getOrNull()
            }
            FileCategory.Video, FileCategory.Unsupported -> null
        }
        val bytes = probed?.takeIf { it > 0L }
        return if (bytes != null) {
            ProbeResult(bytes, measured = true, fallback = false)
        } else {
            ProbeResult(fallback, measured = false, fallback = true)
        }
    }
}
