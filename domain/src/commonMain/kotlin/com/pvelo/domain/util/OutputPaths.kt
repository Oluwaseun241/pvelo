package com.pvelo.domain.util

import com.pvelo.domain.model.CompressibleFile
import com.pvelo.domain.model.OutputLocationMode

object OutputPaths {
    fun resolveDirectory(
        file: CompressibleFile,
        mode: OutputLocationMode,
        appDefaultDirectory: String,
        customDirectory: String?,
    ): String {
        return when (mode) {
            OutputLocationMode.AppDefault -> appDefaultDirectory
            OutputLocationMode.Custom -> customDirectory?.takeIf { it.isNotBlank() } ?: appDefaultDirectory
            OutputLocationMode.SameFolder -> parentDirectory(file.path) ?: appDefaultDirectory
        }
    }

    fun parentDirectory(path: String): String? {
        val normalized = path.trimEnd('/', '\\')
        val slash = maxOf(normalized.lastIndexOf('/'), normalized.lastIndexOf('\\'))
        if (slash <= 0) return null
        return normalized.substring(0, slash)
    }
}
