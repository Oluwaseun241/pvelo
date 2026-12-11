package com.pvelo.engines

import java.io.File

/**
 * Resolves optional native helpers shipped next to the app or on PATH:
 * - ffmpeg / ffprobe (video + HEIC/AVIF fallback decode)
 * - heif-convert / magick (HEIC decode)
 */
internal object DesktopTooling {
    fun resolveFfmpeg(): String? = resolveTool("ffmpeg", envKey = "PVELO_FFMPEG")

    fun resolveFfprobe(): String? = resolveTool("ffprobe", envKey = "PVELO_FFPROBE")

    fun resolveHeifConvert(): String? = resolveTool("heif-convert", envKey = "PVELO_HEIF_CONVERT")

    fun resolveMagick(): String? =
        resolveTool("magick", envKey = "PVELO_MAGICK")
            ?: resolveTool("convert", envKey = "PVELO_CONVERT")

    fun ffmpegMissingMessage(): String =
        "ffmpeg not found. Install it (Fedora: sudo dnf install ffmpeg), " +
            "vendor it with ./scripts/vendor-ffmpeg.sh before packaging, " +
            "or set PVELO_FFMPEG to the binary path."

    private fun resolveTool(name: String, envKey: String): String? {
        System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }?.let { path ->
            if (File(path).canExecute()) return path
        }
        bundledCandidates(name).firstOrNull { it.canExecute() }?.let { return it.absolutePath }
        return pathLookup(name)
    }

    private fun bundledCandidates(name: String): List<File> {
        val roots = linkedSetOf<File>()
        System.getProperty("pvelo.runtime.dir")?.let { roots += File(it) }
        System.getenv("APPDIR")?.let { roots += File(it) } // AppImage
        System.getenv("FLATPAK_DEST")?.let { roots += File(it) }
        // Compose Desktop: .../Pvelo/bin/Pvelo → sibling lib/runtime or usr/bin
        runCatching {
            val codeSource = DesktopTooling::class.java.protectionDomain?.codeSource?.location
            val jarOrDir = codeSource?.toURI()?.let { File(it) }
            jarOrDir?.parentFile?.let { roots += it }
            jarOrDir?.parentFile?.parentFile?.let { roots += it }
            jarOrDir?.parentFile?.parentFile?.parentFile?.let { roots += it }
        }
        File(".").absoluteFile.let { roots += it }

        val out = mutableListOf<File>()
        for (root in roots) {
            out += File(root, name)
            out += File(root, "bin/$name")
            out += File(root, "usr/bin/$name")
            out += File(root, "runtime/$name")
            out += File(root, "lib/runtime/$name")
            out += File(root, "tools/ffmpeg/$name")
        }
        // Repo-relative vendor path when running from source.
        out += File("tools/ffmpeg/$name")
        out += File("../tools/ffmpeg/$name")
        return out
    }

    private fun pathLookup(name: String): String? {
        val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
        return path.asSequence()
            .map { File(it, name) }
            .firstOrNull { it.canExecute() }
            ?.absolutePath
    }
}
