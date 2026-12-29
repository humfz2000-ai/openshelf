package io.github.wingedpanther.openshelf

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingsTest {
    @Test
    fun asksOnlyAfterTimeAwayAndOnce() {
        assertFalse(askDue(openedAt = 0, now = AWAY_MS - 1, voted = false, asked = false))
        assertTrue(askDue(openedAt = 0, now = AWAY_MS, voted = false, asked = false))
        assertFalse(askDue(openedAt = 0, now = AWAY_MS * 10, voted = true, asked = false))
        assertFalse(askDue(openedAt = 0, now = AWAY_MS * 10, voted = false, asked = true))
    }

    @Test
    fun brandNames() {
        assertEquals("Sony", brandName("sony"))
        assertEquals("TCL", brandName("tcl"))
        assertEquals("NVIDIA", brandName("nvidia"))
        assertEquals("onn", brandName("onn"))
        assertEquals("Xiaomi Box", brandName("xiaomi box"))
    }

    @Test
    fun voteBodyHasOnlyTheListedFields() {
        val o = JSONObject(voteBody("yuliskov/smarttube", "0123456789abcdef0123456789abcdef", true, "Sony", "BRAVIA_VU31", 34))
        assertEquals(setOf("app", "install", "works", "brand", "model", "sdk"), o.keys().asSequence().toSet())
        assertEquals(true, o.getBoolean("works"))
        assertEquals(34, o.getInt("sdk"))
    }

    @Test
    fun catalogWorksAndRatingsAddress() {
        val base = JSONObject(javaClass.getResource("/catalog.json")!!.readText()).getJSONArray("apps").getJSONObject(0)
        val withWorks = JSONObject(base.toString()).put("works", JSONObject().put("yes", 14).put("no", 2).put("brands", JSONArray(listOf("sony", "tcl"))))
        val w = Catalog.parse(withWorks).works!!
        assertEquals(Works(14, 2, listOf("sony", "tcl")), w)
        assertNull(Catalog.parse(JSONObject(base.toString()).put("works", JSONObject().put("yes", 0).put("no", 0))).works)
        assertNull(Catalog.parse(base).works)
    }
}
