package com.saveeditor.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupItem(val file: File, val label: String, val isOriginal: Boolean) {
    val detail: String
        get() = (file.length() / 1024).toString() + " KB"
}

object Backups {
    private const val KEEP = 20

    private fun dirFor(context: Context, uri: Uri): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
        val id = digest.take(8).joinToString("") { "%02x".format(it) }
        val dir = File(context.filesDir, "backups/" + id)
        dir.mkdirs()
        return dir
    }

    fun displayName(context: Context, uri: Uri): String {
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

    fun readBytes(context: Context, uri: Uri): ByteArray {
        return context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
    }

    fun writeBytes(context: Context, uri: Uri, bytes: ByteArray) {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
    }

    // Dipanggil sebelum menyimpan. Melempar exception kalau gagal,
    // supaya pemanggil membatalkan penyimpanan.
    fun backupBeforeSave(context: Context, uri: Uri) {
        val dir = dirFor(context, uri)
        val current = readBytes(context, uri)

        val original = File(dir, "original.bak")
        if (!original.exists()) {
            original.writeBytes(current)
        }

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir, stamp + ".bak").writeBytes(current)
        File(dir, "name.txt").writeText(displayName(context, uri))

        dir.listFiles()
            ?.filter { it.name.endsWith(".bak") && it.name != "original.bak" }
            ?.sortedByDescending { it.name }
            ?.drop(KEEP)
            ?.forEach { it.delete() }
    }

    fun list(context: Context, uri: Uri): List<BackupItem> {
        val dir = dirFor(context, uri)
        val all = dir.listFiles()?.filter { it.name.endsWith(".bak") } ?: return emptyList()
        val result = mutableListOf<BackupItem>()

        val original = all.firstOrNull { it.name == "original.bak" }
        if (original != null) {
            result.add(BackupItem(original, "Save asli", true))
        }
        all.filter { it.name != "original.bak" }
            .sortedByDescending { it.name }
            .forEach { f ->
                result.add(BackupItem(f, pretty(f.name.removeSuffix(".bak")), false))
            }
        return result
    }

    private fun pretty(stamp: String): String {
        if (stamp.length != 15) return stamp
        return stamp.substring(0, 4) + "-" + stamp.substring(4, 6) + "-" + stamp.substring(6, 8) +
            " " + stamp.substring(9, 11) + ":" + stamp.substring(11, 13) + ":" + stamp.substring(13, 15)
    }
}
