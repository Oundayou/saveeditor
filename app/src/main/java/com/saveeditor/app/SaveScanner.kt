package com.saveeditor.app

data class ScanHit(val pkg: String, val path: String, val score: Int) {
    val name: String get() = path.substringAfterLast('/')
    val folder: String get() = PathPolicy.parent(path) ?: "/"
}

// Mencari file yang mirip save di folder data sebuah game. Hanya menebak dari nama,
// jadi hasilnya petunjuk untuk ditinjau, bukan kepastian.
object SaveScanner {
    private val SAVE_EXT = setOf(
        "json", "xml", "sav", "save", "dat", "db", "sqlite", "sqlite3",
        "bin", "bak", "plist", "puz", "es3", "ini", "bytes"
    )
    private val KEYWORDS = listOf(
        "save", "slot", "profile", "player", "progress", "savegame",
        "inventory", "playerprefs", "userdata", "gamedata", "stats"
    )
    private val JUNK = listOf(
        "log", "crash", "report", "analytics", "telemetry", "tracking", "adjust",
        "firebase", "google", "facebook", "appsflyer", "metadata", "manifest"
    )
    private val SKIP_DIRS = setOf(
        "cache", "code_cache", "app_webview", "webview", "lib", "oat", "il2cpp",
        "no_backup", "app_textures", "app_dex"
    )

    fun score(name: String, parentPath: String): Int {
        val lower = name.lowercase()
        if (lower.startsWith(".") || lower.endsWith(".tmp") || lower.endsWith(".saveeditor.tmp")) return 0
        if (JUNK.any { lower.contains(it) }) return 0
        val ext = if (lower.contains('.')) lower.substringAfterLast('.') else ""
        var s = 0
        if (ext in SAVE_EXT) s += 1
        if (KEYWORDS.any { lower.contains(it) }) s += 2
        // File di dalam folder bernama save, walau tanpa ekstensi (mis. Saves/slot1).
        if (parentPath.lowercase().split('/').any { it.contains("save") }) s += 2
        // Ekstensi tidak dikenal dan tidak ada petunjuk lain: bukan kandidat.
        return s
    }

    // Folder yang layak dilihat untuk satu paket, sesuai jalur.
    fun roots(route: Route, pkg: String): List<String> = when (route) {
        Route.ROOT -> listOf("/data/data/$pkg", "${PathPolicy.SHARED_ROOT}/Android/data/$pkg")
        else -> listOf("${PathPolicy.SHARED_ROOT}/Android/data/$pkg")
    }

    fun scanPackage(
        fs: RemoteFs,
        route: Route,
        pkg: String,
        maxDepth: Int = 4,
        maxCalls: Int = 60,
        maxHits: Int = 30
    ): List<ScanHit> {
        val out = mutableListOf<ScanHit>()
        val budget = intArrayOf(maxCalls)
        for (r in roots(route, pkg)) {
            walk(fs, pkg, r, 0, maxDepth, budget, out)
        }
        return out.sortedWith(compareByDescending<ScanHit> { it.score }.thenBy { it.path })
            .take(maxHits)
    }

    private fun walk(
        fs: RemoteFs,
        pkg: String,
        dir: String,
        depth: Int,
        maxDepth: Int,
        budget: IntArray,
        out: MutableList<ScanHit>
    ) {
        if (budget[0] <= 0) return
        budget[0]--
        val entries = try {
            fs.list(dir)
        } catch (e: Exception) {
            return
        }
        for (e in entries) {
            val full = PathPolicy.join(dir, e.name)
            if (e.isDir) {
                if (depth < maxDepth && e.name.lowercase() !in SKIP_DIRS) {
                    walk(fs, pkg, full, depth + 1, maxDepth, budget, out)
                }
            } else {
                val s = score(e.name, dir)
                if (s >= 1) out.add(ScanHit(pkg, full, s))
            }
        }
    }
}
