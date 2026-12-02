package com.saveeditor.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONException

// Menyimpan file save yang sedang terbuka. Dipakai bersama oleh mode mudah dan mode lengkap,
// jadi alur backup-sebelum-simpan hanya ada di satu tempat.
class SaveSession(private val context: Context) {
    var target by mutableStateOf<SaveTarget?>(null)
        private set
    var root by mutableStateOf<Any?>(null)
        private set
    var version by mutableIntStateOf(0)
        private set
    var status by mutableStateOf("Pilih file JSON untuk mulai.")

    // Dipanggil setelah isi root diubah langsung, supaya layar digambar ulang.
    fun bump() {
        version++
    }

    fun clear() {
        target = null
        root = null
        version++
    }

    fun open(u: Uri): Boolean = open(UriTarget(context, u))

    fun open(t: SaveTarget): Boolean {
        return try {
            val text = String(t.read(), Charsets.UTF_8).trim()
            root = parseRoot(text)
            target = t
            version++
            true
        } catch (e: JSONException) {
            status = "Ini bukan file JSON. File ini mungkin terenkripsi atau memakai format lain."
            false
        } catch (e: Exception) {
            status = "Gagal membuka: " + (e.message ?: e.javaClass.simpleName)
            false
        }
    }

    fun save(): Boolean {
        val t = target ?: return false
        val backedUp = try {
            Backups.backupBeforeSave(context, t)
            true
        } catch (e: Exception) {
            false
        }
        if (!backedUp) {
            status = "Cadangan gagal, simpan dibatalkan."
            return false
        }
        return try {
            t.write(dump(root).toByteArray(Charsets.UTF_8))
            status = "Tersimpan. Cadangan dibuat."
            true
        } catch (e: Exception) {
            status = "Gagal menyimpan: " + (e.message ?: e.javaClass.simpleName)
            false
        }
    }

    fun backups(): List<BackupItem> {
        val t = target ?: return emptyList()
        return Backups.list(context, t)
    }

    fun restore(item: BackupItem): Boolean {
        val t = target ?: return false
        return try {
            Backups.backupBeforeSave(context, t)
            t.write(item.file.readBytes())
            if (open(t)) {
                status = "Dikembalikan dari: " + item.label
                true
            } else {
                false
            }
        } catch (e: Exception) {
            status = "Gagal mengembalikan: " + e.javaClass.simpleName
            false
        }
    }
}
