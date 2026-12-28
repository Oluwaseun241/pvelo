package com.pvelo.shared.platform

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Prefer native desktop portals/dialogs on Linux so the picker matches the DE
 * (KDE/GNOME) instead of the dated Swing chooser.
 *
 * Important: user Cancel must not fall through to another dialog tool.
 */
internal object NativeFileDialogs {
    private val extensions = listOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "tif", "tiff", "avif",
        "pdf",
        "zip", "tar", "gz", "tgz", "7z",
        "mp4", "mov", "mkv", "webm", "m4v", "avi",
        "docx", "pptx", "xlsx",
    )

    /** zenity: `Name | *.ext *.ext` */
    private val zenityCompressibleFilter: String
        get() {
            val patterns = extensions.joinToString(" ") { ext -> "*.$ext *.${ext.uppercase()}" }
            return "Compressible files | $patterns"
        }

    /** Qt/kdialog: `Name (*.ext *.EXT);;All files (*)` — case both ways; Linux filters are case-sensitive. */
    private val kdialogCompressibleFilter: String
        get() {
            val patterns = extensions.joinToString(" ") { ext -> "*.$ext *.${ext.uppercase()}" }
            return "Compressible files ($patterns);;All files (*)"
        }

    sealed class Outcome {
        data class Selected(val files: List<File>) : Outcome()
        data object Cancelled : Outcome()
        data object Unavailable : Outcome()
    }

    fun openMultiFilePicker(startDir: File = File(System.getProperty("user.home"))): Outcome {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("linux") -> openLinux(startDir)
            os.contains("mac") -> openMac(startDir)
            os.contains("win") -> openWindows(startDir)
            else -> Outcome.Unavailable
        }
    }

    private fun openLinux(startDir: File): Outcome {
        val desktop = (System.getenv("XDG_CURRENT_DESKTOP").orEmpty() + " " +
            System.getenv("DESKTOP_SESSION").orEmpty()).lowercase()

        val preferredFirst = desktop.contains("kde") || desktop.contains("plasma")
        val primary = if (preferredFirst) ::runKdialog else ::runZenity
        val secondary = if (preferredFirst) ::runZenity else ::runKdialog

        return when (val first = primary(startDir)) {
            is Outcome.Unavailable -> secondary(startDir)
            else -> first // Selected or Cancelled — never open another picker
        }
    }

    private fun runKdialog(startDir: File): Outcome {
        if (!commandExists("kdialog")) return Outcome.Unavailable
        // Options must come BEFORE --getopenfilename; dir + filter are its positional args.
        val command = listOf(
            "kdialog",
            "--title", "Select files to compress",
            "--multiple",
            "--separate-output",
            "--getopenfilename",
            startDir.absolutePath + File.separator,
            kdialogCompressibleFilter,
        )
        return outcomeFromProcess(command)
    }

    private fun runZenity(startDir: File): Outcome {
        if (!commandExists("zenity")) return Outcome.Unavailable
        val command = listOf(
            "zenity",
            "--file-selection",
            "--multiple",
            "--separator=\n",
            "--title=Select files to compress",
            "--filename=${startDir.absolutePath}${File.separator}",
            "--file-filter=$zenityCompressibleFilter",
            "--file-filter=All files | *",
        )
        return outcomeFromProcess(command)
    }

    private fun openWindows(startDir: File): Outcome {
        val powershell = when {
            commandExists("powershell.exe") -> "powershell.exe"
            commandExists("powershell") -> "powershell"
            else -> return Outcome.Unavailable
        }
        val patterns = extensions.joinToString(";") { ext -> "*.$ext;*.${ext.uppercase()}" }
        val initialDir = startDir.absolutePath.replace("'", "''")
        val script = """
            Add-Type -AssemblyName System.Windows.Forms
            [System.Windows.Forms.Application]::EnableVisualStyles()
            ${'$'}dialog = New-Object System.Windows.Forms.OpenFileDialog
            ${'$'}dialog.Title = 'Select files to compress'
            ${'$'}dialog.Multiselect = ${'$'}true
            ${'$'}dialog.InitialDirectory = '$initialDir'
            ${'$'}dialog.Filter = 'Compressible files|$patterns|All files|*.*'
            if (${'$'}dialog.ShowDialog() -eq [System.Windows.Forms.DialogResult]::OK) {
              ${'$'}dialog.FileNames -join [Environment]::NewLine
            }
        """.trimIndent()
        return outcomeFromProcess(
            listOf(powershell, "-NoProfile", "-STA", "-Command", script),
            emptyMeansCancelled = true,
        )
    }

    private fun openMac(startDir: File): Outcome {
        if (!commandExists("osascript")) return Outcome.Unavailable
        val script = """
            try
              set theFiles to choose file with prompt "Select files to compress" with multiple selections allowed
              set out to ""
              repeat with f in theFiles
                set out to out & (POSIX path of f) & linefeed
              end repeat
              return out
            on error number -128
              return ""
            end try
        """.trimIndent()
        return outcomeFromProcess(listOf("osascript", "-e", script), emptyMeansCancelled = true)
    }

    private fun commandExists(name: String): Boolean {
        val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
        val names = if (isWindows() && !name.endsWith(".exe", ignoreCase = true)) {
            listOf("$name.exe", name)
        } else {
            listOf(name)
        }
        return path.any { dir ->
            names.any { nameOnDisk ->
                val file = File(dir, nameOnDisk)
                file.isFile && (file.canExecute() || isWindows())
            }
        }
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().contains("win", ignoreCase = true)

    private fun outcomeFromProcess(
        command: List<String>,
        emptyMeansCancelled: Boolean = false,
    ): Outcome {
        return runCatching {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(10, TimeUnit.MINUTES)
            if (!finished) {
                process.destroyForcibly()
                return Outcome.Cancelled
            }
            val code = process.exitValue()
            val raw = process.inputStream.bufferedReader().readText()
            if (code != 0) return Outcome.Cancelled
            val files = parsePaths(raw)
            if (files.isEmpty() && (emptyMeansCancelled || raw.isBlank())) {
                return Outcome.Cancelled
            }
            Outcome.Selected(files)
        }.getOrDefault(Outcome.Unavailable)
    }

    private fun parsePaths(raw: String): List<File> {
        if (raw.isBlank()) return emptyList()
        val candidates = when {
            raw.contains('\n') -> raw.split('\n')
            raw.contains('\u0000') -> raw.split('\u0000')
            else -> splitAbsolutePaths(raw)
        }
        return candidates
            .map { it.trim().trim('"') }
            .filter { it.isNotEmpty() }
            .map { File(it) }
            .filter { it.isFile }
            .distinctBy { it.absolutePath }
    }

    private fun splitAbsolutePaths(raw: String): List<String> {
        // kdialog without --separate-output can emit: /a/b /c/d
        if (!raw.contains(" /")) return listOf(raw.trim())
        val parts = mutableListOf<String>()
        val matcher = Regex("""(/[^ ]*(?:\\ [^ ]*)*)""").findAll(raw)
        matcher.forEach { parts += it.value.replace("\\ ", " ") }
        return parts.ifEmpty { listOf(raw.trim()) }
    }
}
