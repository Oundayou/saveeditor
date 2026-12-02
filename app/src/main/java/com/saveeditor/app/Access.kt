package com.saveeditor.app

import java.io.IOException

// Lapisan jalur akses (T5). Isi file ditangani lewat dua antarmuka kecil ini,
// jadi editor dan backup tidak perlu tahu file datang dari picker, Shizuku, atau root.

enum class Route(val label: String, val rank: Int) {
    NORMAL("File picker biasa", 0),
    SHIZUKU("Shizuku", 1),
    ROOT("Root", 2)
}

data class FileEntry(val name: String, val isDir: Boolean)

// Akses ke sistem file lewat jalur berhak lebih tinggi. Semua fungsi boleh melempar IOException.
interface RemoteFs {
    fun list(path: String): List<FileEntry>
    fun read(path: String): ByteArray

    // Menulis dengan aman: salinan sementara, verifikasi isinya, baru menimpa file asli.
    // File asli tidak disentuh kalau salah satu langkah gagal. File harus sudah ada.
    fun write(path: String, bytes: ByteArray)
}

// Satu file save yang sedang dibuka, dari jalur mana pun.
interface SaveTarget {
    // Kunci tetap untuk folder cadangan. Harus stabil antar sesi.
    val key: String
    val name: String
    fun read(): ByteArray
    fun write(bytes: ByteArray)
}

class RemoteTarget(
    val route: Route,
    private val fs: RemoteFs,
    val path: String
) : SaveTarget {
    override val key: String = route.name + ":" + path
    override val name: String = path.substringAfterLast('/')
    override fun read(): ByteArray = fs.read(path)
    override fun write(bytes: ByteArray) = fs.write(path, bytes)
}

fun ioFail(message: String): Nothing = throw IOException(message)

// Logika jalur yang tidak bergantung pada Android, jadi bisa dites di JVM.
object PathPolicy {
    const val SHARED_ROOT = "/storage/emulated/0"
    const val ANDROID_DATA = "$SHARED_ROOT/Android/data"
    const val INTERNAL_DATA = "/data/data"

    // Android 11 (API 30) menutup Android/data dari file picker biasa.
    private const val SCOPED_API = 30

    fun normalize(raw: String): String {
        var p = raw.trim()
        if (p.isEmpty()) return "/"
        if (!p.startsWith("/")) p = "/$p"
        if (p == "/sdcard" || p.startsWith("/sdcard/")) p = SHARED_ROOT + p.removePrefix("/sdcard")
        while (p.contains("//")) p = p.replace("//", "/")
        if (p.length > 1 && p.endsWith("/")) p = p.dropLast(1)
        return p
    }

    // Jalur paling ringan yang masih bisa membaca path ini.
    fun needs(path: String, sdkInt: Int): Route {
        val p = normalize(path)
        if (p == "/data" || p.startsWith("/data/")) return Route.ROOT
        val scoped = Regex("^/storage/emulated/\\d+/Android/(data|obb)(/.*)?$")
        if (scoped.matches(p) && sdkInt >= SCOPED_API) return Route.SHIZUKU
        return Route.NORMAL
    }

    // Pesan untuk pengguna kalau jalur terpilih tidak cukup untuk path ini, atau null kalau cukup.
    fun hint(path: String, chosen: Route, sdkInt: Int): String? {
        val need = needs(path, sdkInt)
        if (need.rank <= chosen.rank) return null
        return "Path ini butuh jalur " + need.label + ". Jalur " + chosen.label + " biasanya tidak bisa membukanya."
    }

    fun parent(path: String): String? {
        val p = normalize(path)
        if (p == "/") return null
        val i = p.lastIndexOf('/')
        return if (i <= 0) "/" else p.substring(0, i)
    }

    fun join(dir: String, name: String): String {
        val d = normalize(dir)
        return if (d == "/") "/$name" else "$d/$name"
    }

    // Keluaran `ls -1Ap`: satu nama per baris, folder berakhiran "/".
    fun parseLs(output: String): List<FileEntry> {
        return output.split('\n')
            .map { it.trimEnd('\r') }
            .filter { it.isNotEmpty() }
            .map { line ->
                if (line.endsWith("/")) FileEntry(line.dropLast(1), true) else FileEntry(line, false)
            }
            .sortedWith(compareBy<FileEntry>({ !it.isDir }, { it.name.lowercase() }))
    }

    // Kutip untuk shell, supaya nama dengan spasi atau tanda kutip tidak memecah perintah.
    fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}
