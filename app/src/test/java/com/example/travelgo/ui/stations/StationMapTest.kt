package com.example.travelgo.ui.stations

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.travelgo.data.source.asset.AssetDataRepository
import com.example.travelgo.domain.*
import com.example.travelgo.ui.map.MapUiState
import com.example.travelgo.ui.map.LOCATION_PERMISSION_MESSAGE
import com.example.travelgo.ui.theme.TravelGoTheme
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class StationRadiusTest {
    @Test fun readsSavedRadiusOrFallsBackOnIoError() = runBlocking {
        val key = intPreferencesKey("searchRadiusMeters")
        assertEquals(1000, readRadius(flowOf(preferencesOf(key to 1000))))
        assertEquals(500, readRadius(flowOf(preferencesOf(key to 42))))
        assertEquals(500, readRadius(flow { throw IOException() }))
    }
}

@Config(sdk = [34], fontScale = 1.0f)
class StationMapTest : StationChecks()

@Config(sdk = [34], fontScale = 1.3f)
class StationLargeFontTest : StationChecks()

@RunWith(RobolectricTestRunner::class)
abstract class StationChecks {
    @get:Rule val compose = createComposeRule()

    @Test fun nearbyAndSearch() {
        val index = runBlocking {
            StationIndex(AssetDataRepository { File("src/main/assets/baseline", it).readBytes() }.loadBaseline())
        }
        val stop = index.stops.getValue(35)
        var map by mutableStateOf(MapUiState())
        var radius by mutableIntStateOf(500)
        var opened = -1
        compose.setContent {
            TravelGoTheme {
                StationMap(map, {}, {}, {}, {}, { opened = it }, StationsState(index, radius), { radius = it }, {})
            }
        }
        compose.onNodeWithText(LOCATION_PERMISSION_MESSAGE).assertExists()
        compose.onNodeWithText("Mở cài đặt").assertExists()
        compose.onNodeWithText("chim bay", substring = true).assertDoesNotExist()
        compose.runOnIdle {
            map = MapUiState(permission = LocationPermissionState.Granted, myLocation = stop.location)
        }
        compose.onNodeWithText("Cách 0 m (chim bay)", substring = true).assertExists()
        val nearby = nearbyStops(index.stops.values, stop.location, radius)
        val last = nearby.last()
        compose.onNodeWithTag("stations").performScrollToIndex(nearby.lastIndex)
        val row = compose.onNode(hasText(last.stop.name) and hasClickAction())
        row.performClick()
        row.assertIsDisplayed()

        compose.onNodeWithText("500 m").performClick()
        compose.onNodeWithText("100 m").performClick()
        compose.runOnIdle { assertEquals(100, radius) }
        compose.onNode(hasSetTextAction()).performTextReplacement("ben xe buyt sai gon")
        compose.onNodeWithText(stop.name).performClick()
        compose.runOnIdle { assertEquals(35, opened) }
    }
}
