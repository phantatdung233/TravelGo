package com.travelgo.app.core.designsystem.components

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.Stop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class PlacePickerTest : PlacePickerChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class PlacePickerLargeFontTest : PlacePickerChecks()

@RunWith(RobolectricTestRunner::class)
abstract class PlacePickerChecks {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun picksCurrentLocationSavedStopOrOpensAddressSearchWithoutMapPin() {
        val picked = mutableListOf<PlacePoint>()
        var openedAddressSearch = false
        val savedStops = listOf(
            Stop(10, "Bến Thành", "Quận 1", LatLng(10.772, 106.698), "ben thanh"),
            Stop(11, "Suối Tiên", "Thủ Đức", LatLng(10.866, 106.803), "suoi tien")
        )

        compose.setContent {
            TravelGoTheme {
                PlacePickerContent(
                    title = "Chọn điểm đi",
                    savedStops = savedStops,
                    currentLocation = LatLng(10.78, 106.70),
                    onPick = { picked.add(it) },
                    onSearchAddress = { openedAddressSearch = true }
                )
            }
        }

        // Không còn tuỳ chọn Chọn trên bản đồ hay bộ tab cũ
        compose.onNodeWithText("Chọn trên bản đồ").assertDoesNotExist()
        compose.onNodeWithTag("place-picker-station-query").assertDoesNotExist()

        // 1. Vị trí hiện tại
        compose.onNodeWithText("Vị trí hiện tại").assertIsDisplayed().performClick()
        assertEquals(PlaceSource.CurrentLocation, picked.last().source)

        // 2. Tìm địa chỉ
        compose.onNodeWithText("Tìm địa chỉ").assertIsDisplayed().performClick()
        assertTrue(openedAddressSearch)

        // 3. Các trạm đã lưu (hiện tên + địa chỉ)
        compose.onNodeWithText("Trạm đã lưu").assertIsDisplayed()
        compose.onNodeWithText("Quận 1").assertIsDisplayed()
        compose.onNodeWithText("Bến Thành").assertIsDisplayed().performClick()
        assertEquals(PlaceSource.Station, picked.last().source)
        assertEquals("Bến Thành", picked.last().name)
    }

    @Test
    fun showsEmptyNoticeWhenUserHasNoSavedStops() {
        compose.setContent {
            TravelGoTheme {
                PlacePickerContent(
                    title = "Chọn điểm đến",
                    savedStops = emptyList(),
                    currentLocation = null,
                    onPick = {},
                    onSearchAddress = {}
                )
            }
        }

        compose.onNodeWithText("Chọn trên bản đồ").assertDoesNotExist()
        compose.onNodeWithText("Tìm địa chỉ").assertIsDisplayed()
        compose.onNodeWithText("Trạm đã lưu").assertIsDisplayed()
        compose.onNodeWithText("Chưa có trạm đã lưu.").assertIsDisplayed()
    }
}
