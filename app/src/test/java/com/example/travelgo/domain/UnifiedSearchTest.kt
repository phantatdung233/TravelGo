package com.example.travelgo.domain

import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.DatasetCounts
import com.example.travelgo.domain.model.DatasetManifest
import com.example.travelgo.domain.model.FareStatus
import com.example.travelgo.domain.model.Headway
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.OperatingHours
import com.example.travelgo.domain.model.Route
import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.RouteGroup
import com.example.travelgo.domain.model.ShapeSegment
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.model.StopVisit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UnifiedSearchTest {

    private val realData: BaselineData by lazy {
        runBlocking {
            val repo = AssetDataRepository { name ->
                File("src/main/assets/baseline", name).readBytes()
            }
            repo.loadBaseline()
        }
    }

    private fun sampleFavorites() = listOf(
        FavoritePlace(1L, "Nhà tôi", HOME_LABEL, null, 10.77, 106.69, 1L),
        FavoritePlace(2L, "Công ty ABC", WORK_LABEL, null, 10.78, 106.70, 2L),
        FavoritePlace(3L, "Cà phê Bến Thành", "Hẹn gặp", null, 10.772, 106.698, 3L)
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
        assertEquals("ben thanh duong", results.normalizedQuery)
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
        val index = SearchIndex.from(data = realData, favorites = emptyList())

        val results = index.search("ben thanh")

        assertTrue("Expected routes matching 'ben thanh'", results.routes.isNotEmpty())
        assertTrue(
            "Expected routes to include 01 and 152 (NFD normalized)",
            results.routes.map { it.routeNo }.containsAll(listOf("01", "152"))
        )
        assertTrue(
            "Expected routes to include Bến Thành in name or endpoints",
            results.routes.all {
                normalizeQuery(it.name).contains("ben thanh") ||
                    normalizeQuery(it.endpoints).contains("ben thanh")
            }
        )
        // Trong bộ dữ liệu nền thật (ADR-0004), trạm đầu Bến Thành được đặt tên "Bến xe buýt Sài Gòn"
        // nên không có stop nào mang chuỗi "ben thanh" trong tên hoặc địa chỉ.
        assertTrue("Expected no stops literally containing 'ben thanh' in baseline assets", results.stops.isEmpty())
        assertTrue("Expected empty favorites group", results.favorites.isEmpty())
    }

    @Test
    fun realAssetsChoLonReturnsRoutesAndStopsInOrder() {
        val index = SearchIndex.from(data = realData, favorites = emptyList())

        val results = index.search("cho lon")

        assertTrue("Expected routes matching 'cho lon'", results.routes.isNotEmpty())
        assertTrue("Expected stops matching 'cho lon'", results.stops.isNotEmpty())
        assertTrue("Expected empty favorites group", results.favorites.isEmpty())
        val combined = results.allResults
        val firstStop = combined.indexOfFirst { it is SearchResult.StopResult }
        val lastRoute = combined.indexOfLast { it is SearchResult.RouteResult }
        assertTrue("Routes must appear before stops", lastRoute < firstStop)
    }

    @Test
    fun realAssetsQuery60ReturnsRoute60AndBranches() {
        val index = SearchIndex.from(data = realData, favorites = emptyList())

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
    fun groupsRoutesStopsFavoritesAndOmitsEmptyGroups() {
        val index = SearchIndex.from(data = realData, favorites = sampleFavorites())

        val allThree = index.search("cho lon")
        assertTrue(allThree.routes.isNotEmpty())
        assertTrue(allThree.stops.isNotEmpty())
        assertTrue(allThree.favorites.isEmpty())

        val withFav = SearchIndex.from(
            data = realData,
            favorites = sampleFavorites() + FavoritePlace(4L, "Quán Chợ Lớn", null, null, 10.75, 106.65, 4L)
        ).search("cho lon")
        assertTrue(withFav.routes.isNotEmpty())
        assertTrue(withFav.stops.isNotEmpty())
        assertEquals(listOf(4L), withFav.favorites.map { it.placeId })

        val favOnly = index.search("cong ty abc")
        assertTrue(favOnly.routes.isEmpty())
        assertTrue(favOnly.stops.isEmpty())
        assertEquals(listOf(2L), favOnly.favorites.map { it.placeId })
    }

    @Test
    fun matchesFavoriteByLabelWithoutDiacritics() {
        val index = SearchIndex.from(data = realData, favorites = sampleFavorites())

        val homeResults = index.search("nha")
        assertTrue(homeResults.favorites.any { it.placeId == 1L })

        val workResults = index.search("noi lam")
        assertTrue(workResults.favorites.any { it.placeId == 2L })
    }

    @Test
    fun telexIncompleteQueryDoesNotMatchVietnameseStopOrRoute() {
        val index = SearchIndex.from(data = realData, favorites = sampleFavorites())

        val results = index.search("ben1 thanh")
        assertTrue(results.routes.isEmpty())
        assertTrue(results.stops.isEmpty())
        assertTrue(results.favorites.isEmpty())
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
    fun syntheticDataMatchesWordPrefixAndMarksSpecialRoutes() {
        val stopA = Stop(1, "Bến Thành", "Quận 1", LatLng(10.77, 106.69), "ben thanh quan 1")
        val stopB = Stop(2, "Chợ Lớn", "Quận 5", LatLng(10.75, 106.65), "cho lon quan 5")
        val dir = RouteDirection(
            id = "R1:0",
            routeId = 1,
            direction = 0,
            name = "Bến Thành → Chợ Lớn",
            visits = listOf(
                StopVisit(1, 1, ShapeSegment(emptyList(), 0.0), false, null),
                StopVisit(2, 2, ShapeSegment(emptyList(), 0.0), false, null)
            )
        )
        val route = Route(
            id = 1,
            routeNo = "DL01",
            name = "Tuyến du lịch Bến Thành",
            type = "Du lịch",
            group = RouteGroup.SPECIAL,
            operator = "Test",
            fare = FareStatus.FareMissing,
            headway = Headway.Minutes(10, 15),
            operatingHours = OperatingHours.Minutes(300, 1200),
            timeOfTrip = "30",
            totalTrip = "20",
            timetableIn = "",
            timetableOut = "",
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
        assertTrue(results.routes.single().special)
        assertEquals(listOf(2), results.stops.map { it.stationId })
    }
}
