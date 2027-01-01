package com.travelgo.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class DomainExtensionsTest {

    @Test
    fun compactFormattingAndDirectionLabelsMatchSpec() {
        assertEquals("6.000đ", formatFare(6000))
        assertEquals("15.000đ", formatFare(15000))
        assertEquals("0 m", formatDistance(0.0))
        assertEquals("450 m", formatDistance(450.0))
        assertEquals("1,3 km", formatDistance(1260.0))
        assertEquals("10,4 km", formatDistance(10_400.0))
        assertEquals("Tìm địa chỉ cần kết nối mạng", GeocodeErrorKind.Network.toUserMessage())
        assertEquals("Cần kết nối mạng để tìm thêm địa chỉ.", GeocodeErrorKind.Network.toInlineHintMessage())
        assertEquals(
            "Dịch vụ tìm địa chỉ tạm bận, thử lại sau ít giây.",
            GeocodeErrorKind.Timeout.toInlineHintMessage()
        )
        assertEquals(
            "Máy chủ chưa có bản phát hành hoặc đang gặp lỗi.",
            DataUpdateFailureReason.SERVER_ERROR.toUserMessage()
        )

        assertEquals("12 phút", formatHeadway(Headway(12, 12)))
        assertEquals("6 - 12 phút", formatHeadway(Headway(6, 12)))
        assertEquals("12 phút/chuyến", formatHeadwayPerTrip(Headway(12, 12)))
        assertEquals("6-12 phút/chuyến", formatHeadwayPerTrip(Headway(6, 12)))

        assertEquals("05:00 - 20:30", formatHours(OperatingHours(300, 1230)))

        assertEquals("Chiều đi", directionTabLabel(0))
        assertEquals("Chiều về", directionTabLabel(1))
        assertEquals("Chiều 3", directionTabLabel(2))

        val millis = Instant.parse("2026-12-16T08:30:00Z").toEpochMilli()
        assertEquals("15:30 · 16/12/2026", formatVietnamDateTime(millis, ZoneId.of("Asia/Ho_Chi_Minh")))
    }

    @Test
    fun searchHistoryPairKeyDeduplicatesIdenticalEndpointsAndDistinguishesReversed() {
        val a = PlacePoint("Bến Thành", 10.77201, 106.69802, PlaceSource.Address)
        val aSame = PlacePoint("  bến thành ", 10.77204, 106.69801, PlaceSource.Station)
        val b = PlacePoint("ĐH Quốc Gia", 10.87001, 106.80302, PlaceSource.Address)

        assertEquals(buildSearchHistoryPairKey(a, b), buildSearchHistoryPairKey(aSame, b))
        assertNotEquals(buildSearchHistoryPairKey(a, b), buildSearchHistoryPairKey(b, a))
    }
}
