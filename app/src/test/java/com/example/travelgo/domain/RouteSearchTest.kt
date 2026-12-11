package com.example.travelgo.domain

import org.junit.Assert.*
import org.junit.Test

class RouteSearchTest {
    @Test fun sortsCodesNaturally() {
        val expected = listOf("04", "60-1", "60-7", "101", "D2", "D3", "D4", "DL01", "DL02")
        assertEquals(expected, expected.reversed().sortedWith(::naturalCompare))
        assertEquals(0, naturalCompare("04", "4"))
    }

    @Test fun normalizesAndMatchesWordPrefixes() {
        assertEquals("ben thanh duong", normalizeQuery(" BẾN   Thành\tĐường "))
        assertEquals("water bus 01", normalizeQuery(" Water  Bus 01 "))
        assertTrue(matchesWordPrefix(normalizeQuery("Chợ Bến Thành"), "ben tha"))
        assertFalse(matchesWordPrefix("ben thanh", "hanh"))
    }
}
