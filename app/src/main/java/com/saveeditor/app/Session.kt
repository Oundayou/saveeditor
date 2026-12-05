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

    // Isi file saat terakhir dibuka/disimpan. Dipakai untuk tahu apakah ada
    // perubahan sungguhan, supaya save ID hanya naik kalau isinya berubah.
    private var savedSnapshot: String? = null

    // Dipanggil setelah isi root diubah langsung, supaya layar digambar ulang.
    fun bump() {
        version++
    }

    fun clear() {
        target = null
        root = null
        savedSnapshot = null
        version++
    }

    fun open(u: Uri): Boolean = open(UriTarget(context, u))

    fun open(t: SaveTarget): Boolean {
        return try {
            val text = String(t.read(), Charsets.UTF_8).trim()
            root = parseRoot(text)
            target = t
            savedSnapshot = dump(root)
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

    // saveIdPath dari profil. Mode lengkap memakai autoDetectSaveId=true untuk
    // memakai "saveId" tingkat atas kalau ada. Nomor hanya naik kalau isi save
    // benar-benar berubah.
    fun save(saveIdPath: String? = null, autoDetectSaveId: Boolean = false): Boolean {
        val t = target ?: return false
        val before = dump(root)
        val changed = before != savedSnapshot
        val declared = saveIdPath != null
        val idPath = saveIdPath
            ?: if (autoDetectSaveId) CloudSync.DEFAULT_SAVE_ID_PATH else null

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

        var bump: CloudSync.Bump? = null
        var note = ""
        if (changed && idPath != null) {
            when (val r = CloudSync.bump(root, idPath)) {
                is CloudSync.Bump.Ok -> {
                    bump = r
                    note = " " + CloudSync.message(r)
                }
                is CloudSync.Bump.Missing -> {
                    bump = r
                    // Di mode lengkap field ini opsional; jangan berisik.
                    if (declared) note = " " + CloudSync.message(r)
                }
                is CloudSync.Bump.WrongType, is CloudSync.Bump.Overflow -> {
                    bump = r
                    if (declared) {
                        status = CloudSync.message(r) + " Simpan dibatalkan."
                        return false
                    }
                }
            }
        }

        val after = dump(root)
        return try {
            t.write(after.toByteArray(Charsets.UTF_8))
            savedSnapshot = after
            if (bump is CloudSync.Bump.Ok) version++
            status = "Tersimpan. Cadangan dibuat." + note
            true
        } catch (e: Exception) {
            bump?.let { CloudSync.revert(root, it) }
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
