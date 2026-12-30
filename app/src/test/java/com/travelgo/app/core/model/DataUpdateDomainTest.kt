package com.travelgo.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class DataUpdateDomainTest {
    @Test
    fun parsesStrictSemVerAndRejectsMalformedOrOverflow() {
        assertEquals(SemVer(1, 0, 0), SemVer.parseOrNull("1.0.0"))
        assertEquals(SemVer(2, 10, 3), SemVer.parseOrNull(" 2.10.3 "))
        assertNull(SemVer.parseOrNull("v1.0.0"))
        assertNull(SemVer.parseOrNull("1.0"))
        assertNull(SemVer.parseOrNull("01.0.0"))
        assertNull(SemVer.parseOrNull("1.0.0-beta"))
        assertNull(SemVer.parseOrNull("999999999999999999.0.0"))
    }

    @Test
    fun comparesSemVerVersionsCorrectly() {
        assertTrue(isNewerSemVer("1.0.1", "1.0.0"))
        assertTrue(isNewerSemVer("1.1.0", "1.0.9"))
        assertTrue(isNewerSemVer("2.0.0", "1.9.9"))
        assertFalse(isNewerSemVer("1.0.0", "1.0.0"))
        assertFalse(isNewerSemVer("0.9.9", "1.0.0"))
        assertFalse(isNewerSemVer("bad-version", "1.0.0"))
        assertFalse(isNewerSemVer("1.0.1", "bad-version"))
    }

    @Test
    fun throttlesAutoCheckToOncePerDay() {
        val base = 1_700_000_000_000L
        assertTrue(shouldRunAutoCheck(null, base))
        assertFalse(shouldRunAutoCheck(base, base + AUTO_CHECK_INTERVAL_MILLIS - 1L))
        assertTrue(shouldRunAutoCheck(base, base + AUTO_CHECK_INTERVAL_MILLIS))
        assertTrue(shouldRunAutoCheck(base, base - 10_000L))
    }

    @Test
    fun formatsShortSha256AndSummaryHash() {
        assertEquals(
            "abcdef012345",
            formatShortSha256("  ABCDEF0123456789abcdef0123456789abcdef0123456789abcdef0123456789  ")
        )
        assertNull(computeManifestSummarySha256(emptyMap()))
        val hashA = computeManifestSummarySha256(
            mapOf(
                "routes.json" to DatasetFile(10, "aaa"),
                "stops.json" to DatasetFile(20, "bbb")
            )
        )
        val hashB = computeManifestSummarySha256(
            mapOf(
                "stops.json" to DatasetFile(20, "bbb"),
                "routes.json" to DatasetFile(10, "aaa")
            )
        )
        assertNotNull(hashA)
        assertEquals(64, hashA!!.length)
        assertEquals(hashA, hashB)
    }

    @Test
    fun formatsActiveDataSourceLabels() {
        assertEquals("Chưa đồng bộ dữ liệu", formatActiveDataSourceLabel(ActiveDataSource.NotSynced))
        val appliedAt = Instant.parse("2026-12-16T08:30:00Z").toEpochMilli()
        assertEquals(
            "Đã đồng bộ (16/12/2026)",
            formatActiveDataSourceLabel(
                ActiveDataSource.Remote("1.0.1", appliedAt),
                ZoneOffset.UTC
            )
        )
    }

    @Test
    fun normalizesAndValidatesServerBaseUrls() {
        assertEquals(
            "http://10.0.2.2:3001",
            normalizeServerBaseUrl("  http://10.0.2.2:3001/  ", allowCleartext = true)
        )
        assertEquals(
            "https://api.travelgo.app",
            normalizeServerBaseUrl("https://api.travelgo.app///", allowCleartext = false)
        )
        assertNull(normalizeServerBaseUrl("http://10.0.2.2:3001", allowCleartext = false))
        assertNull(normalizeServerBaseUrl("ftp://api.travelgo.app", allowCleartext = true))
        assertNull(normalizeServerBaseUrl("http://", allowCleartext = true))
        assertNull(normalizeServerBaseUrl("   ", allowCleartext = true))
        assertNull(normalizeServerBaseUrl("https://api.travelgo.app?x=1", allowCleartext = false))
    }

    @Test
    fun baselineNotSyncedExceptionHasDefaultVietnameseMessage() {
        val ex = BaselineNotSyncedException()
        assertTrue(ex.message!!.contains("xe buýt"))
    }
}
