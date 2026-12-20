package com.example.travelgo.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.ui.theme.TravelGoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f)
class PlacePickerTest : PlacePickerChecks()

@Config(sdk = [34], fontScale = 1.3f)
class PlacePickerLargeFontTest : PlacePickerChecks()

@RunWith(RobolectricTestRunner::class)
abstract class PlacePickerChecks {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun picksFavoriteStationCurrentLocationAndMapPin() {
        val picked = mutableListOf<PlacePoint>()
        var openedMap = false
        val favorites = listOf(
            FavoritePlace(1, "Nhà tôi", HOME_LABEL, null, 10.77, 106.69, 1)
        )
        val stations = listOf(
            Stop(10, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh"),
            Stop(11, "Suối Tiên", "Thủ Đức", LatLng(10.866, 106.803), "suoi tien")
        )

        compose.setContent {
            TravelGoTheme {
                PlacePickerContent(
                    title = "Chọn điểm đi",
                    favorites = favorites,
                    stations = stations,
                    currentLocation = LatLng(10.78, 106.70),
                    onPick = { picked.add(it) },
                    onPickOnMap = { openedMap = true }
                )
            }
        }

        compose.onNodeWithText("Nhà tôi").assertIsDisplayed().performClick()
        assertEquals(PlaceSource.Favorite, picked.last().source)
        assertEquals("Nhà tôi", picked.last().name)

        compose.onNodeWithText("Vị trí hiện tại").performClick()
        assertEquals(PlaceSource.CurrentLocation, picked.last().source)

        compose.onNodeWithText("Chọn trên bản đồ").performClick()
        assertTrue(openedMap)

        compose.onNodeWithText("Trạm").performClick()
        compose.onNodeWithTag("place-picker-station-query").performTextInput("suoi")
        compose.onNodeWithText("Suối Tiên").assertIsDisplayed().performClick()
        assertEquals(PlaceSource.Station, picked.last().source)
        assertEquals("Suối Tiên", picked.last().name)
    }
}
