package com.travelgo.app.feature.map.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.core.designsystem.map.LocalTabActive
import com.travelgo.app.core.designsystem.map.MapFocusOverlay
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.SimulatedBusTracker
import com.travelgo.app.core.domain.StationIndex
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.ShapeSegment
import com.travelgo.app.core.model.Stop
import com.travelgo.app.core.model.StopVisit
import com.travelgo.app.testutil.FakeLifecycleOwner
import com.travelgo.app.testutil.settleImmediateFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, qualifiers = "w360dp-h800dp", application = Application::class)
class StationEtaScreenTest : StationEtaChecks()

@Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h800dp", application = Application::class)
class StationEtaLargeFontTest : StationEtaChecks()

@RunWith(RobolectricTestRunner::class)
abstract class StationEtaChecks {

    @get:Rule
    val compose = createComposeRule()

    protected data class EtaFixture(
        val stop: Stop,
        val routeWithEta: Route,
        val routeSecond: Route,
        val routeMissingGeometry: Route,
        val index: StationIndex,
        val tracker: SimulatedBusTracker
    )

    protected fun buildEtaFixture(): EtaFixture {
        val stopA = Stop(
            id = 100,
            name = "Bến Thành",
            address = "Lê Lợi, Quận 1",
            location = LatLng(10.7720, 106.6980),
            searchKey = "ben thanh"
        )
        val stopB = Stop(
            id = 101,
            name = "Chợ Lớn",
            address = "Lê Quang Sung, Quận 6",
            location = LatLng(10.7510, 106.6510),
            searchKey = "cho lon"
        )
        val stopC = Stop(
            id = 102,
            name = "Bến xe Miền Tây",
            address = "Kinh Dương Vương, Bình Tân",
            location = LatLng(10.7400, 106.6180),
            searchKey = "ben xe mien tay"
        )

        val route1 = Route(
            id = 1,
            routeNo = "01",
            name = "Bến Thành - Chợ Lớn",
            type = "Phổ thông",
            operator = "Samco",
            fareVnd = 7_000,
            headway = Headway(10, 15),
            operatingHours = OperatingHours(300, 1200),
            timeOfTrip = "30",
            totalTrip = "120",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("1-0")
        )
        val route2 = Route(
            id = 2,
            routeNo = "150",
            name = "Bến xe Chợ Lớn - Ngã ba Tân Vạn",
            type = "Phổ thông",
            operator = "HTX 19/5",
            fareVnd = 15_000,
            headway = Headway(8, 12),
            operatingHours = OperatingHours(300, 1260),
            timeOfTrip = "40",
            totalTrip = "150",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("2-0")
        )
        val routeMissing = Route(
            id = 3,
            routeNo = "99",
            name = "Tuyến thiếu lộ trình",
            type = "Phổ thông",
            operator = "Samco",
            fareVnd = 6_000,
            headway = Headway(15, 20),
            operatingHours = OperatingHours(360, 1140),
            timeOfTrip = "20",
            totalTrip = "60",
            timetableIn = "",
            timetableOut = "",
            directionIds = listOf("3-0")
        )

        val directions = listOf(
            RouteDirection(
                id = "1-0",
                routeId = 1,
                direction = 0,
                name = "Bến Thành → Chợ Lớn",
                visits = listOf(
                    StopVisit(stopId = stopA.id, stationOrder = 1, segment = ShapeSegment(emptyList(), 0.0)),
                    StopVisit(
                        stopId = stopB.id,
                        stationOrder = 2,
                        segment = ShapeSegment(listOf(stopA.location, stopB.location), 5_600.0)
                    )
                )
            ),
            RouteDirection(
                id = "2-0",
                routeId = 2,
                direction = 0,
                name = "Bến Thành → Bến xe Miền Tây",
                visits = listOf(
                    StopVisit(stopId = stopA.id, stationOrder = 1, segment = ShapeSegment(emptyList(), 0.0)),
                    StopVisit(
                        stopId = stopC.id,
                        stationOrder = 2,
                        segment = ShapeSegment(listOf(stopA.location, stopC.location), 9_400.0)
                    )
                )
            ),
            // Single-visit direction: listed by StationIndex, but unsimulatable by SimulatedBusTracker (null ETA)
            RouteDirection(
                id = "3-0",
                routeId = 3,
                direction = 0,
                name = "Bến Thành",
                visits = listOf(
                    StopVisit(stopId = stopA.id, stationOrder = 1, segment = ShapeSegment(emptyList(), 0.0))
                )
            )
        )

        val baseline = BaselineData(
            manifest = DatasetManifest(
                version = "1.0.0",
                releasedAt = "2026-01-01T00:00:00Z",
                sizeBytes = 1024L,
                files = emptyMap(),
                counts = DatasetCounts(routes = 3, directions = 3, stops = 3, stopVisits = 5)
            ),
            stops = listOf(stopA, stopB, stopC),
            directions = directions,
            routes = listOf(route1, route2, routeMissing)
        )

        return EtaFixture(
            stop = stopA,
            routeWithEta = route1,
            routeSecond = route2,
            routeMissingGeometry = routeMissing,
            index = StationIndex(baseline),
            tracker = SimulatedBusTracker.from(baseline)
        )
    }

