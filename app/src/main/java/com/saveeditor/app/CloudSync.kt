package com.saveeditor.app

// Aturan sinkronisasi cloud (T3).
//
// Sebagian game menyimpan nomor urut save (save ID). Saat cloud dan file lokal
// berbeda, game memakai nomor yang lebih tinggi. Jadi setelah isi save diedit,
// nomornya dinaikkan satu supaya save lokal menang atas cloud.
//
// Aturan yang dijaga di sini:
// - Hanya field yang SUDAH ADA yang dinaikkan. Tidak pernah membuat field baru.
// - Tipe angka dipertahankan (Int tetap Int, Long tetap Long).
// - Kalau sudah di batas maksimum, simpan dibatalkan, bukan dibalik jadi angka kecil.
object CloudSync {
    const val DEFAULT_SAVE_ID_PATH = "saveId"

    sealed class Bump {
        // before/after selalu disimpan sebagai Long untuk pesan; isInt menentukan
        // tipe saat nilai dikembalikan ke JSON.
        data class Ok(
            val path: String,
            val before: Long,
            val after: Long,
            val isInt: Boolean
        ) : Bump()

        data class Missing(val path: String) : Bump()
        data class WrongType(val path: String, val value: Any?) : Bump()
        data class Overflow(val path: String, val value: Long) : Bump()
    }

    fun bump(root: Any?, path: String): Bump {
        val found = lookup(root, path)
        if (found !is Lookup.Found) return Bump.Missing(path)

        return when (val v = found.value) {
            is Int -> {
                if (v == Int.MAX_VALUE) {
                    Bump.Overflow(path, v.toLong())
                } else {
                    val after = v + 1
                    if (!assign(root, path, after)) Bump.Missing(path)
                    else Bump.Ok(path, v.toLong(), after.toLong(), true)
                }
            }
            is Long -> {
                if (v == Long.MAX_VALUE) {
                    Bump.Overflow(path, v)
                } else {
                    val after = v + 1
                    if (!assign(root, path, after)) Bump.Missing(path)
                    else Bump.Ok(path, v, after, false)
                }
            }
            else -> Bump.WrongType(path, v)
        }
    }

    // Mengembalikan nilai lama kalau penulisan file gagal, supaya percobaan
    // simpan berikutnya tidak menaikkan nomor dua kali.
    fun revert(root: Any?, result: Bump) {
        if (result !is Bump.Ok) return
        val old: Any = if (result.isInt) result.before.toInt() else result.before
        assign(root, result.path, old)
    }

    fun message(result: Bump): String = when (result) {
        is Bump.Ok -> "saveId " + result.before + " → " + result.after + "."
        is Bump.Missing -> "saveId tidak ditemukan, jadi tidak dinaikkan."
        is Bump.WrongType -> "saveId bukan bilangan bulat, jadi tidak dinaikkan."
        is Bump.Overflow -> "saveId sudah di nilai maksimum, jadi tidak dinaikkan."
    }
}
