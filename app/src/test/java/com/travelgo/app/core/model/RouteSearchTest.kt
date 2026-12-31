package com.travelgo.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSearchTest {
    @Test
    fun sortsCodesNaturally() {
        val expected = listOf("04", "60-1", "60-7", "101", "D2", "D3", "D4")
        assertEquals(expected, expected.reversed().sortedWith(::naturalCompare))
        assertEquals(0, naturalCompare("04", "4"))
    }

    @Test
    fun normalizesAndMatchesWordPrefixes() {
        assertEquals("ben thanh duong", normalizeQuery(" BẾN   Thành\tĐường "))
        assertEquals("cho lon 01", normalizeQuery(" Chợ  Lớn 01 "))
        assertTrue(matchesWordPrefix(normalizeQuery("Chợ Bến Thành"), "ben tha"))
        assertFalse(matchesWordPrefix("ben thanh", "hanh"))
    }
}
