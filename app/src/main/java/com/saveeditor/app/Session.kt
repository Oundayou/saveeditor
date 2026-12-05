package com.saveeditor.app

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONException
import java.io.IOException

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
    private var codec: SaveCodec = SaveCodec.JSON
    private var sqliteSpec: SqliteSpec? = null

    // Spesifikasi SQLite dari semua profil yang dimuat. Dipakai saat file dibuka
    // lewat penjelajah root/Shizuku, di mana profil tidak dipilih lebih dulu.
    var sqliteSpecs: List<SqliteSpec> = emptyList()

    // Dipanggil setelah isi root diubah langsung, supaya layar digambar ulang.
    fun bump() {
        version++
    }

    fun clear() {
        target = null
        root = null
        savedSnapshot = null
        codec = SaveCodec.JSON
        sqliteSpec = null
        version++
    }

    fun open(
        u: Uri,
        codec: SaveCodec = SaveCodec.JSON,
        sqlite: SqliteSpec? = null
    ): Boolean = open(UriTarget(context, u), codec, sqlite)

    fun open(
        t: SaveTarget,
        codec: SaveCodec = SaveCodec.JSON,
        sqlite: SqliteSpec? = null
    ): Boolean {
        var wasSqlite = codec == SaveCodec.SQLITE_JSON
        return try {
            val bytes = t.read()
            wasSqlite = wasSqlite || isSqliteDb(bytes)
            var usedCodec = codec
            var usedSpec = sqlite
            val parsed: Any = when {
                codec == SaveCodec.SQLITE_JSON -> {
                    val spec = sqlite ?: throw IOException("Profil SQLite tidak lengkap.")
                    parseRoot(SqliteJson.decode(bytes, spec, context.cacheDir))
                }
                // Jalur root/Shizuku membuka file tanpa profil. Kenali database
                // SQLite dari header, lalu coba spesifikasi profil yang ada.
                wasSqlite -> {
                    val hit = autoDecode(bytes)
                        ?: throw IOException(
                            "Database SQLite ini tidak cocok dengan profil game mana pun."
                        )
                    usedCodec = SaveCodec.SQLITE_JSON
                    usedSpec = hit.first
                    hit.second
                }
                else -> parseRoot(String(bytes, Charsets.UTF_8).trim())
            }
            root = parsed
            target = t
            this.codec = usedCodec
            this.sqliteSpec = usedSpec
            savedSnapshot = dump(root)
            version++
            true
        } catch (e: JSONException) {
            status = if (wasSqlite) {
                "Isi database bukan JSON yang bisa dibaca."
            } else {
                "Ini bukan file JSON. File ini mungkin terenkripsi atau memakai format lain."
            }
            false
        } catch (e: Exception) {
            status = "Gagal membuka: " + (e.message ?: e.javaClass.simpleName)
            false
        }
    }

    // Coba setiap spesifikasi profil sampai ada yang bisa dibaca sebagai JSON.
    private fun autoDecode(bytes: ByteArray): Pair<SqliteSpec, Any>? {
        for (spec in sqliteSpecs) {
            try {
                val text = SqliteJson.decode(bytes, spec, context.cacheDir)
                return spec to parseRoot(text)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun isSqliteDb(bytes: ByteArray): Boolean {
        if (bytes.size < SQLITE_MAGIC.size) return false
        for (i in SQLITE_MAGIC.indices) {
            if (bytes[i] != SQLITE_MAGIC[i]) return false
        }
        return true
    }

    private companion object {
        val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.ISO_8859_1)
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
            val bytes = if (codec == SaveCodec.SQLITE_JSON) {
                val spec = sqliteSpec ?: throw IOException("Profil SQLite tidak lengkap.")
                SqliteJson.encode(t.read(), after, spec, context.cacheDir)
            } else {
                after.toByteArray(Charsets.UTF_8)
            }
            t.write(bytes)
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
            if (open(t, codec, sqliteSpec)) {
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
