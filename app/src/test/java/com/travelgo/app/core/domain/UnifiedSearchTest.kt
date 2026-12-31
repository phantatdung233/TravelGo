package com.travelgo.app.core.domain

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.core.model.naturalCompare
import com.travelgo.app.core.model.normalizeQuery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedSearchTest {

    private val realData: BaselineData by lazy {
        runBlocking {
            AssetDataRepository(::readTestBaselineResource).loadBaseline()
        }
    }

    private fun sampleSavedStops() = listOf(
        Stop(1, "Trạm Nhà Hát Thành Phố", "Quận 1", LatLng(10.77, 106.69), "tram nha hat thanh pho quan 1"),
        Stop(2, "Trạm Công Viên 23/9", "Quận 1", LatLng(10.78, 106.70), "tram cong vien 23 9 quan 1"),
        Stop(3, "Trạm Bến Thành", "Lê Lợi, Quận 1", LatLng(10.772, 106.698), "tram ben thanh le loi quan 1")
    )

    @Test
    fun normalizesQueryOnceAndPassesNormalizedStringToSources() {
        val received = mutableListOf<String>()
        val spySource = object : SearchSource {
            override fun search(normalizedQuery: String): List<SearchResult> {
                received += normalizedQuery
                return listOf(SearchResult.StopResult(10, "Bến Thành", "Quận 1"))
            }
        }
        val index = SearchIndex(listOf(spySource))

        val results = index.search("  BẾN   Thành\tĐường  ")

        assertEquals(listOf("ben thanh duong"), received)
        assertEquals(1, results.stops.size)
    }

    @Test
    fun ignoresQueriesShorterThanTwoCharsAndWhitespaceOnly() {
        var calls = 0
        val spySource = object : SearchSource {
            override fun search(normalizedQuery: String): List<SearchResult> {
                calls++
                return emptyList()
            }
        }
        val index = SearchIndex(listOf(spySource))

        assertTrue(index.search("").isEmpty)
        assertTrue(index.search("   \t ").isEmpty)
        assertTrue(index.search("b").isEmpty)
        assertTrue(index.search(" 6 ").isEmpty)
        assertEquals(0, calls)
    }

    @Test
    fun realAssetsBenThanhReturnsMatchingRoutesAndOmitsEmptyStopGroup() {
        val index = SearchIndex.from(data = realData, savedStops = emptyList())

        val results = index.search("ben thanh")

        assertTrue("Expected routes matching 'ben thanh'", results.routes.isNotEmpty())
        assertTrue(
            "Expected routes to include 01 and 152 (NFD normalized)",
            results.routes.map { it.routeNo }.containsAll(listOf("01", "152"))
        )
        assertTrue("Expected no stops literally containing 'ben thanh' in baseline assets", results.stops.isEmpty())
        assertTrue("Expected empty savedStops group", results.savedStops.isEmpty())
    }

    @Test
    fun realAssetsChoLonReturnsRoutesAndStopsInOrder() {
        val index = SearchIndex.from(data = realData, savedStops = emptyList())

        val results = index.search("cho lon")

        assertTrue("Expected routes matching 'cho lon'", results.routes.isNotEmpty())
        assertTrue("Expected stops matching 'cho lon'", results.stops.isNotEmpty())
        assertTrue("Expected empty savedStops group", results.savedStops.isEmpty())
    }

    @Test
    fun realAssetsQuery60ReturnsRoute60AndBranches() {
        val index = SearchIndex.from(data = realData, savedStops = emptyList())

        val results = index.search("60")
        val routeNumbers = results.routes.map { it.routeNo }

        assertTrue(
            "Expected route 60 or 60-* branches, got $routeNumbers",
            routeNumbers.any { it == "60" || it.startsWith("60-") }
        )
        assertTrue(
            "Expected route 60 branches to include 60-1",
            routeNumbers.any { it.startsWith("60-") }
        )
        val matchingRoute60 = routeNumbers.filter { it == "60" || it.startsWith("60-") }
        assertEquals(matchingRoute60.sortedWith(::naturalCompare), matchingRoute60)
    }

    @Test
    fun groupsRoutesStopsSavedStopsAndOmitsEmptyGroups() {
        val index = SearchIndex.from(data = realData, savedStops = sampleSavedStops())

        val routesAndStops = index.search("cho lon")
        assertTrue(routesAndStops.routes.isNotEmpty())
        assertTrue(routesAndStops.stops.isNotEmpty())
        assertTrue(routesAndStops.savedStops.isEmpty())

        val withSaved = SearchIndex.from(
            data = realData,
            savedStops = sampleSavedStops() + Stop(4, "Bến Chợ Lớn", "Quận 5", LatLng(10.75, 106.65), "ben cho lon quan 5")
        ).search("cho lon")
        assertTrue(withSaved.routes.isNotEmpty())
        assertTrue(withSaved.stops.isNotEmpty())
        assertEquals(listOf(4), withSaved.savedStops.map { it.stationId })

        val savedOnly = index.search("le loi")
        assertEquals(listOf(3), savedOnly.savedStops.map { it.stationId })
    }

    @Test
    fun matchesSavedStopWithoutDiacritics() {
        val index = SearchIndex.from(data = realData, savedStops = sampleSavedStops())

        val results = index.search("nha hat")
        assertTrue(results.savedStops.any { it.stationId == 1 })

        val parkResults = index.search("cong vien")
        assertTrue(parkResults.savedStops.any { it.stationId == 2 })
    }

    @Test
    fun telexIncompleteQueryDoesNotMatchVietnameseStopOrRoute() {
        val index = SearchIndex.from(data = realData, savedStops = sampleSavedStops())

        val results = index.search("ben1 thanh")
        assertTrue(results.routes.isEmpty())
        assertTrue(results.stops.isEmpty())
        assertTrue(results.savedStops.isEmpty())
        assertTrue(results.isEmpty)
    }

    @Test
    fun stopSearchFallsBackToNameAndAddressWhenSearchKeyIsBlank() {
        val stop = Stop(
            id = 99,
            name = "Đầm Sen",
            address = "Hòa Bình, Quận 11",
            location = LatLng(10.768, 106.637),
            searchKey = ""
        )
        val source = StopSearchSource(listOf(stop))
        val results = source.search("dam sen")
        assertEquals(listOf(99), results.filterIsInstance<SearchResult.StopResult>().map { it.stationId })
        assertFalse(source.search("sen").isEmpty())
        assertTrue(source.search("en").isEmpty())
    }

    @Test
    fun syntheticDataMatchesWordPrefix() {
        val stopA = Stop(1, "Bến Thành", "Quận 1", LatLng(10.77, 106.69), "ben thanh quan 1")
        val stopB = Stop(2, "Chợ Lớn", "Quận 5", LatLng(10.75, 106.65), "cho lon quan 5")
        val dir = RouteDirection(
            id = "R1:0",
            routeId = 1,
            direction = 0,
            name = "Bến Thành → Chợ Lớn",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(2, 2, ShapeSegment(listOf(stopA.location, stopB.location), 4000.0))
            )
        )
        val route = Route(
            id = 1,
            routeNo = "01",
            name = "Bến Thành - Chợ Lớn",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R1:0")
        )
        val data = BaselineData(
            manifest = DatasetManifest("1", "now", 0, emptyMap(), DatasetCounts(1, 1, 2, 2)),
            stops = listOf(stopA, stopB),
            directions = listOf(dir),
            routes = listOf(route)
        )

        val index = SearchIndex.from(data)
        val results = index.search("cho lon")
        assertEquals(listOf(1), results.routes.map { it.routeId })
        assertEquals(listOf(2), results.stops.map { it.stationId })
    }

    @Test
    fun ranksExactAndPrefixMatchesAboveLooseSecondaryMatches() {
        val stopExact = Stop(1, "Chợ Lớn", "Quận 5", LatLng(10.75, 106.65), "cho lon quan 5")
        val stopPrefixLong = Stop(2, "Chợ Lớn Cổng Phụ B", "Quận 5", LatLng(10.751, 106.651), "cho lon cong phu b")
        val stopWordInside = Stop(3, "Bến xe Chợ Lớn", "Quận 5", LatLng(10.752, 106.652), "ben xe cho lon")
        val stopAddressOnly = Stop(4, "Trạm Bình Tây", "Gần Chợ Lớn, Quận 6", LatLng(10.753, 106.653), "tram binh tay gan cho lon quan 6")

        val routeEndpointOnly = Route(
            id = 1,
            routeNo = "01",
            name = "Bến Thành - Bình Tây",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R1:0")
        )
        val routeNameWord = Route(
            id = 2,
            routeNo = "05",
            name = "Bến xe Chợ Lớn - Biên Hòa",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R2:0")
        )
        val routeNameStartsWith = Route(
            id = 3,
            routeNo = "10",
            name = "Chợ Lớn - Đại học Quốc gia",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R3:0")
        )
        val routeExactCode = Route(
            id = 4,
            routeNo = "10",
            name = "Tuyến khác",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R4:0")
        )
        val routePrefixCode = Route(
            id = 5,
            routeNo = "102",
            name = "Bến Thành - Nguyễn Văn Linh",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R5:0")
        )
        val routeNameContains10 = Route(
            id = 6,
            routeNo = "02",
            name = "Quận 10 - Bến Thành",
            type = "Phổ thông - Có trợ giá",
            operator = "Test",
            fareVnd = 5000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            directionIds = listOf("R6:0")
        )

        val dir1 = RouteDirection(
            id = "R1:0",
            routeId = 1,
            direction = 0,
            name = "Chiều đi",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0)),
                StopVisit(4, 2, ShapeSegment(listOf(stopExact.location, stopAddressOnly.location), 500.0))
            )
        )
        val data = BaselineData(
            manifest = DatasetManifest("1", "now", 0, emptyMap(), DatasetCounts(6, 1, 4, 2)),
            stops = listOf(stopAddressOnly, stopWordInside, stopPrefixLong, stopExact),
            directions = listOf(dir1),
            routes = listOf(
                routeEndpointOnly,
                routeNameWord,
                routeNameStartsWith,
                routeExactCode,
                routePrefixCode,
                routeNameContains10
            )
        )

        val index = SearchIndex.from(data)
        val choLon = index.search("cho lon")
        assertEquals(
            "Expected stops ranked: exact > startsWith > word-in-name > address-only",
            listOf(1, 2, 3, 4),
            choLon.stops.map { it.stationId }
        )
        assertEquals(
            "Expected routes ranked: name-startsWith > word-in-name > endpoints-only",
            listOf(3, 2, 1),
            choLon.routes.map { it.routeId }
        )

        val query10 = index.search("10")
        assertEquals(
            "Expected exact route code '10' before prefix '102' before name word 'Quận 10'",
            listOf("10", "10", "102", "02"),
            query10.routes.map { it.routeNo }
        )

        val stationIndex = StationIndex(data)
        assertEquals(
            "Expected StationIndex.search to rank stops by closeness too",
            listOf(1, 2, 3, 4),
            stationIndex.search("cho lon").orEmpty().map { it.id }
        )
    }
}
