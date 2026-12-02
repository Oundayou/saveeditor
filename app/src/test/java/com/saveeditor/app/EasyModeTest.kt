package com.saveeditor.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EasyModeTest {
    private val profileText = """
        {"formatVersion":1,"id":"g","name":"G","tested":true,
         "fields":[
           {"label":"Gold","path":"player.gold","type":"int","min":0,"max":999999999},
           {"label":"Gems","path":"player.gems","type":"int","min":0,"max":999999},
           {"label":"Nama","path":"player.name","type":"string"}],
         "groups":[{"label":"Hero","items":[
           {"label":"H1","path":"heroes.0.unlocked"},
           {"label":"H2","path":"heroes.1.unlocked"},
           {"label":"H3","path":"heroes.2.unlocked"}]}]}
    """.trimIndent()

    private val saveText = """
        {"player":{"name":"Ayu","gold":1500,"gems":40},
         "heroes":[{"unlocked":true},{"unlocked":false},{"unlocked":false}],
         "saveId":17}
    """.trimIndent()

    private fun profile() = (ProfileParser.parse(profileText, "g.json") as ProfileResult.Ok).profile
    private fun root() = parseRoot(saveText)

    private fun unlocksOf(r: Any?) = mapOf(
        "heroes.0.unlocked" to ((lookup(r, "heroes.0.unlocked") as Lookup.Found).value as Boolean),
        "heroes.1.unlocked" to ((lookup(r, "heroes.1.unlocked") as Lookup.Found).value as Boolean),
        "heroes.2.unlocked" to ((lookup(r, "heroes.2.unlocked") as Lookup.Found).value as Boolean)
    )

    @Test
    fun noChangesGivesEmptyList() {
        val r = root()
        val drafts = mapOf("player.gold" to "1500", "player.gems" to "40", "player.name" to "Ayu")
        val res = buildChanges(profile(), r, drafts, unlocksOf(r))
        assertTrue(res is BuildResult.Ok)
        assertTrue((res as BuildResult.Ok).changes.isEmpty())
    }

    @Test
    fun changedValuesAreAppliedAndSaveIdStaysSame() {
        val r = root()
        val drafts = mapOf("player.gold" to "50000", "player.gems" to "40000", "player.name" to "Ayu")
        val res = buildChanges(profile(), r, drafts, unlocksOf(r)) as BuildResult.Ok
        assertEquals(2, res.changes.size)
        assertTrue(applyChanges(r, res.changes))
        val back = parseRoot(dump(r)) as JSONObject
        assertEquals(50000, back.getJSONObject("player").getInt("gold"))
        assertEquals(40000, back.getJSONObject("player").getInt("gems"))
        assertEquals(17, back.getInt("saveId"))
    }

    @Test
    fun wrongTypeTextIsRejectedAndNothingApplied() {
        val r = root()
        val drafts = mapOf("player.gold" to "banyak", "player.gems" to "41")
        val res = buildChanges(profile(), r, drafts, unlocksOf(r))
        assertTrue(res is BuildResult.Errors)
        assertTrue((res as BuildResult.Errors).byPath.containsKey("player.gold"))
        assertEquals(Lookup.Found(40), lookup(r, "player.gems"))
    }

    @Test
    fun decimalIsRejectedForIntField() {
        val res = buildChanges(profile(), root(), mapOf("player.gold" to "12.5"), emptyMap())
        assertTrue(res is BuildResult.Errors)
    }

    @Test
    fun overflowOfInt32IsRejected() {
        val res = buildChanges(profile(), root(), mapOf("player.gold" to "99999999999"), emptyMap())
        assertTrue(res is BuildResult.Errors)
    }

    @Test
    fun valueAboveMaxAndBelowMinAreRejected() {
        val hi = buildChanges(profile(), root(), mapOf("player.gems" to "1000000"), emptyMap())
        val lo = buildChanges(profile(), root(), mapOf("player.gems" to "-1"), emptyMap())
        assertTrue(hi is BuildResult.Errors)
        assertTrue(lo is BuildResult.Errors)
    }

    @Test
    fun unlockAllOnlyChangesLockedHeroes() {
        val r = root()
        val all = unlocksOf(r).mapValues { true }
        val res = buildChanges(profile(), r, emptyMap(), all) as BuildResult.Ok
        assertEquals(setOf("heroes.1.unlocked", "heroes.2.unlocked"), res.changes.map { it.path }.toSet())
        applyChanges(r, res.changes)
        assertEquals(Lookup.Found(true), lookup(r, "heroes.2.unlocked"))
    }

    @Test
    fun missingFieldsAreSkippedNotCreated() {
        val r = parseRoot("""{"player":{"gold":5},"saveId":1}""")
        assertEquals(1, countPresent(profile(), r))
        assertEquals(6, countTotal(profile()))
        val res = buildChanges(profile(), r, mapOf("player.gems" to "10"), mapOf("heroes.0.unlocked" to true))
        assertTrue((res as BuildResult.Ok).changes.isEmpty())
    }

    @Test
    fun wrongTypeInFileIsReportedAndNotEdited() {
        val r = parseRoot("""{"player":{"gold":"1500"},"saveId":1}""")
        assertTrue(inspect(r, "player.gold", FieldType.INT) is Presence.WrongType)
        val res = buildChanges(profile(), r, mapOf("player.gold" to "9"), emptyMap()) as BuildResult.Ok
        assertTrue(res.changes.isEmpty())
    }

    @Test
    fun unrelatedFileMatchesNothing() {
        val r = parseRoot("""{"foo":1}""")
        assertEquals(0, countPresent(profile(), r))
        assertFalse(countPresent(profile(), root()) == 0)
    }
}
