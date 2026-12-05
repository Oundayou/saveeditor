package com.saveeditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private fun valid(id: String = "g1", name: String = "Game Satu") = """
        {"formatVersion":2,"id":"$id","name":"$name","tested":true,
         "accountLinked":true,"saveIdPath":"saveId",
         "fields":[{"label":"Gold","path":"player.gold","type":"int","min":0,"max":100}],
         "groups":[{"label":"Hero","items":[{"label":"H1","path":"heroes.0.unlocked"}]}]}
    """.trimIndent()

    private fun reason(text: String): String {
        val r = ProfileParser.parse(text, "x.json")
        assertTrue("harusnya ditolak: " + r, r is ProfileResult.Rejected)
        return (r as ProfileResult.Rejected).reason
    }

    @Test
    fun validProfileIsAccepted() {
        val r = ProfileParser.parse(valid(), "g1.json")
        assertTrue(r is ProfileResult.Ok)
        val p = (r as ProfileResult.Ok).profile
        assertEquals("g1", p.id)
        assertEquals(1, p.fields.size)
        assertEquals(FieldType.INT, p.fields[0].type)
        assertEquals(1, p.groups[0].items.size)
        assertEquals("saveId", p.saveIdPath)
        assertEquals(SaveCodec.JSON, p.codec)
        assertTrue(p.accountLinked)
        assertTrue(p.tested)
    }

    private fun sqliteProfile() = """
        {"formatVersion":3,"id":"dftd","name":"DFTD","tested":false,
         "accountLinked":true,"saveIdPath":"saveId","codec":"sqlite-json",
         "sqlite":{"table":"data","keyColumn":"key","valueColumn":"value","keyLike":"%userdata"},
         "fields":[{"label":"Diamond","path":"itemInfo.itemDatas.1.count","type":"int"}]}
    """.trimIndent()

    @Test
    fun sqliteJsonProfileIsAccepted() {
        val r = ProfileParser.parse(sqliteProfile(), "dftd.json")
        assertTrue(r is ProfileResult.Ok)
        val p = (r as ProfileResult.Ok).profile
        assertEquals(SaveCodec.SQLITE_JSON, p.codec)
        assertEquals("data", p.sqlite?.table)
        assertEquals("%userdata", p.sqlite?.keyLike)
    }

    @Test
    fun sqliteIdentifierCannotInjectSql() {
        reason(sqliteProfile().replace("\"table\":\"data\"", "\"table\":\"data;drop\""))
    }

    @Test
    fun sqliteCodecWithoutSpecIsRejected() {
        reason(sqliteProfile().replace(
            "\"sqlite\":{\"table\":\"data\",\"keyColumn\":\"key\",\"valueColumn\":\"value\",\"keyLike\":\"%userdata\"},",
            ""
        ))
    }

    @Test
    fun oldVersionOneProfileIsStillAccepted() {
        val text = valid()
            .replace("\"formatVersion\":2", "\"formatVersion\":1")
            .replace("\"saveIdPath\":\"saveId\",", "")
        val p = (ProfileParser.parse(text, "lama.json") as ProfileResult.Ok).profile
        assertEquals(null, p.saveIdPath)
    }

    @Test
    fun badSaveIdPathIsRejected() {
        reason(valid().replace("\"saveIdPath\":\"saveId\"", "\"saveIdPath\":\"player..saveId\""))
    }

    @Test
    fun newerFormatVersionIsRejectedWithUpdateHint() {
        val text = valid().replace("\"formatVersion\":2", "\"formatVersion\":4")
        assertTrue(reason(text).contains("Perbarui apk"))
    }

    @Test
    fun missingFormatVersionIsRejected() {
        reason(valid().replace("\"formatVersion\":2,", ""))
    }

    @Test
    fun brokenJsonIsRejectedNotCrashing() {
        reason("{ ini bukan json")
    }

    @Test
    fun unknownTypeIsRejected() {
        reason(valid().replace("\"int\"", "\"banana\""))
    }

    @Test
    fun badIdIsRejected() {
        reason(valid(id = "Game Satu"))
    }

    @Test
    fun minGreaterThanMaxIsRejected() {
        reason(valid().replace("\"min\":0,\"max\":100", "\"min\":10,\"max\":1"))
    }

    @Test
    fun emptyPathSegmentIsRejected() {
        reason(valid().replace("player.gold", "player..gold"))
    }

    @Test
    fun duplicatePathIsRejected() {
        reason(valid().replace("heroes.0.unlocked", "player.gold"))
    }

    @Test
    fun profileWithoutFieldsOrGroupsIsRejected() {
        reason("""{"formatVersion":1,"id":"kosong","name":"Kosong"}""")
    }

    @Test
    fun catalogKeepsOnlyValidProfilesAndSortsByName() {
        val c = ProfileCatalog.fromTexts(
            listOf(
                "b.json" to valid("b", "Bravo"),
                "bad.json" to "{ rusak",
                "a.json" to valid("a", "Alpha")
            )
        )
        assertEquals(listOf("Alpha", "Bravo"), c.profiles.map { it.name })
        assertEquals(1, c.rejected.size)
    }

    @Test
    fun catalogRejectsDuplicateIds() {
        val c = ProfileCatalog.fromTexts(
            listOf("1.json" to valid("sama", "Satu"), "2.json" to valid("sama", "Dua"))
        )
        assertEquals(1, c.profiles.size)
        assertEquals(1, c.rejected.size)
    }

    @Test
    fun emptyCatalogMeansNoGamesListed() {
        val c = ProfileCatalog.fromTexts(emptyList())
        assertTrue(c.profiles.isEmpty())
    }
}
