package com.travelgo.app.feature.favorites.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.core.model.groupFavoritePlaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, qualifiers = "w360dp-h800dp", application = Application::class)
class FavoritesScreenTest : FavoritesScreenChecks()

@Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h800dp", application = Application::class)
class FavoritesScreenLargeFontTest : FavoritesScreenChecks()

@RunWith(RobolectricTestRunner::class)
abstract class FavoritesScreenChecks {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsLoadingState() {
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(status = FavoritesUiState.Loading),
                    onBack = {},
                    onRetry = {},
                    onSaveEdit = { _, _, _, _ -> },
                    onMoveToGroup = { _, _ -> },
                    onDelete = {},
                    onConfirmConflict = {},
                    onDismissConflict = {}
                )
            }
        }
        compose.onNodeWithTag("favorites-loading").assertIsDisplayed()
    }

    @Test
    fun showsPinnedSlotsEmptyCardAndAddButton() {
        var presetRequested: String? = "unset"
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(status = FavoritesUiState.Empty),
                    onBack = {},
                    onRetry = {},
                    onSaveEdit = { _, _, _, _ -> },
                    onMoveToGroup = { _, _ -> },
                    onDelete = {},
                    onConfirmConflict = {},
                    onDismissConflict = {},
                    onAddPlace = { presetRequested = it }
                )
            }
        }
        compose.onNodeWithText("Cố định").assertIsDisplayed()
        compose.onNodeWithTag("favorites-slot-home").assertIsDisplayed()
        compose.onNodeWithTag("favorites-slot-work").assertIsDisplayed()
        compose.onNodeWithText("Chưa có địa điểm").assertIsDisplayed()
        compose.onNodeWithTag("favorites-slot-home").performClick()
        assertEquals(HOME_LABEL, presetRequested)
        compose.onNodeWithTag("favorites-list")
            .performScrollToNode(hasTestTag("favorites-add-button"))
        compose.onNodeWithTag("favorites-add-button").performClick()
        assertEquals(null, presetRequested)
    }

    @Test
    fun showsErrorStateAndRetryAction() {
        var retried = false
        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = FavoritesScreenState(status = FavoritesUiState.Error("Lỗi đọc dữ liệu")),
                    onBack = {},
                    onRetry = { retried = true },
                    onSaveEdit = { _, _, _, _ -> },
                    onMoveToGroup = { _, _ -> },
                    onDelete = {},
                    onConfirmConflict = {},
                    onDismissConflict = {}
                )
            }
        }
        compose.onNodeWithText("Lỗi đọc dữ liệu").assertIsDisplayed()
        compose.onNodeWithText("Thử lại").performClick()
        assertTrue(retried)
    }

    @Test
    fun showsPinnedPlacesGroupedSavedPlacesAndSavedRoutes() {
        val places = listOf(
            FavoritePlace(1, "Nhà riêng", HOME_LABEL, null, 10.77001, 106.69001, 1),
            FavoritePlace(2, "Văn phòng", WORK_LABEL, null, 10.78002, 106.70002, 2),
            FavoritePlace(3, "Quán quen", "Cà phê", null, 10.77111, 106.69111, 3),
            FavoritePlace(4, "Điểm lẻ", null, null, 10.77333, 106.69333, 5)
        )
        val savedRoutes = listOf(
            SavedRouteSummary(19, "19", "Bến Thành - ĐH Quốc Gia", 7000, OperatingHours(300, 1260))
        )
        val state = FavoritesScreenState(
            status = FavoritesUiState.Success(
                places = places,
                groups = groupFavoritePlaces(places),
                customLabels = listOf("Cà phê")
            ),
            savedRoutes = savedRoutes
        )
        var openedRoute = -1

        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = state,
                    onBack = {},
                    onRetry = {},
                    onSaveEdit = { _, _, _, _ -> },
                    onMoveToGroup = { _, _ -> },
                    onDelete = {},
                    onConfirmConflict = {},
                    onDismissConflict = {},
                    onOpenRoute = { openedRoute = it }
                )
            }
        }

        val list = compose.onNodeWithTag("favorites-list")
        val homeTop = compose.onNodeWithTag("favorites-slot-home").fetchSemanticsNode().boundsInRoot.top
        val workTop = compose.onNodeWithTag("favorites-slot-work").fetchSemanticsNode().boundsInRoot.top
        assertTrue(homeTop < workTop)
        compose.onNodeWithText("Nhà riêng").assertIsDisplayed()
        compose.onNodeWithText("Văn phòng").assertIsDisplayed()

        list.performScrollToNode(hasTestTag("saved-route-19"))
        compose.onNodeWithText("Tuyến đã lưu").assertIsDisplayed()
        compose.onNodeWithText("Tuyến 19").assertIsDisplayed()
        compose.onNodeWithTag("saved-route-19").performClick()
        assertEquals(19, openedRoute)
    }

    @Test
    fun confirmsReservedLabelTransferAndDeletion() {
        var confirmedConflict = false
        var deletedId: Long? = null
        val place = FavoritePlace(42, "Nhà cũ", HOME_LABEL, null, 10.77, 106.69, 1)
        var state by mutableStateOf(
            FavoritesScreenState(
                status = FavoritesUiState.Success(
                    places = listOf(place),
                    groups = groupFavoritePlaces(listOf(place)),
                    customLabels = emptyList()
                ),
                pendingConflict = LabelConflict(
                    label = HOME_LABEL,
                    existingPlaceName = "Nhà cũ",
                    newPlaceName = "Nhà mới",
                    action = PendingFavoriteAction.AssignLabel(99, HOME_LABEL)
                )
            )
        )

        compose.setContent {
            TravelGoTheme {
                FavoritesScreen(
                    state = state,
                    onBack = {},
                    onRetry = {},
                    onSaveEdit = { _, _, _, _ -> },
                    onMoveToGroup = { _, _ -> },
                    onDelete = { deletedId = it },
                    onConfirmConflict = {
                        confirmedConflict = true
                        state = state.copy(pendingConflict = null)
                    },
                    onDismissConflict = { state = state.copy(pendingConflict = null) }
                )
            }
        }

        compose.onNodeWithTag("app-dialog").assertIsDisplayed()
        compose.onNodeWithText("Nhãn 'Nhà' đang gắn cho Nhà cũ. Chuyển sang Nhà mới?")
            .assertIsDisplayed()
        compose.onNodeWithText("Chuyển nhãn").performClick()
        assertTrue(confirmedConflict)

        compose.onNodeWithContentDescription("Tuỳ chọn cho Nhà cũ").performClick()
        compose.onNodeWithText("Xoá").performClick()
        compose.onNodeWithTag("app-dialog").assertIsDisplayed()
        compose.onNodeWithText("Xoá").performClick()
        assertEquals(42L, deletedId)
    }

    @Test
    fun saveSheetFallsBackToDefaultNameWhenCleared() {
        var savedName: String? = null
        var savedLabel: String? = null
        compose.setContent {
            TravelGoTheme {
                SaveFavoriteSheet(
                    request = SaveFavoriteRequest(
                        defaultName = "Trạm Bến Thành",
                        lat = 10.7721,
                        lng = 106.6983
                    ),
                    onDismiss = {},
                    onSave = { name, label, _ ->
                        savedName = name
                        savedLabel = label
                    }
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("save-favorite-name").performTextClearance()
        compose.onNodeWithText(HOME_LABEL).performScrollTo().performClick()
        compose.onNodeWithTag("save-favorite-submit").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("Trạm Bến Thành", savedName)
        assertEquals(HOME_LABEL, savedLabel)
    }
}
