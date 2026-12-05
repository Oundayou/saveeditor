package com.saveeditor.app

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.IOException

// Codec untuk save berbentuk SQLite dengan satu baris berisi JSON.
// Contoh: Dragon Fever TD menyimpan seluruh save di tabel `data`,
// kolom `value`, pada baris yang key-nya berakhiran `userdata`.
//
// File asli tidak pernah diubah di tempat oleh kelas ini. Pemanggil menyerahkan
// byte asli, dan hasilnya adalah byte database baru yang siap ditulis balik.
object SqliteJson {
    fun decode(bytes: ByteArray, spec: SqliteSpec, cacheDir: File): String {
        return withTemp(bytes, cacheDir) { file ->
            val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
            try {
                val sql = "SELECT " + spec.valueColumn + " FROM " + spec.table +
                    " WHERE " + spec.keyColumn + " LIKE ? LIMIT 2"
                db.rawQuery(sql, arrayOf(spec.keyLike)).use { c ->
                    if (!c.moveToFirst()) {
                        throw IOException("Data save tidak ditemukan (" + spec.keyLike + ").")
                    }
                    val value = c.getString(0)
                    if (c.moveToNext()) {
                        throw IOException("Lebih dari satu baris cocok (" + spec.keyLike + ").")
                    }
                    if (value == null) throw IOException("Nilai save kosong.")
                    value
                }
            } finally {
                db.close()
            }
        }
    }

    fun encode(original: ByteArray, json: String, spec: SqliteSpec, cacheDir: File): ByteArray {
        return withTemp(original, cacheDir) { file ->
            val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                val values = ContentValues().apply { put(spec.valueColumn, json) }
                val rows = db.update(
                    spec.table,
                    values,
                    spec.keyColumn + " LIKE ?",
                    arrayOf(spec.keyLike)
                )
                if (rows != 1) {
                    throw IOException("Gagal menulis save (baris cocok: " + rows + ").")
                }
                db.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (!c.moveToFirst() || c.getString(0) != "ok") {
                        throw IOException("Pemeriksaan SQLite gagal; file tidak ditulis.")
                    }
                }
            } finally {
                db.close()
            }
            file.readBytes()
        }
    }

    private fun <T> withTemp(bytes: ByteArray, cacheDir: File, block: (File) -> T): T {
        val file = File.createTempFile("saveeditor-", ".sqlite", cacheDir)
        try {
            file.writeBytes(bytes)
            return block(file)
        } finally {
            file.delete()
            File(file.path + "-journal").delete()
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
        }
    }
}
