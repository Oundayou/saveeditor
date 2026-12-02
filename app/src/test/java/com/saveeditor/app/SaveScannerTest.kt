package com.saveeditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveScannerTest {
    private class FakeFs(val tree: Map<String, List<FileEntry>>) : RemoteFs {
        var calls = 0
        override fun list(path: String): List<FileEntry> {
            calls++
            return tree[path] ?: throw java.io.IOException("tidak ada")
        }
        override fun read(path: String): ByteArray = ByteArray(0)
        override fun write(path: String, bytes: ByteArray) {}
    }

    private val base = "/storage/emulated/0/Android/data/com.game"

    @Test
    fun scoreRanksSaveLikeNamesAndDropsJunk() {
        assertTrue(SaveScanner.score("savegame.json", base) > SaveScanner.score("config.json", base))
        assertEquals(0, SaveScanner.score("crash_report.json", base))
        assertEquals(0, SaveScanner.score(".hidden.json", base))
        assertEquals(0, SaveScanner.score("texture.png", base))
        // Tanpa ekstensi tapi di folder Saves
        assertTrue(SaveScanner.score("slot1", "$base/files/Saves") >= 1)
        assertEquals(0, SaveScanner.score("slot1.saveeditor.tmp", base))
    }

    @Test
    fun scanFindsNestedSavesAndSkipsCacheDirs() {
        val fs = FakeFs(
            mapOf(
                base to listOf(FileEntry("files", true), FileEntry("cache", true)),
                "$base/files" to listOf(FileEntry("Saves", true), FileEntry("AT.json", false)),
                "$base/files/Saves" to listOf(FileEntry("slot1", false), FileEntry("player.dat", false)),
                "$base/cache" to listOf(FileEntry("save_tmp.json", false))
            )
        )
        val hits = SaveScanner.scanPackage(fs, Route.SHIZUKU, "com.game")
        val paths = hits.map { it.path }
        assertTrue(paths.contains("$base/files/Saves/player.dat"))
        assertTrue(paths.contains("$base/files/Saves/slot1"))
        assertTrue(paths.contains("$base/files/AT.json"))
        assertTrue(paths.none { it.contains("/cache/") })
        // Skor tertinggi di urutan pertama
        assertEquals("$base/files/Saves/player.dat", hits.first().path)
    }

    @Test
    fun rootRouteAlsoLooksInInternalData() {
        val fs = FakeFs(
            mapOf("/data/data/com.game" to listOf(FileEntry("shared_prefs", true)),
                "/data/data/com.game/shared_prefs" to listOf(FileEntry("com.game.v2.playerprefs.xml", false)))
        )
        val hits = SaveScanner.scanPackage(fs, Route.ROOT, "com.game")
        assertEquals(1, hits.size)
        assertEquals("/data/data/com.game/shared_prefs/com.game.v2.playerprefs.xml", hits[0].path)
    }

    @Test
    fun missingFolderAndBudgetAreSafe() {
        val empty = FakeFs(emptyMap())
        assertTrue(SaveScanner.scanPackage(empty, Route.SHIZUKU, "com.none").isEmpty())

        val tree = mutableMapOf<String, List<FileEntry>>()
        tree[base] = (1..50).map { FileEntry("d$it", true) }
        for (i in 1..50) tree["$base/d$i"] = listOf(FileEntry("save$i.json", false))
        val fs = FakeFs(tree)
        SaveScanner.scanPackage(fs, Route.SHIZUKU, "com.game", maxCalls = 10)
        assertEquals(10, fs.calls)
    }
}
