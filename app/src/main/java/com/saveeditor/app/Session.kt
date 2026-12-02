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
    var uri by mutableStateOf<Uri?>(null)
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
        uri = null
        root = null
        version++
    }

    fun open(u: Uri): Boolean {
        return try {
            val text = String(Backups.readBytes(context, u), Charsets.UTF_8).trim()
            root = parseRoot(text)
            uri = u
            version++
            true
        } catch (e: JSONException) {
            status = "Ini bukan file JSON. File ini mungkin terenkripsi atau memakai format lain."
            false
        } catch (e: Exception) {
            status = "Gagal membuka: " + e.javaClass.simpleName
            false
        }
    }

    fun save(): Boolean {
        val u = uri ?: return false
        val backedUp = try {
            Backups.backupBeforeSave(context, u)
            true
        } catch (e: Exception) {
            false
        }
        if (!backedUp) {
            status = "Cadangan gagal, simpan dibatalkan."
            return false
        }
        return try {
            Backups.writeBytes(context, u, dump(root).toByteArray(Charsets.UTF_8))
            status = "Tersimpan. Cadangan dibuat."
            true
        } catch (e: Exception) {
            status = "Gagal menyimpan: " + e.javaClass.simpleName
            false
        }
    }

    fun backups(): List<BackupItem> {
        val u = uri ?: return emptyList()
        return Backups.list(context, u)
    }

    fun restore(item: BackupItem): Boolean {
        val u = uri ?: return false
        return try {
            Backups.backupBeforeSave(context, u)
            Backups.writeBytes(context, u, item.file.readBytes())
            if (open(u)) {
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
