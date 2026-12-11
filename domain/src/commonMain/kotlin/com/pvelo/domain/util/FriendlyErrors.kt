package com.pvelo.domain.util

object FriendlyErrors {
    fun of(raw: String?): String {
        val message = raw?.trim().orEmpty()
        if (message.isEmpty()) return "Compression failed"
        val lower = message.lowercase()
        return when {
            "ffmpeg not found" in lower ->
                "ffmpeg isn’t installed. Install ffmpeg, then try again."
            "no supported video encoder" in lower ->
                "No usable video encoder found on this system."
            "cancelled" in lower ->
                "Cancelled"
            "unsupported file type" in lower ->
                "This file type isn’t supported yet."
            "permission" in lower || "access denied" in lower || "eacces" in lower ->
                "Permission denied while reading or writing files."
            "no space" in lower || "enospc" in lower ->
                "Not enough disk space for the output."
            "cannot open" in lower || "not found" in lower ->
                "Couldn’t open the input file."
            "corrupt" in lower || "unsupported or corrupt" in lower ->
                "The file looks corrupt or uses an unsupported format."
            else -> message.take(180)
        }
    }
}
