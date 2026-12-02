package com.saveeditor.app

import java.util.Locale

// File kecil ditampilkan dalam byte, supaya cadangan 80 byte tidak terlihat "0 KB".
fun formatSize(bytes: Long): String = when {
    bytes < 1024L -> bytes.toString() + " B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
