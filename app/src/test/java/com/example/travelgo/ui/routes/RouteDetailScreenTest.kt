package com.example.travelgo.ui.routes

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.detail
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.theme.TravelGoTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class RouteDetailScreenTest : RouteDetailChecks()

@Config(sdk = [34], fontScale = 1.3f)
class RouteDetailLargeFontTest : RouteDetailChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RouteDetailChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun checksDirectionsFaresIllustrationsBookmarkAndFindRoute() {
        val data = runBlocking {
            AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        fun ready(code: String): RouteDetailState.Ready {
            val route = data.routes.single { it.routeNo == code }
            return RouteDetailState.Ready(route, route.directionIds.map { id ->
                data.directions.single { it.id == id }.detail(stops)
            })
        }

        var state by mutableStateOf(ready("08"))
        var station = -1
        var toggledBookmark = false
        var routeTarget: Stop? = null

        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = { state = state.copy(selected = it) },
                    onIllustrations = { state = state.copy(showIllustrativeSegments = it) },
                    onStation = { station = it },
                    onRetry = {},
                    onToggleSaved = {
                        toggledBookmark = true
                        state = state.copy(isSaved = !state.isSaved)
                    },
                    onFindRouteToStop = { routeTarget = it }
                )
            }
        }
        val list = compose.onNodeWithTag("route-detail")
        compose.onNodeWithText("Giá vé: 7.000đ").assertIsDisplayed()
        compose.onNodeWithTag("route-detail-bookmark").performClick()
        assertTrue(toggledBookmark)

        list.performScrollToNode(hasTestTag("route-direction-tab-1"))
        compose.onNodeWithTag("route-direction-tab-1").performClick().assertIsSelected()
        compose.onNodeWithTag("illustrations").assertDoesNotExist()
        list.performScrollToNode(hasTestTag("route-direction-tab-0"))
        compose.onNodeWithTag("route-direction-tab-0").performClick()
        list.performScrollToNode(hasTestTag("illustrations"))
        compose.onNodeWithTag("illustrations").assertIsOn().performClick().assertIsOff()

        val label = "* Bổ sung từ chiều ngược"
        list.performScrollToNode(hasTestTag("route-detail-stops-list"))
        compose.onNodeWithTag("route-detail-stops-list").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
        assertEquals(state.directions.first().visits.single { it.synthesized }.stop.id, station)

        list.performScrollToNode(hasTestTag("route-detail-find-route"))
        compose.onNodeWithTag("route-detail-find-route").performClick()
        assertNotNull(routeTarget)
        assertEquals(state.directions.first().visits.last().stop.id, routeTarget!!.id)

        list.performScrollToIndex(0)
        compose.runOnIdle { state = ready("DL01") }
        compose.onNodeWithText("Đặc biệt").assertIsDisplayed()
        list.performScrollToNode(hasText("Chỉ có 1 chiều"))
        compose.onNodeWithText("Chỉ có 1 chiều").assertExists()
        compose.onNodeWithText("Giá vé: 330000 VND (chưa thống nhất)").assertExists()
        list.performScrollToNode(hasTestTag("route-detail-find-route"))
        compose.onNodeWithTag("route-detail-find-route").assertIsDisplayed()

        compose.runOnIdle { state = ready("DL02") }
        compose.onNodeWithText("Chưa có dữ liệu giá vé").assertExists()

        compose.runOnIdle { state = ready("62-4") }
        compose.onNodeWithText("Chưa có dữ liệu giãn cách").assertExists()
    }

    @Test fun stopsListHasBoundedScrollableHeight() {
        val data = runBlocking {
            AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        val route = data.routes.single { it.routeNo == "01" }
        val state = RouteDetailState.Ready(
            route = route,
            directions = route.directionIds.map { id ->
                data.directions.single { it.id == id }.detail(stops)
            }
        )
        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = {},
                    onIllustrations = {},
                    onStation = {},
                    onRetry = {},
                    onFindRouteToStop = {}
                )
            }
        }
        val outer = compose.onNodeWithTag("route-detail")
        outer.performScrollToNode(hasTestTag("route-detail-stops-list"))
        val stopsList = compose.onNodeWithTag("route-detail-stops-list")
        stopsList.assertExists()
        val heightDp = with(compose.density) {
            stopsList.fetchSemanticsNode().size.height.toDp().value
        }
        assertTrue("Expected bounded stops list height (<= 340dp), was ${heightDp}dp", heightDp <= 340f)
        val lastStop = state.directions.first().visits.last().stop.name
        stopsList.performScrollToNode(hasText(lastStop))
        compose.onNodeWithText(lastStop).assertExists()
    }
}
