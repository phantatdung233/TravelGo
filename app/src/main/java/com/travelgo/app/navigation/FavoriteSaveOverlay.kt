package com.travelgo.app.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.travelgo.app.core.designsystem.components.PlacePickerSheet
import com.travelgo.app.core.designsystem.map.MapPinPickerScreen
import com.travelgo.app.core.model.HCMC_CENTER
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.favorites.ui.FavoritesScreenState
import com.travelgo.app.feature.favorites.ui.FavoritesViewModel
import com.travelgo.app.feature.favorites.ui.ReservedLabelConflictDialog
import com.travelgo.app.feature.favorites.ui.SaveFavoriteRequest
import com.travelgo.app.feature.favorites.ui.SaveFavoriteSheet
import com.travelgo.app.feature.placesearch.ui.PlaceSearchSheet
import com.travelgo.app.feature.placesearch.ui.PlaceSearchUiState
import com.travelgo.app.feature.placesearch.ui.PlaceSearchViewModel
import kotlinx.coroutines.launch

@Stable
internal class FavoriteSaveOverlayState {
    var pendingSave by mutableStateOf<SaveFavoriteRequest?>(null)
    var showAddFavoritePicker by mutableStateOf(false)
    var showAddFavoriteAddressSearch by mutableStateOf(false)
    var showAddFavoriteMapPin by mutableStateOf(false)
    var addFavoritePresetLabel by mutableStateOf<String?>(null)

    val hasActiveSheet: Boolean
        get() = pendingSave != null || showAddFavoritePicker || showAddFavoriteAddressSearch

    fun openSaveStop(stop: Stop) {
        pendingSave = SaveFavoriteRequest(
            defaultName = stop.name,
            lat = stop.location.latitude,
            lng = stop.location.longitude
        )
    }

    fun openAddPlace(presetLabel: String?) {
        addFavoritePresetLabel = presetLabel
        showAddFavoritePicker = true
    }

    fun resetForTabSwitch() {
        showAddFavoriteMapPin = false
        showAddFavoritePicker = false
        showAddFavoriteAddressSearch = false
        addFavoritePresetLabel = null
    }
}

@Composable
internal fun rememberFavoriteSaveOverlayState(tabSwitchSignal: Int): FavoriteSaveOverlayState {
    val state = remember { FavoriteSaveOverlayState() }
    var savedPicker by rememberSaveable { mutableStateOf(false) }
    var savedAddressSearch by rememberSaveable { mutableStateOf(false) }
    var savedMapPin by rememberSaveable { mutableStateOf(false) }
    var savedPresetLabel by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        state.showAddFavoritePicker = savedPicker
        state.showAddFavoriteAddressSearch = savedAddressSearch
        state.showAddFavoriteMapPin = savedMapPin
        state.addFavoritePresetLabel = savedPresetLabel
    }

    LaunchedEffect(
        state.showAddFavoritePicker,
        state.showAddFavoriteAddressSearch,
        state.showAddFavoriteMapPin,
        state.addFavoritePresetLabel
    ) {
        savedPicker = state.showAddFavoritePicker
        savedAddressSearch = state.showAddFavoriteAddressSearch
        savedMapPin = state.showAddFavoriteMapPin
        savedPresetLabel = state.addFavoritePresetLabel
    }

    LaunchedEffect(tabSwitchSignal) {
        if (tabSwitchSignal > 0) {
            state.resetForTabSwitch()
        }
    }

    return state
}

@Composable
internal fun FavoriteMapPinOverlay(
    overlayState: FavoriteSaveOverlayState
) {
    if (!overlayState.showAddFavoriteMapPin) return
    MapPinPickerScreen(
        title = "Chọn địa điểm cần lưu",
        initialCenter = HCMC_CENTER,
        myLocation = null,
        onConfirm = { picked ->
            overlayState.showAddFavoriteMapPin = false
            overlayState.pendingSave = SaveFavoriteRequest(
                defaultName = picked.name,
                initialLabel = overlayState.addFavoritePresetLabel,
                lat = picked.lat,
                lng = picked.lng
            )
        },
        onBack = {
            overlayState.showAddFavoriteMapPin = false
            overlayState.addFavoritePresetLabel = null
        }
    )
}

