package com.pvelo.shared.ui.util

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble() / 1024.0
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    val rounded = if (value >= 10) value.toInt().toString() else ((value * 10).toInt() / 10.0).toString()
    return "$rounded ${units[unitIndex]}"
}
