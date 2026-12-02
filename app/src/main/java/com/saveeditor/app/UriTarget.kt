package com.saveeditor.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

// File yang dipilih lewat file picker biasa (SAF).
class UriTarget(private val context: Context, val uri: Uri) : SaveTarget {
    // Sama dengan kunci lama (uri), jadi cadangan dari versi sebelumnya tetap ditemukan.
    override val key: String = uri.toString()

    override val name: String
        get() {
            try {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c ->
                        if (c.moveToFirst()) {
                            return c.getString(0) ?: "file"
                        }
                    }
            } catch (_: Exception) {
            }
            return "file"
        }

    override fun read(): ByteArray =
        context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    override fun write(bytes: ByteArray) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
    }
}