    protected fun findMillisWithExactSeconds(
        tracker: SimulatedBusTracker,
        stopId: Int,
        routeId: Int,
        targetSeconds: Int
    ): Long {
        for (sec in 0..3_600) {
            val t = sec * 1_000L
            val eta = tracker.nextEtaForStop(stopId = stopId, routeId = routeId, nowMillis = t)
            if (eta != null && eta.secondsUntilArrival == targetSeconds) {
                return t
            }
        }
        error("Could not find timestamp where route $routeId at stop $stopId has ETA == ${targetSeconds}s")
    }

    @Test
    fun focusedStopSheetDisplaysLiveCompactEtaTicksAndFallsBackToFare() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)

        // Find exact boundary timestamp where Route 1 has 60s left ("~1 phút") -> 1s later becomes 59s ("Đang tới")
        val tSixtySec = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 60
        )
        val tDwelling = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 0
        )
        assertNotNull(fixture.tracker.nextEtaForStop(fixture.stop.id, fixture.routeSecond.id, tSixtySec))

        var currentTime = tSixtySec
        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = fixture.stop.location,
                index = fixture.index,
                radius = 500,
                selectedStopId = fixture.stop.id,
                busTracker = fixture.tracker
            )
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides true
            ) {
                TravelGoTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        StationMap(
                            state = state,
                            onOpenSettings = {},
                            onRetryTiles = {},
                            onTileError = {},
                            onStation = {},
                            onRetry = {},
                            nowMillisProvider = { currentTime }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()

        // Route 1 at 60s shows "~1 phút" (replacing fare "7.000đ")
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("~1 phút")
        // Route 3 (missing geometry) falls back cleanly to compact fare "6.000đ"
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeMissingGeometry.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("6.000đ")
        // Zero "Mô phỏng" text anywhere
        assertEquals(
            0,
            compose.onAllNodesWithText("Mô phỏng", substring = true, ignoreCase = true, useUnmergedTree = true)
                .fetchSemanticsNodes().size
        )

        // Advance 1 second: 60s -> 59s -> transitions live to "Đang tới"
        currentTime = tSixtySec + 1_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Đang tới")

        // Advance to dwelling timestamp (0s): still displays "Đang tới"
        currentTime = tDwelling
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Đang tới")

        // When busTracker becomes null, Route 1 falls back cleanly to compact fare "7.000đ"
        compose.runOnUiThread {
            state = state.copy(busTracker = null)
        }
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("7.000đ")
    }

    @Test
    fun focusedStopSheetPausesEtaClockWhenCollapsedTabInactiveOverlayOrSearching() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)

        val tSixtySec = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 60
        )

        var currentTime = tSixtySec
        var providerCalls = 0
        var tabActive by mutableStateOf(true)
        var state by mutableStateOf(
            MapUiState(
                permission = LocationPermissionState.Granted,
                myLocation = fixture.stop.location,
                index = fixture.index,
                radius = 500,
                selectedStopId = fixture.stop.id,
                busTracker = fixture.tracker
            )
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides tabActive
            ) {
                TravelGoTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        StationMap(
                            state = state,
                            onOpenSettings = {},
                            onRetryTiles = {},
                            onTileError = {},
                            onStation = {},
                            onRetry = {},
                            nowMillisProvider = {
                                providerCalls++
                                currentTime
                            }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("~1 phút")

        // 1. Collapse FocusedStopSheet via locate button -> clock must pause
        compose.onNodeWithContentDescription("Về vị trí của tôi").performClick()
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-collapsed-bar").assertIsDisplayed()
        val callsWhileCollapsed = providerCalls

        currentTime = tSixtySec + 1_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "ETA clock must not tick while FocusedStopSheet is collapsed",
            callsWhileCollapsed,
            providerCalls
        )

        // Expand sheet again -> refreshes immediately with updated time ("Đang tới")
        // Advance 400ms (< 1000ms tick interval) so Surface.animateContentSize() completes
        compose.onNodeWithTag("map-stop-collapsed-bar").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400L)
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Đang tới")

        // 2. Switch tab away (LocalTabActive = false) -> clock must pause
        compose.runOnUiThread { tabActive = false }
        compose.settleImmediateFrames()
        val callsWhileTabInactive = providerCalls

        currentTime = tSixtySec
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "ETA clock must not tick while LocalTabActive is false",
            callsWhileTabInactive,
            providerCalls
        )
        // Still showing frozen value until tab becomes active again
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertTextEquals("Đang tới")

        // Return to tab -> refreshes immediately back to "~1 phút"
        compose.runOnUiThread { tabActive = true }
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertTextEquals("~1 phút")

        // 3. Open focus overlay -> ETA clock must pause
        compose.runOnUiThread {
            state = state.copy(
                focusOverlay = MapFocusOverlay(
                    title = "Tuyến 01",
                    subtitle = "Bến Thành - Chợ Lớn"
                )
            )
        }
        compose.settleImmediateFrames()
        val callsWhileOverlayOpen = providerCalls

        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "ETA clock must not tick while focusOverlay is active",
            callsWhileOverlayOpen,
            providerCalls
        )

        // Close focus overlay -> resumes
        compose.runOnUiThread { state = state.copy(focusOverlay = null) }
        compose.settleImmediateFrames()

        // 4. Enter search query (>= 2 chars) -> ETA clock must pause
        compose.onNodeWithTag("map-search-input").performTextReplacement("bến")
        compose.settleImmediateFrames()
        val callsWhileSearching = providerCalls

        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "ETA clock must not tick while searching",
            callsWhileSearching,
            providerCalls
        )
    }

    @Test
    fun stationDetailDisplaysLiveDetailedEtaTicksAndFallsBackToHeadway() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)

        val tSixtySec = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 60
        )
        val tDwelling = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 0
        )

        var currentTime = tSixtySec
        var providerCalls = 0
        var tabActive by mutableStateOf(true)
        var state by mutableStateOf(
            MapUiState(
                index = fixture.index,
                busTracker = fixture.tracker
            )
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides tabActive
            ) {
                TravelGoTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        StationDetailScreen(
                            id = fixture.stop.id,
                            state = state,
                            onRetry = {},
                            onBack = {},
                            onRoute = {},
                            nowMillisProvider = {
                                providerCalls++
                                currentTime
                            }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()

        // Route 1 at 60s shows "Xe tới ~1 phút" (replacing static headway "10-15 phút/chuyến")
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Xe tới ~1 phút")
        assertEquals(
            0,
            compose.onAllNodesWithText("10-15 phút/chuyến", useUnmergedTree = true)
                .fetchSemanticsNodes().size
        )
        // Route 3 (missing geometry) falls back cleanly to static headway "15-20 phút/chuyến"
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeMissingGeometry.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("15-20 phút/chuyến")
        // Zero "Mô phỏng" text anywhere
        assertEquals(
            0,
            compose.onAllNodesWithText("Mô phỏng", substring = true, ignoreCase = true, useUnmergedTree = true)
                .fetchSemanticsNodes().size
        )

        // Advance 1 second: 60s -> 59s -> transitions live to "Xe đang tới"
        currentTime = tSixtySec + 1_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Xe đang tới")

        // Advance to dwelling timestamp (0s): still displays "Xe đang tới"
        currentTime = tDwelling
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Xe đang tới")

        // Pause when LocalTabActive = false
        compose.runOnUiThread { tabActive = false }
        compose.settleImmediateFrames()
        val callsWhileInactive = providerCalls
        currentTime = tSixtySec
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "StationDetail ETA clock must pause while LocalTabActive is false",
            callsWhileInactive,
            providerCalls
        )

        // Resume tab & remove tracker -> falls back to static headway "10-15 phút/chuyến"
        compose.runOnUiThread {
            tabActive = true
            state = state.copy(busTracker = null)
        }
        compose.settleImmediateFrames()
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("10-15 phút/chuyến")
    }

    @Test
    fun focusedStopSheetPausesAndResumesImmediatelyAcrossLifecycleResumedStartedResumed() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        val tSixtySec = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 60
        )

        var currentTime = tSixtySec
        var providerCalls = 0
        val state = MapUiState(
            permission = LocationPermissionState.Granted,
            myLocation = fixture.stop.location,
            index = fixture.index,
            radius = 500,
            selectedStopId = fixture.stop.id,
            busTracker = fixture.tracker
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides true
            ) {
                TravelGoTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        StationMap(
                            state = state,
                            onOpenSettings = {},
                            onRetryTiles = {},
                            onTileError = {},
                            onStation = {},
                            onRetry = {},
                            nowMillisProvider = {
                                providerCalls++
                                currentTime
                            }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("~1 phút")

        // Background lifecycle: RESUMED -> STARTED -> must pause ticks completely
        compose.runOnUiThread { lifecycleOwner.moveTo(Lifecycle.State.STARTED) }
        compose.settleImmediateFrames()
        val callsWhilePaused = providerCalls

        currentTime = tSixtySec + 1_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "FocusedStopSheet ETA clock must pause while lifecycle is STARTED",
            callsWhilePaused,
            providerCalls
        )
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertTextEquals("~1 phút")

        // Foreground lifecycle: STARTED -> RESUMED -> must refresh immediately without waiting 1s
        compose.runOnUiThread { lifecycleOwner.moveTo(Lifecycle.State.RESUMED) }
        compose.settleImmediateFrames()
        compose.onNodeWithTag("map-stop-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Đang tới")
    }

    @Test
    fun stationDetailPausesAndResumesImmediatelyAcrossLifecycleResumedStartedResumed() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        val tSixtySec = findMillisWithExactSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeWithEta.id,
            targetSeconds = 60
        )

        var currentTime = tSixtySec
        var providerCalls = 0

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides true
            ) {
                TravelGoTheme {
                    Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                        StationDetailScreen(
                            id = fixture.stop.id,
                            state = MapUiState(
                                index = fixture.index,
                                busTracker = fixture.tracker
                            ),
                            onRetry = {},
                            onBack = {},
                            onRoute = {},
                            nowMillisProvider = {
                                providerCalls++
                                currentTime
                            }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Xe tới ~1 phút")

        // Background lifecycle: RESUMED -> STARTED -> must pause ticks completely
        compose.runOnUiThread { lifecycleOwner.moveTo(Lifecycle.State.STARTED) }
        compose.settleImmediateFrames()
        val callsWhilePaused = providerCalls

        currentTime = tSixtySec + 1_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(
            "StationDetail ETA clock must pause while lifecycle is STARTED",
            callsWhilePaused,
            providerCalls
        )
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertTextEquals("Xe tới ~1 phút")

        // Foreground lifecycle: STARTED -> RESUMED -> must refresh immediately without waiting 1s
        compose.runOnUiThread { lifecycleOwner.moveTo(Lifecycle.State.RESUMED) }
        compose.settleImmediateFrames()
        compose.onNodeWithTag("station-detail-route-eta-${fixture.routeWithEta.id}", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("Xe đang tới")
    }

    @Test
    fun stationDetailTopRowRendersWithoutOverlapOrClippingAt360dp() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)

        // Pick a wide ETA label for Route 150 (longest routeNo "150" + fare "15.000đ" + multi-minute ETA)
        val tLongEta = findMillisWithMaxEtaSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeSecond.id
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides true
            ) {
                TravelGoTheme {
                    Box(
                        modifier = Modifier
                            .size(width = 360.dp, height = 720.dp)
                            .testTag("station-detail-viewport")
                    ) {
                        StationDetailScreen(
                            id = fixture.stop.id,
                            state = MapUiState(
                                index = fixture.index,
                                busTracker = fixture.tracker
                            ),
                            onRetry = {},
                            onBack = {},
                            onRoute = {},
                            nowMillisProvider = { tLongEta }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()

        val viewport = compose.onNodeWithTag("station-detail-viewport")
            .fetchSemanticsNode()
            .boundsInRoot
        val badgeBounds = compose.onNodeWithText("Tuyến 150", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val fareBounds = compose.onNodeWithText("15.000đ", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val etaNode = compose.onNodeWithTag(
            "station-detail-route-eta-${fixture.routeSecond.id}",
            useUnmergedTree = true
        ).assertIsDisplayed().fetchSemanticsNode()
        val etaBounds = etaNode.boundsInRoot

        assertInsideHorizontally(viewport, badgeBounds, "RouteBadgePill")
        assertInsideHorizontally(viewport, fareBounds, "FarePill")
        assertInsideHorizontally(viewport, etaBounds, "ETA label")
        assertFalse("RouteBadgePill and FarePill must not overlap", rectsOverlap(badgeBounds, fareBounds))
        assertFalse("ETA label and RouteBadgePill must not overlap", rectsOverlap(etaBounds, badgeBounds))
        assertFalse("ETA label and FarePill must not overlap", rectsOverlap(etaBounds, fareBounds))
        assertSingleLineWithoutOverflow(etaNode, "station-detail-route-eta-2")

        // Fallback route with long static headway ("15-20 phút/chuyến") must also never clip or overlap
        val fallbackBadgeBounds = compose.onNodeWithText("Tuyến 99", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val fallbackFareBounds = compose.onNodeWithText("6.000đ", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val fallbackNode = compose.onNodeWithTag(
            "station-detail-route-eta-${fixture.routeMissingGeometry.id}",
            useUnmergedTree = true
        ).assertIsDisplayed().fetchSemanticsNode()
        val fallbackBounds = fallbackNode.boundsInRoot

        assertInsideHorizontally(viewport, fallbackBounds, "Fallback headway label")
        assertFalse("Fallback headway and RouteBadgePill must not overlap", rectsOverlap(fallbackBounds, fallbackBadgeBounds))
        assertFalse("Fallback headway and FarePill must not overlap", rectsOverlap(fallbackBounds, fallbackFareBounds))
        assertSingleLineWithoutOverflow(fallbackNode, "station-detail-route-eta-3")
    }

    @Test
    fun focusedStopSheetEtaRowRendersSingleLineWithoutOverlapOrClippingAt360dp() {
        val fixture = buildEtaFixture()
        val lifecycleOwner = FakeLifecycleOwner(Lifecycle.State.RESUMED)

        val tLongEta = findMillisWithMaxEtaSeconds(
            tracker = fixture.tracker,
            stopId = fixture.stop.id,
            routeId = fixture.routeSecond.id
        )

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides lifecycleOwner,
                LocalTabActive provides true
            ) {
                TravelGoTheme {
                    Box(
                        modifier = Modifier
                            .size(width = 360.dp, height = 720.dp)
                            .testTag("map-eta-viewport")
                    ) {
                        StationMap(
                            state = MapUiState(
                                permission = LocationPermissionState.Granted,
                                myLocation = fixture.stop.location,
                                index = fixture.index,
                                radius = 500,
                                selectedStopId = fixture.stop.id,
                                busTracker = fixture.tracker
                            ),
                            onOpenSettings = {},
                            onRetryTiles = {},
                            onTileError = {},
                            onStation = {},
                            onRetry = {},
                            nowMillisProvider = { tLongEta }
                        )
                    }
                }
            }
        }

        compose.settleImmediateFrames()

        val viewport = compose.onNodeWithTag("map-eta-viewport")
            .fetchSemanticsNode()
            .boundsInRoot
        val badgeBounds = compose.onNodeWithText("150", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val etaNode = compose.onNodeWithTag(
            "map-stop-route-eta-${fixture.routeSecond.id}",
            useUnmergedTree = true
        ).assertIsDisplayed().fetchSemanticsNode()
        val etaBounds = etaNode.boundsInRoot

        assertInsideHorizontally(viewport, etaBounds, "FocusedStop ETA label")
        assertFalse("FocusedStop ETA must not overlap route badge", rectsOverlap(etaBounds, badgeBounds))
        assertSingleLineWithoutOverflow(etaNode, "map-stop-route-eta-2")
    }

    private fun findMillisWithMaxEtaSeconds(
        tracker: SimulatedBusTracker,
        stopId: Int,
        routeId: Int
    ): Long {
        var bestTime = 0L
        var bestSeconds = -1
        for (sec in 0..3_600 step 5) {
            val t = sec * 1_000L
            val eta = tracker.nextEtaForStop(stopId = stopId, routeId = routeId, nowMillis = t)
            if (eta != null && eta.secondsUntilArrival > bestSeconds) {
                bestSeconds = eta.secondsUntilArrival
                bestTime = t
            }
        }
        assertTrue("Expected positive ETA for route $routeId", bestSeconds >= 60)
        return bestTime
    }

    private fun assertInsideHorizontally(container: Rect, child: Rect, label: String) {
        assertTrue("$label width must be > 0, got ${child.width}", child.width > 0f)
        assertTrue(
            "$label left (${child.left}) must be >= container left (${container.left})",
            child.left >= container.left - 1f
        )
        assertTrue(
            "$label right (${child.right}) must be <= container right (${container.right})",
            child.right <= container.right + 1f
        )
    }

    private fun rectsOverlap(a: Rect, b: Rect): Boolean {
        val horizontalOverlap = a.left < b.right - 0.5f && b.left < a.right - 0.5f
        val verticalOverlap = a.top < b.bottom - 0.5f && b.top < a.bottom - 0.5f
        return horizontalOverlap && verticalOverlap
    }

    private fun assertSingleLineWithoutOverflow(node: SemanticsNode, label: String) {
        val results = mutableListOf<TextLayoutResult>()
        val action = node.config[SemanticsActions.GetTextLayoutResult]
        action.action?.invoke(results)
        assertTrue("Expected TextLayoutResult for $label", results.isNotEmpty())
        val layout = results.first()
        assertEquals("Expected single line for $label", 1, layout.lineCount)
        assertFalse("Expected no ellipsis clipping for $label", layout.isLineEllipsized(0))
        val lineWidth = layout.getLineRight(0) - layout.getLineLeft(0)
        assertTrue(
            "Expected $label text width ($lineWidth) to fit within laid-out width (${layout.size.width})",
            lineWidth <= layout.size.width + 1f
        )
    }
}
