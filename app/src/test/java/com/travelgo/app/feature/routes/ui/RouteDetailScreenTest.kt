package com.travelgo.app.feature.routes.ui

import android.app.Application
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.SavedStateHandle
import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.feature.routes.domain.detail
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class RouteDetailScreenTest : RouteDetailChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class RouteDetailLargeFontTest : RouteDetailChecks()

@RunWith(RobolectricTestRunner::class)
abstract class RouteDetailChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun checksDirectionsFaresBookmarkAndOmitsFindRoute() {
        val data = runBlocking {
            AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline()
        }
        val stops = data.stops.associateBy { it.id }
        fun ready(code: String): RouteDetailState.Ready {
            val route = data.routes.single { it.routeNo == code }
            return RouteDetailState.Ready(
                route = route,
                directions = route.directionIds.map { id ->
                    data.directions.single { it.id == id }.detail(stops)
                }
            )
        }

        var state by mutableStateOf(ready("01"))
        var station = -1
        var toggledBookmark = false

        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(
                    state = state,
                    onBack = {},
                    onSelect = { state = state.copy(selected = it) },
                    onStation = { station = it },
                    onRetry = {},
                    onToggleSaved = {
                        toggledBookmark = true
                        state = state.copy(isSaved = !state.isSaved)
                    }
                )
            }
        }
        val list = compose.onNodeWithTag("route-detail")
        compose.onNodeWithText("Giá vé: 5.000đ").assertIsDisplayed()
        compose.onNodeWithTag("route-detail-bookmark").performClick()
        assertTrue(toggledBookmark)

        list.performScrollToNode(hasTestTag("route-direction-tab-1"))
        compose.onNodeWithTag("route-direction-tab-1").performClick().assertIsSelected()
        compose.onNodeWithTag("illustrations").assertDoesNotExist()
        list.performScrollToNode(hasTestTag("route-direction-tab-0"))
        compose.onNodeWithTag("route-direction-tab-0").performClick()

        val firstStop = state.directions.first().visits.first().stop
        list.performScrollToNode(hasTestTag("route-detail-stops-list"))
        compose.onNodeWithTag("route-detail-stops-list").performScrollToNode(hasText(firstStop.name))
        compose.onNodeWithText(firstStop.name).performClick()
        assertEquals(firstStop.id, station)

        compose.onNodeWithTag("route-detail-find-route").assertDoesNotExist()
        compose.onNodeWithText("Tìm đường").assertDoesNotExist()

        list.performScrollToIndex(0)
        compose.runOnIdle { state = ready("D4") }
        compose.onNodeWithText("Giá vé: 7.000đ").assertIsDisplayed()
        compose.onNodeWithText("Chỉ có 1 chiều").assertDoesNotExist()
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
                    onStation = {},
                    onRetry = {}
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RouteDetailViewModelTest {
    @Test fun loadsRouteFromSavedStateHandleSwitchesDirectionAndTogglesSaved() {
        val baseline = runBlocking {
            AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline()
        }
        val route01 = baseline.routes.single { it.routeNo == "01" }
        var shouldFail = true
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (shouldFail) error("IO error")
                return baseline
            }
        }
        val savedFlow = MutableStateFlow(emptySet<Int>())
        val favRoutesRepo = object : FavoriteRoutesRepository {
            override fun observeSavedRouteIds(): Flow<Set<Int>> = savedFlow
            override suspend fun toggle(routeId: Int): Boolean {
                val next = if (routeId in savedFlow.value) savedFlow.value - routeId else savedFlow.value + routeId
                savedFlow.value = next
                return routeId in next
            }
            override suspend fun isSaved(routeId: Int): Boolean = routeId in savedFlow.value
        }

        val model = RouteDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("routeId" to route01.id.toString())),
            repository = repo,
            favoriteRoutesRepository = favRoutesRepo
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(RouteDetailState.Error, model.state.value)

        shouldFail = false
        model.load()
        shadowOf(Looper.getMainLooper()).idle()

        val ready = model.state.value as RouteDetailState.Ready
        assertEquals(route01.id, ready.route.id)
        assertEquals(0, ready.selected)
        assertFalse(ready.isSaved)

        model.select(1)
        assertEquals(1, (model.state.value as RouteDetailState.Ready).selected)

        model.toggleSaved()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue((model.state.value as RouteDetailState.Ready).isSaved)
    }
}
