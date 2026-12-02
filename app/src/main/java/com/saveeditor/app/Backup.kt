package com.saveeditor.app

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupItem(val file: File, val label: String, val isOriginal: Boolean) {
    val detail: String
        get() = formatSize(file.length())
}

object Backups {
    private const val KEEP = 20

    private fun dirFor(context: Context, target: SaveTarget): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(target.key.toByteArray())
        val id = digest.take(8).joinToString("") { "%02x".format(it) }
        val dir = File(context.filesDir, "backups/" + id)
        dir.mkdirs()
        return dir
    }

    // Dipanggil sebelum menyimpan. Melempar exception kalau gagal,
    // supaya pemanggil membatalkan penyimpanan.
    fun backupBeforeSave(context: Context, target: SaveTarget) {
        val dir = dirFor(context, target)
        val current = target.read()

        val original = File(dir, "original.bak")
        if (!original.exists()) {
            original.writeBytes(current)
        }

        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir, stamp + ".bak").writeBytes(current)
        File(dir, "name.txt").writeText(target.name)

        dir.listFiles()
            ?.filter { it.name.endsWith(".bak") && it.name != "original.bak" }
            ?.sortedByDescending { it.name }
            ?.drop(KEEP)
            ?.forEach { it.delete() }
    }

    fun list(context: Context, target: SaveTarget): List<BackupItem> {
        val dir = dirFor(context, target)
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
