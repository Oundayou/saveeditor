package com.saveeditor.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTreeTest {
    private val sample = """
        {"player":{"name":"Ayu","gold":1500,"gems":40},
         "heroes":[{"unlocked":true},{"unlocked":false}],
         "saveId":17}
    """.trimIndent()

    @Test
    fun lookupFindsNestedAndArrayPaths() {
        val root = parseRoot(sample)
        assertEquals(Lookup.Found(1500), lookup(root, "player.gold"))
        assertEquals(Lookup.Found(false), lookup(root, "heroes.1.unlocked"))
        assertEquals(Lookup.Missing, lookup(root, "player.silver"))
        assertEquals(Lookup.Missing, lookup(root, "heroes.5.unlocked"))
        assertEquals(Lookup.Missing, lookup(root, "player.gold.x"))
    }

    @Test
    fun assignChangesOnlyExistingFields() {
        val root = parseRoot(sample)
        assertTrue(assign(root, "player.gold", 999))
        assertTrue(assign(root, "heroes.1.unlocked", true))
        assertFalse(assign(root, "player.silver", 1))
        assertFalse(assign(root, "heroes.9.unlocked", true))
        assertEquals(Lookup.Found(999), lookup(root, "player.gold"))
        assertEquals(Lookup.Found(true), lookup(root, "heroes.1.unlocked"))
        assertEquals(Lookup.Missing, lookup(root, "player.silver"))
    }

    @Test
    fun saveRoundTripNeverTouchesSaveId() {
        val root = parseRoot(sample)
        val reparsed = parseRoot(dump(root)) as JSONObject
        assertEquals(17, reparsed.getInt("saveId"))
        assertEquals(1500, reparsed.getJSONObject("player").getInt("gold"))
    }

    @Test
    fun editingGoldDoesNotChangeSaveId() {
        val root = parseRoot(sample)
        assign(root, "player.gold", 50000)
        val reparsed = parseRoot(dump(root)) as JSONObject
        assertEquals(17, reparsed.getInt("saveId"))
        assertEquals(50000, reparsed.getJSONObject("player").getInt("gold"))
    }

    @Test
    fun collectListsEveryLeaf() {
        val out = mutableListOf<Leaf>()
        collect(parseRoot(sample), emptyList(), out)
        assertEquals(6, out.size)
    }

    @Test
    fun formatSizeShowsBytesForSmallFiles() {
        assertEquals("0 B", formatSize(0))
        assertEquals("80 B", formatSize(80))
        assertEquals("1.0 KB", formatSize(1024))
        assertEquals("48.0 KB", formatSize(48 * 1024L))
        assertEquals("2.0 MB", formatSize(2 * 1024L * 1024L))
    }
}
