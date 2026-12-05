package com.saveeditor.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncTest {
    private fun root(text: String): Any = parseRoot(text)

    @Test
    fun intSaveIdIsBumpedAndStaysInt() {
        val r = root("""{"player":{"gold":5},"saveId":17}""")
        val res = CloudSync.bump(r, "saveId")
        assertTrue(res is CloudSync.Bump.Ok)
        assertEquals(17L, (res as CloudSync.Bump.Ok).before)
        assertEquals(18L, res.after)
        assertTrue(res.isInt)
        assertEquals(18, (lookup(r, "saveId") as Lookup.Found).value)

        val back = parseRoot(dump(r)) as JSONObject
        assertEquals(18, back.getInt("saveId"))
    }

    @Test
    fun longSaveIdStaysLong() {
        val r = root("""{"saveId":9999999999}""")
        val res = CloudSync.bump(r, "saveId") as CloudSync.Bump.Ok
        assertFalse(res.isInt)
        assertEquals(10000000000L, res.after)
        assertTrue((lookup(r, "saveId") as Lookup.Found).value is Long)
    }

    @Test
    fun nestedSaveIdIsBumped() {
        val r = root("""{"meta":{"cloud":{"saveId":3}}}""")
        val res = CloudSync.bump(r, "meta.cloud.saveId") as CloudSync.Bump.Ok
        assertEquals(4L, res.after)
        assertEquals(Lookup.Found(4), lookup(r, "meta.cloud.saveId"))
    }

    @Test
    fun missingSaveIdIsNotCreated() {
        val r = root("""{"player":{"gold":5}}""")
        assertEquals(CloudSync.Bump.Missing("saveId"), CloudSync.bump(r, "saveId"))
        assertEquals(Lookup.Missing, lookup(r, "saveId"))
    }

    @Test
    fun nonIntegerIsRejectedAndUnchanged() {
        val r = root("""{"saveId":"17"}""")
        assertTrue(CloudSync.bump(r, "saveId") is CloudSync.Bump.WrongType)
        assertEquals(Lookup.Found("17"), lookup(r, "saveId"))
    }

    @Test
    fun intOverflowIsRejectedNotWrapped() {
        val r = root("""{"saveId":2147483647}""")
        assertTrue(CloudSync.bump(r, "saveId") is CloudSync.Bump.Overflow)
        assertEquals(Lookup.Found(Int.MAX_VALUE), lookup(r, "saveId"))
    }

    @Test
    fun longOverflowIsRejected() {
        val r = root("""{"saveId":9223372036854775807}""")
        assertTrue(CloudSync.bump(r, "saveId") is CloudSync.Bump.Overflow)
    }

    @Test
    fun revertRestoresOldValueForRetry() {
        val r = root("""{"saveId":17}""")
        val res = CloudSync.bump(r, "saveId")
        CloudSync.revert(r, res)
        assertEquals(Lookup.Found(17), lookup(r, "saveId"))
    }

    @Test
    fun messageNamesTheChange() {
        val r = root("""{"saveId":17}""")
        assertEquals("saveId 17 → 18.", CloudSync.message(CloudSync.bump(r, "saveId")))
    }
}
