package com.travelgo.app.feature.placesearch.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, application = Application::class)
class PlaceSearchSheetTest : PlaceSearchSheetChecks()

@Config(sdk = [34], fontScale = 1.3f, application = Application::class)
class PlaceSearchSheetLargeFontTest : PlaceSearchSheetChecks()

@RunWith(RobolectricTestRunner::class)
abstract class PlaceSearchSheetChecks {

    @get:Rule
    val compose = createComposeRule()

    private val insidePlace = GeocodePlace(
        shortName = "Chợ Bến Thành",
        fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
        secondaryAddress = "Quận 1, TP.HCM",
        location = LatLng(10.7725, 106.6980),
        type = "market",
        outOfServiceArea = false
    )

    private val outsidePlace = GeocodePlace(
        shortName = "Hồ Gươm",
        fullAddress = "Hồ Gươm, Quận Hoàn Kiếm, Hà Nội",
        secondaryAddress = "Quận Hoàn Kiếm, Hà Nội",
        location = LatLng(21.0285, 105.8542),
        type = "lake",
        outOfServiceArea = true
    )

    @Test
    fun typingDoesNotSearchAndShortQueryDisablesSubmit() {
        var state by mutableStateOf(PlaceSearchUiState())
        var searches = 0

        compose.setContent {
            TravelGoTheme {
                PlaceSearchContent(
                    state = state,
                    onQueryChange = { state = state.copy(query = it) },
                    onSearch = { searches++ },
                    onSelect = {}
                )
            }
        }

        compose.onNodeWithText("Nhập ít nhất 3 ký tự để tự động tìm địa chỉ.").assertIsDisplayed()
        compose.onNodeWithTag("place-search-osm-attribution").assertDoesNotExist()
        compose.onNodeWithText("Địa chỉ từ OpenStreetMap").assertDoesNotExist()
        compose.onNodeWithTag("place-search-submit").assertIsNotEnabled()

        compose.onNodeWithTag("place-search-input").performTextInput("ab")
        compose.onNodeWithTag("place-search-submit").assertIsNotEnabled()
        assertEquals(0, searches)

        compose.onNodeWithTag("place-search-input").performTextInput("c")
        compose.onNodeWithTag("place-search-submit").assertIsEnabled()
        assertEquals(0, searches)

        compose.onNodeWithTag("place-search-submit").performClick()
        assertEquals(1, searches)
    }

    @Test
    fun showsLoadingEmptyAndErrorStatesWithRetryAndStaleItems() {
        var state by mutableStateOf(PlaceSearchUiState(query = "cho ben thanh", status = PlaceSearchStatus.Loading))
        var retries = 0
        var cancelled = false

        compose.setContent {
            TravelGoTheme {
                PlaceSearchContent(
                    state = state,
                    onQueryChange = {},
                    onSearch = { retries++ },
                    onSelect = {},
                    onCancel = { cancelled = true }
                )
            }
        }

        compose.onNodeWithTag("place-search-loading").assertIsDisplayed()
        compose.onNodeWithTag("place-search-cancel").assertIsDisplayed().performClick()
        assertTrue(cancelled)

        compose.runOnIdle { state = state.copy(status = PlaceSearchStatus.Empty) }
        compose.onNodeWithText("Không tìm thấy địa chỉ phù hợp").assertIsDisplayed()
        compose.onNodeWithText("Thử từ khoá khác hoặc chọn từ trạm đã lưu.").assertIsDisplayed()

        compose.runOnIdle {
            state = state.copy(status = PlaceSearchStatus.Error(GeocodeErrorKind.Server))
        }
        compose.onNodeWithText("Dịch vụ tìm địa chỉ đang bận, thử lại sau ít giây").assertIsDisplayed()
        compose.onNodeWithTag("place-search-retry").performClick()
        assertEquals(1, retries)

        compose.runOnIdle {
            state = state.copy(
                status = PlaceSearchStatus.Error(GeocodeErrorKind.Network),
                lastSuccessItems = listOf(insidePlace),
                showStaleResults = true
            )
        }
        compose.onNodeWithText("Tìm địa chỉ cần kết nối mạng").assertIsDisplayed()
        compose.onNodeWithText("Đang dùng kết quả đã lưu").assertIsDisplayed()
        compose.onNodeWithText("Chợ Bến Thành").assertIsDisplayed()
    }

    @Test
    fun successHidesOutOfServicePlacesAndReturnsAddressPlacePoint() {
        var selected: PlacePoint? = null
        compose.setContent {
            TravelGoTheme {
                PlaceSearchSheet(
                    state = PlaceSearchUiState(
                        query = "ben thanh",
                        status = PlaceSearchStatus.Success(listOf(insidePlace, outsidePlace))
                    ),
                    onQueryChange = {},
                    onSearch = {},
                    onSelect = { selected = it },
                    onDismiss = {}
                )
            }
        }

        compose.onNodeWithText("Chợ Bến Thành").assertIsDisplayed()
        compose.onNodeWithText("Hồ Gươm").assertDoesNotExist()
        compose.onNodeWithText("Ngoài phạm vi dữ liệu tuyến").assertDoesNotExist()
        compose.onNodeWithTag("place-search-osm-attribution").assertDoesNotExist()
        compose.onNodeWithText("Địa chỉ từ OpenStreetMap").assertDoesNotExist()

        compose.onNodeWithTag("place-search-result-0").performClick()
        assertTrue(selected != null)
        assertEquals(PlaceSource.Address, selected!!.source)
        assertEquals("Chợ Bến Thành", selected!!.name)
    }
}