@Composable
internal fun FavoriteSaveOverlaySheets(
    overlayState: FavoriteSaveOverlayState,
    favoritesState: FavoritesScreenState,
    favoritesModel: FavoritesViewModel,
    stations: List<Stop>,
    placeSearchState: PlaceSearchUiState,
    placeSearchModel: PlaceSearchViewModel,
    snackbarHostState: SnackbarHostState,
    suppressConflictDialog: Boolean
) {
    val scope = rememberCoroutineScope()

    overlayState.pendingSave?.let { request ->
        SaveFavoriteSheet(
            request = request,
            existingCustomLabels = favoritesState.customLabels,
            errorMessage = favoritesState.actionError,
            onDismiss = {
                overlayState.pendingSave = null
                overlayState.addFavoritePresetLabel = null
                favoritesModel.clearActionError()
            },
            onSave = { name, label, group ->
                overlayState.pendingSave = null
                overlayState.addFavoritePresetLabel = null
                favoritesModel.saveFavorite(
                    name = name,
                    defaultName = request.defaultName,
                    label = label,
                    group = group,
                    lat = request.lat,
                    lng = request.lng,
                    onSaved = {
                        scope.launch {
                            snackbarHostState.showSnackbar("Đã lưu địa điểm yêu thích.")
                        }
                    }
                )
            }
        )
    }

    if (overlayState.showAddFavoritePicker && overlayState.pendingSave == null) {
        val presetLabel = overlayState.addFavoritePresetLabel
        PlacePickerSheet(
            title = if (presetLabel != null) {
                "Chọn địa điểm cho $presetLabel"
            } else {
                "Thêm địa điểm yêu thích"
            },
            favorites = favoritesState.places,
            stations = stations,
            currentLocation = null,
            onPick = { picked ->
                overlayState.showAddFavoritePicker = false
                overlayState.pendingSave = SaveFavoriteRequest(
                    defaultName = picked.name,
                    initialLabel = presetLabel,
                    lat = picked.lat,
                    lng = picked.lng
                )
            },
            onDismiss = {
                overlayState.showAddFavoritePicker = false
                overlayState.addFavoritePresetLabel = null
            },
            onPickOnMap = {
                overlayState.showAddFavoritePicker = false
                overlayState.showAddFavoriteMapPin = true
            },
            onSearchAddress = {
                overlayState.showAddFavoritePicker = false
                placeSearchModel.reset()
                overlayState.showAddFavoriteAddressSearch = true
            }
        )
    } else if (overlayState.showAddFavoriteAddressSearch && overlayState.pendingSave == null) {
        PlaceSearchSheet(
            state = placeSearchState,
            onQueryChange = placeSearchModel::updateQuery,
            onSearch = { placeSearchModel.submitSearch() },
            onCancel = placeSearchModel::cancelSearch,
            onSelect = { picked ->
                overlayState.showAddFavoriteAddressSearch = false
                overlayState.pendingSave = SaveFavoriteRequest(
                    defaultName = picked.name,
                    initialLabel = overlayState.addFavoritePresetLabel,
                    lat = picked.lat,
                    lng = picked.lng
                )
            },
            onDismiss = {
                overlayState.showAddFavoriteAddressSearch = false
                overlayState.addFavoritePresetLabel = null
            }
        )
    } else if (!overlayState.hasActiveSheet && !suppressConflictDialog) {
        favoritesState.pendingConflict?.let { conflict ->
            ReservedLabelConflictDialog(
                conflict = conflict,
                onConfirm = favoritesModel::confirmPendingConflict,
                onDismiss = favoritesModel::dismissPendingConflict
            )
        }
    }
}
