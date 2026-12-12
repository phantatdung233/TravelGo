package com.example.travelgo.ui.routes

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.detail
import com.example.travelgo.ui.theme.TravelGoTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

    @Test fun checksDirectionsFaresAndIllustrations() {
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
        compose.setContent {
            TravelGoTheme {
                RouteDetailScreen(state, {}, { state = state.copy(selected = it) },
                    { state = state.copy(showIllustrativeSegments = it) }, { station = it }, {})
            }
        }
        val list = compose.onNodeWithTag("route-detail")
        compose.onAllNodes(isSelectable()).assertCountEquals(2)
        compose.onNodeWithText("Giá vé · 7.000đ").assertIsDisplayed()
        val second = compose.onNodeWithText(state.directions[1].title)
        second.performClick().assertIsSelected()
        compose.onNodeWithTag("illustrations").assertDoesNotExist()
        compose.onNodeWithText(state.directions[0].title).performClick()
        list.performScrollToNode(hasTestTag("illustrations"))
        compose.onNodeWithTag("illustrations").assertIsOn().performClick().assertIsOff()
        val label = "* Bổ sung từ chiều ngược"
        list.performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
        assertEquals(state.directions.first().visits.single { it.synthesized }.stop.id, station)
        list.performScrollToIndex(0)
        compose.runOnIdle { state = ready("DL01") }
        compose.onAllNodes(isSelectable()).assertCountEquals(1)
        compose.onNodeWithText("330000 VND · Dữ liệu giá vé chưa thống nhất").assertExists()
        compose.runOnIdle { state = ready("DL02") }
        compose.onAllNodes(isSelectable()).assertCountEquals(1)
        compose.onNodeWithText("Chưa có dữ liệu giá vé").assertExists()
        compose.runOnIdle { state = ready("62-4") }
        compose.onNodeWithText("Chưa có dữ liệu giãn cách").assertExists()
    }
}
