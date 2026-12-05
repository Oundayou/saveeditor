package com.saveeditor.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

// Nomor versi format profil. Dikunci di T2 karena profil akan dibagikan di T8.
// Perubahan format harus menaikkan angka ini dan tetap bisa membaca versi lama.
// v2 (T3): menambah `saveIdPath` untuk aturan sinkron cloud. Profil v1 tetap dibaca.
// v3 (T3): menambah `codec` + `sqlite` untuk save berbentuk SQLite berisi JSON.
const val PROFILE_FORMAT_VERSION = 3

enum class FieldType {
    INT, LONG, DOUBLE, STRING, BOOL;

    companion object {
        fun from(text: String): FieldType? = when (text.lowercase()) {
            "int" -> INT
            "long" -> LONG
            "double" -> DOUBLE
            "string" -> STRING
            "bool" -> BOOL
            else -> null
        }
    }
}

data class FieldSpec(
    val label: String,
    val path: String,
    val type: FieldType,
    val min: Double?,
    val max: Double?
)

data class UnlockItem(val label: String, val path: String)

data class UnlockGroup(val label: String, val items: List<UnlockItem>)

enum class SaveCodec {
    JSON, SQLITE_JSON;

    companion object {
        fun from(text: String): SaveCodec? = when (text.lowercase()) {
            "json" -> JSON
            "sqlite-json" -> SQLITE_JSON
            else -> null
        }
    }
}

// Save berbentuk database SQLite dengan satu baris berisi JSON.
// Nama tabel/kolom divalidasi sebagai pengenal biasa supaya tidak bisa dipakai
// menyisipkan SQL dari profil yang diunduh (T8).
data class SqliteSpec(
    val table: String,
    val keyColumn: String,
    val valueColumn: String,
    val keyLike: String
)

data class GameProfile(
    val formatVersion: Int,
    val profileVersion: Int,
    val id: String,
    val name: String,
    val gameVersion: String,
    val tested: Boolean,
    val accountLinked: Boolean,
    // Path field nomor urut save. Null berarti aturan cloud tidak dipakai.
    val saveIdPath: String?,
    // JSON = file teks biasa. SQLITE_JSON = database SQLite berisi JSON.
    val codec: SaveCodec,
    val sqlite: SqliteSpec?,
    val fileName: String,
    val fields: List<FieldSpec>,
    val groups: List<UnlockGroup>
)

sealed class ProfileResult {
    data class Ok(val profile: GameProfile) : ProfileResult()
    data class Rejected(val source: String, val reason: String) : ProfileResult()
}

private class ProfileException(message: String) : Exception(message)

object ProfileParser {
    private val ID_REGEX = Regex("^[a-z0-9._-]+$")
    private val SQL_IDENT = Regex("^[A-Za-z_][A-Za-z0-9_]*$")

    fun parse(text: String, source: String): ProfileResult {
        return try {
            ProfileResult.Ok(build(JSONObject(text)))
        } catch (e: ProfileException) {
            ProfileResult.Rejected(source, e.message ?: "Profil tidak valid.")
        } catch (e: JSONException) {
            ProfileResult.Rejected(source, "Struktur profil rusak: " + (e.message ?: ""))
        }
    }

    private fun checkPath(path: String, where: String) {
        if (path.isEmpty() || path.split(".").any { it.isEmpty() }) {
            throw ProfileException("Path tidak valid di " + where + ": '" + path + "'.")
        }
    }

    private fun sqlIdent(o: JSONObject, key: String, fallback: String): String {
        val v = o.optString(key, fallback).trim().ifEmpty { fallback }
        if (!SQL_IDENT.matches(v)) {
            throw ProfileException("sqlite." + key + " tidak valid: '" + v + "'.")
        }
        return v
    }

    private fun parseSqlite(o: JSONObject?): SqliteSpec {
        if (o == null) {
            throw ProfileException("codec sqlite-json butuh objek \"sqlite\".")
        }
        val keyLike = o.optString("keyLike", "%userdata").trim()
        if (keyLike.isEmpty()) throw ProfileException("sqlite.keyLike kosong.")
        return SqliteSpec(
            table = sqlIdent(o, "table", "data"),
            keyColumn = sqlIdent(o, "keyColumn", "key"),
            valueColumn = sqlIdent(o, "valueColumn", "value"),
            keyLike = keyLike
        )
    }

