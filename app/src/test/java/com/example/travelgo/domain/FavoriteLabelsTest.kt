package com.example.travelgo.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteLabelsTest {
    private fun place(
        id: Long,
        name: String,
        label: String? = null,
        group: String? = null,
        lat: Double = 10.7769,
        lng: Double = 106.7009,
        createdAt: Long = id
    ) = FavoritePlace(
        id = id,
        name = name,
        label = label,
        group = group,
        lat = lat,
        lng = lng,
        createdAt = createdAt
    )

    @Test
    fun reassignsHomeLabelWithoutDuplicatingRecord() {
        val initial = listOf(
            place(1, "Chung cư A", label = HOME_LABEL),
            place(2, "Căn hộ B", label = null),
            place(3, "Văn phòng", label = WORK_LABEL)
        )

        val updated = assignReservedLabel(initial, placeId = 2, label = HOME_LABEL)

        assertEquals(3, updated.size)
        assertNull(updated.first { it.id == 1L }.label)
        assertEquals(HOME_LABEL, updated.first { it.id == 2L }.label)
        assertEquals(WORK_LABEL, updated.first { it.id == 3L }.label)
    }

    @Test
    fun assigningSameReservedLabelToItselfIsNoOp() {
        val initial = listOf(
            place(1, "Nhà cũ", label = HOME_LABEL),
            place(2, "Công ty", label = WORK_LABEL)
        )

        val updated = assignReservedLabel(initial, placeId = 1, label = "  nhà ")

        assertEquals(initial, updated)
    }

    @Test
    fun allowsDuplicateCustomLabelsAndPreservesUnaccentedNha() {
        val initial = listOf(
            place(1, "Quán A", label = "Cà phê"),
            place(2, "Quán B", label = null),
            place(3, "Nhà thật", label = HOME_LABEL)
        )

        val afterCoffee = assignReservedLabel(initial, placeId = 2, label = "Cà phê")
        assertEquals(listOf("Cà phê", "Cà phê", HOME_LABEL), afterCoffee.map { it.label })

        val afterUnaccented = assignReservedLabel(afterCoffee, placeId = 2, label = "nha")
        assertEquals("nha", afterUnaccented.first { it.id == 2L }.label)
        assertEquals(HOME_LABEL, afterUnaccented.first { it.id == 3L }.label)
    }

    @Test
    fun normalizesLowercaseReservedLabelsWithExtraSpaces() {
        assertEquals(HOME_LABEL, normalizeFavoriteLabel("  nhà  "))
        assertEquals(HOME_LABEL, normalizeFavoriteLabel("NHÀ"))
        assertEquals(WORK_LABEL, normalizeFavoriteLabel("nơi   làm   việc"))
        assertEquals("nha", normalizeFavoriteLabel("nha"))
        assertNull(normalizeFavoriteLabel("   "))
        assertNull(normalizeFavoriteLabel(null))
    }

    @Test
    fun commutePairDisappearsWhenHomePlaceIsDeleted() {
        val places = listOf(
            place(1, "Nhà tôi", label = HOME_LABEL),
            place(2, "Văn phòng", label = WORK_LABEL)
        )

        val pair = commutePair(places)
        assertNotNull(pair)
        assertEquals(1L, pair!!.first.id)
        assertEquals(2L, pair.second.id)

        val afterDeleteHome = places.filterNot { it.id == 1L }
        assertNull(commutePair(afterDeleteHome))
    }

    @Test
    fun resolveFavoriteNameFallsBackToDefaultOrCoordinates() {
        assertEquals("Nhà riêng", resolveFavoriteName("  Nhà   riêng ", "Bến Thành"))
        assertEquals("Bến Thành", resolveFavoriteName("   ", "Bến Thành"))
        assertEquals("10.77690, 106.70090", resolveFavoriteName("", "", 10.7769, 106.7009))
    }

    @Test
    fun groupsPlacesInReservedThenAlphabeticalThenOtherOrder() {
        val places = listOf(
            place(1, "Không nhãn", label = null, group = null),
            place(2, "Phòng gym", label = "Thể thao"),
            place(3, "Quán quen", label = "Ăn uống"),
            place(4, "Công ty", label = WORK_LABEL),
            place(5, "Nhà", label = HOME_LABEL),
            place(6, "Hồ bơi", label = "Cần đến", group = "Cuối tuần")
        )

        val grouped = groupFavoritePlaces(places)
        assertEquals(
            listOf(HOME_LABEL, WORK_LABEL, "Ăn uống", "Cuối tuần", "Thể thao", OTHER_GROUP),
            grouped.map { it.title }
        )
    }

    @Test
    fun findReservedLabelConflictIgnoresSelfAndCustomLabels() {
        val places = listOf(
            place(1, "Nhà cũ", label = HOME_LABEL),
            place(2, "Quán", label = "Cà phê")
        )

        assertEquals(1L, findReservedLabelConflict(places, "nhà")?.id)
        assertNull(findReservedLabelConflict(places, "nhà", excludePlaceId = 1L))
        assertNull(findReservedLabelConflict(places, "Cà phê"))
    }

    @Test
    fun coordinatesOutsideHcmcRemainValidWhenSaved() {
        val hanoi = place(1, "Hồ Hoàn Kiếm", lat = 21.0285, lng = 105.8542)
        val result = assignReservedLabel(listOf(hanoi), placeId = 1L, label = HOME_LABEL)
        assertEquals(21.0285, result.first().lat, 1e-6)
        assertEquals(105.8542, result.first().lng, 1e-6)
        assertTrue(isReservedFavoriteLabel(result.first().label))
    }
}
