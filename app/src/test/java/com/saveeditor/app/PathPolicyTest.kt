package com.saveeditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PathPolicyTest {
    @Test
    fun normalizeFixesCommonInput() {
        assertEquals("/storage/emulated/0/Android/data", PathPolicy.normalize("/sdcard/Android/data/"))
        assertEquals("/data/data", PathPolicy.normalize(" data//data "))
        assertEquals("/", PathPolicy.normalize(""))
        assertEquals("/", PathPolicy.normalize("/"))
    }

    @Test
    fun androidDataNeedsShizukuFromApi30() {
        val p = "/storage/emulated/0/Android/data/com.chucklefish.stardewvalley/files"
        assertEquals(Route.SHIZUKU, PathPolicy.needs(p, 34))
        assertEquals(Route.SHIZUKU, PathPolicy.needs(p, 30))
        assertEquals(Route.NORMAL, PathPolicy.needs(p, 29))
        assertEquals(Route.SHIZUKU, PathPolicy.needs("/sdcard/Android/obb", 33))
    }

    @Test
    fun internalDataNeedsRoot() {
        assertEquals(Route.ROOT, PathPolicy.needs("/data/data/com.game/files", 34))
        assertEquals(Route.ROOT, PathPolicy.needs("/data/user/0/com.game", 29))
        assertEquals(Route.ROOT, PathPolicy.needs("/data", 34))
    }

    @Test
    fun otherPathsNeedNothingSpecial() {
        assertEquals(Route.NORMAL, PathPolicy.needs("/storage/emulated/0/Download", 34))
        assertEquals(Route.NORMAL, PathPolicy.needs("/storage/emulated/0/Android", 34))
        // Mirip tapi bukan Android/data
        assertEquals(Route.NORMAL, PathPolicy.needs("/storage/emulated/0/Android/dataX", 34))
    }

    @Test
    fun hintOnlyWhenRouteIsTooWeak() {
        assertNotNull(PathPolicy.hint("/data/data/x", Route.SHIZUKU, 34))
        assertNotNull(PathPolicy.hint("/storage/emulated/0/Android/data", Route.NORMAL, 34))
        assertNull(PathPolicy.hint("/data/data/x", Route.ROOT, 34))
        assertNull(PathPolicy.hint("/storage/emulated/0/Android/data", Route.ROOT, 34))
        assertNull(PathPolicy.hint("/storage/emulated/0/Download", Route.NORMAL, 34))
    }

    @Test
    fun parentAndJoin() {
        assertEquals("/data", PathPolicy.parent("/data/data"))
        assertEquals("/", PathPolicy.parent("/data"))
        assertNull(PathPolicy.parent("/"))
        assertEquals("/data/data", PathPolicy.join("/data", "data"))
        assertEquals("/a", PathPolicy.join("/", "a"))
    }

    @Test
    fun parseLsSortsFoldersFirstAndKeepsSpaces() {
        val out = "zeta.txt\nfiles/\nAlpha file.json\r\ncache/\n\n"
        val list = PathPolicy.parseLs(out)
        assertEquals(
            listOf(
                FileEntry("cache", true),
                FileEntry("files", true),
                FileEntry("Alpha file.json", false),
                FileEntry("zeta.txt", false)
            ),
            list
        )
    }

    @Test
    fun shQuoteEscapesSingleQuotes() {
        assertEquals("'abc'", PathPolicy.shQuote("abc"))
        assertEquals("'it'\\''s'", PathPolicy.shQuote("it's"))
        assertEquals("'a b; rm -rf /'", PathPolicy.shQuote("a b; rm -rf /"))
    }
}