    private fun build(o: JSONObject): GameProfile {
        val formatVersion = o.optInt("formatVersion", -1)
        if (formatVersion < 1) {
            throw ProfileException("formatVersion tidak ada.")
        }
        if (formatVersion > PROFILE_FORMAT_VERSION) {
            throw ProfileException(
                "Profil memakai format v" + formatVersion +
                    ", apk ini hanya mengerti sampai v" + PROFILE_FORMAT_VERSION +
                    ". Perbarui apk."
            )
        }

        val id = o.optString("id", "").trim()
        if (!ID_REGEX.matches(id)) {
            throw ProfileException("id harus huruf kecil, angka, titik, minus atau garis bawah.")
        }
        val name = o.optString("name", "").trim()
        if (name.isEmpty()) {
            throw ProfileException("name kosong.")
        }

        val usedPaths = mutableSetOf<String>()

        val fields = mutableListOf<FieldSpec>()
        val fieldArray = o.optJSONArray("fields") ?: JSONArray()
        for (i in 0 until fieldArray.length()) {
            val f = fieldArray.getJSONObject(i)
            val label = f.optString("label", "").trim()
            val path = f.optString("path", "").trim()
            val typeText = f.optString("type", "")
            if (label.isEmpty()) throw ProfileException("fields[" + i + "] tidak punya label.")
            checkPath(path, "fields[" + i + "]")
            val type = FieldType.from(typeText)
                ?: throw ProfileException("Tipe tidak dikenal di fields[" + i + "]: '" + typeText + "'.")
            val min = if (f.has("min")) f.getDouble("min") else null
            val max = if (f.has("max")) f.getDouble("max") else null
            if (min != null && max != null && min > max) {
                throw ProfileException("min lebih besar dari max di fields[" + i + "].")
            }
            if (!usedPaths.add(path)) {
                throw ProfileException("Path dipakai dua kali: " + path)
            }
            fields.add(FieldSpec(label, path, type, min, max))
        }

        val groups = mutableListOf<UnlockGroup>()
        val groupArray = o.optJSONArray("groups") ?: JSONArray()
        for (gi in 0 until groupArray.length()) {
            val g = groupArray.getJSONObject(gi)
            val gLabel = g.optString("label", "").trim()
            if (gLabel.isEmpty()) throw ProfileException("groups[" + gi + "] tidak punya label.")
            val itemArray = g.optJSONArray("items") ?: JSONArray()
            if (itemArray.length() == 0) {
                throw ProfileException("groups[" + gi + "] tidak punya item.")
            }
            val items = mutableListOf<UnlockItem>()
            for (ii in 0 until itemArray.length()) {
                val entry = itemArray.getJSONObject(ii)
                val iLabel = entry.optString("label", "").trim()
                val iPath = entry.optString("path", "").trim()
                if (iLabel.isEmpty()) throw ProfileException("Item tanpa label di groups[" + gi + "].")
                checkPath(iPath, "groups[" + gi + "]")
                if (!usedPaths.add(iPath)) {
                    throw ProfileException("Path dipakai dua kali: " + iPath)
                }
                items.add(UnlockItem(iLabel, iPath))
            }
            groups.add(UnlockGroup(gLabel, items))
        }

        if (fields.isEmpty() && groups.isEmpty()) {
            throw ProfileException("Profil tidak punya field atau group.")
        }

        // v1 tidak punya kunci ini; string kosong dianggap "tidak dipakai".
        val saveIdPath = o.optString("saveIdPath", "").trim().ifEmpty { null }
        if (saveIdPath != null) {
            checkPath(saveIdPath, "saveIdPath")
        }

        val codecText = o.optString("codec", "json").trim().ifEmpty { "json" }
        val codec = SaveCodec.from(codecText)
            ?: throw ProfileException("codec tidak dikenal: '" + codecText + "'.")
        val sqlite = if (codec == SaveCodec.SQLITE_JSON) parseSqlite(o.optJSONObject("sqlite")) else null

        return GameProfile(
            formatVersion = formatVersion,
            profileVersion = o.optInt("profileVersion", 1),
            id = id,
            name = name,
            gameVersion = o.optString("gameVersion", ""),
            tested = o.optBoolean("tested", false),
            accountLinked = o.optBoolean("accountLinked", false),
            saveIdPath = saveIdPath,
            codec = codec,
            sqlite = sqlite,
            fileName = o.optString("fileName", ""),
            fields = fields,
            groups = groups
        )
    }
}

data class Catalog(
    val profiles: List<GameProfile>,
    val rejected: List<ProfileResult.Rejected>
)

object ProfileCatalog {
    const val DIR = "profiles"

    // Murni, tanpa Context, supaya bisa dites. Game tanpa profil yang valid
    // tidak masuk ke daftar sama sekali.
    fun fromTexts(items: List<Pair<String, String>>): Catalog {
        val ok = mutableListOf<GameProfile>()
        val rejected = mutableListOf<ProfileResult.Rejected>()
        for ((source, text) in items) {
            when (val r = ProfileParser.parse(text, source)) {
                is ProfileResult.Ok -> {
                    if (ok.any { it.id == r.profile.id }) {
                        rejected.add(ProfileResult.Rejected(source, "id sudah dipakai profil lain: " + r.profile.id))
                    } else {
                        ok.add(r.profile)
                    }
                }
                is ProfileResult.Rejected -> rejected.add(r)
            }
        }
        return Catalog(ok.sortedBy { it.name.lowercase() }, rejected)
    }

    fun load(context: Context): Catalog {
        val names = try {
            context.assets.list(DIR)?.filter { it.endsWith(".json") }?.sorted() ?: emptyList()
        } catch (e: IOException) {
            emptyList()
        }
        val texts = mutableListOf<Pair<String, String>>()
        val failed = mutableListOf<ProfileResult.Rejected>()
        for (n in names) {
            try {
                val text = context.assets.open(DIR + "/" + n).use { String(it.readBytes(), Charsets.UTF_8) }
                texts.add(n to text)
            } catch (e: IOException) {
                failed.add(ProfileResult.Rejected(n, "Gagal dibaca."))
            }
        }
        val catalog = fromTexts(texts)
        return Catalog(catalog.profiles, catalog.rejected + failed)
    }
}
