package com.example.travelgo.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.FavoriteGroup
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.OTHER_GROUP
import com.example.travelgo.domain.RESERVED_FAVORITE_LABELS
import com.example.travelgo.domain.findReservedLabelConflict
import com.example.travelgo.domain.groupFavoritePlaces
import com.example.travelgo.domain.normalizeFavoriteGroup
import com.example.travelgo.domain.normalizeFavoriteLabel
import com.example.travelgo.domain.resolveFavoriteName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FavoritesUiState {
    data object Loading : FavoritesUiState
    data object Empty : FavoritesUiState
    data class Error(val message: String) : FavoritesUiState
    data class Success(
        val places: List<FavoritePlace>,
        val groups: List<FavoriteGroup>,
        val customLabels: List<String>
    ) : FavoritesUiState
}

sealed interface PendingFavoriteAction {
    data class Save(
        val name: String,
        val defaultName: String,
        val label: String?,
        val group: String?,
        val lat: Double,
        val lng: Double
    ) : PendingFavoriteAction

    data class Update(
        val place: FavoritePlace,
        val defaultName: String
    ) : PendingFavoriteAction

    data class AssignLabel(
        val placeId: Long,
        val label: String?
    ) : PendingFavoriteAction
}

data class LabelConflict(
    val label: String,
    val existingPlaceName: String,
    val newPlaceName: String,
    val action: PendingFavoriteAction
)

data class FavoritesScreenState(
    val status: FavoritesUiState = FavoritesUiState.Loading,
    val pendingConflict: LabelConflict? = null,
    val actionError: String? = null
) {
    val places: List<FavoritePlace>
        get() = (status as? FavoritesUiState.Success)?.places.orEmpty()

    val customLabels: List<String>
        get() = (status as? FavoritesUiState.Success)?.customLabels.orEmpty()
}

class FavoritesViewModel(
    private val repository: FavoritesRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(FavoritesScreenState())
    val state = mutableState.asStateFlow()

    private var observeJob: Job? = null
    private var lastSavedCallback: (() -> Unit)? = null

    init {
        observeFavorites()
    }

    fun retry() {
        observeFavorites()
    }

    private fun observeFavorites() {
        observeJob?.cancel()
        mutableState.update { it.copy(status = FavoritesUiState.Loading) }
        observeJob = viewModelScope.launch {
            try {
                repository.observeAll().collect { places ->
                    val status = if (places.isEmpty()) {
                        FavoritesUiState.Empty
                    } else {
                        val customLabels = places.mapNotNull { normalizeFavoriteLabel(it.label) }
                            .filter { it !in RESERVED_FAVORITE_LABELS }
                            .distinct()
                            .sorted()
                        FavoritesUiState.Success(
                            places = places,
                            groups = groupFavoritePlaces(places),
                            customLabels = customLabels
                        )
                    }
                    mutableState.update { it.copy(status = status) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(status = FavoritesUiState.Error("Không đọc được danh sách địa điểm yêu thích."))
                }
            }
        }
    }

    fun saveFavorite(
        name: String,
        defaultName: String,
        label: String?,
        group: String?,
        lat: Double,
        lng: Double,
        onSaved: (() -> Unit)? = null
    ) {
        val resolvedName = resolveFavoriteName(name, defaultName, lat, lng)
        val normalizedLabel = normalizeFavoriteLabel(label)
        val normalizedGroup = normalizeFavoriteGroup(group)
        val conflict = findReservedLabelConflict(currentPlaces(), normalizedLabel)
        val action = PendingFavoriteAction.Save(
            name = resolvedName,
            defaultName = defaultName,
            label = normalizedLabel,
            group = normalizedGroup,
            lat = lat,
            lng = lng
        )
        if (conflict != null && normalizedLabel != null) {
            lastSavedCallback = onSaved
            mutableState.update {
                it.copy(
                    pendingConflict = LabelConflict(
                        label = normalizedLabel,
                        existingPlaceName = conflict.name,
                        newPlaceName = resolvedName,
                        action = action
                    )
                )
            }
            return
        }
        executeAction(action, onSaved)
    }

    fun updateFavorite(
        place: FavoritePlace,
        defaultName: String = place.name,
        onSaved: (() -> Unit)? = null
    ) {
        val resolvedName = resolveFavoriteName(place.name, defaultName, place.lat, place.lng)
        val normalizedLabel = normalizeFavoriteLabel(place.label)
        val normalizedGroup = normalizeFavoriteGroup(place.group)
        val updatedPlace = place.copy(
            name = resolvedName,
            label = normalizedLabel,
            group = normalizedGroup
        )
        val conflict = findReservedLabelConflict(
            places = currentPlaces(),
            label = normalizedLabel,
            excludePlaceId = updatedPlace.id
        )
        val action = PendingFavoriteAction.Update(updatedPlace, defaultName)
        if (conflict != null && normalizedLabel != null) {
            lastSavedCallback = onSaved
            mutableState.update {
                it.copy(
                    pendingConflict = LabelConflict(
                        label = normalizedLabel,
                        existingPlaceName = conflict.name,
                        newPlaceName = resolvedName,
                        action = action
                    )
                )
            }
            return
        }
        executeAction(action, onSaved)
    }

    fun assignLabel(placeId: Long, label: String?) {
        val normalizedLabel = normalizeFavoriteLabel(label)
        val target = currentPlaces().firstOrNull { it.id == placeId } ?: return
        val conflict = findReservedLabelConflict(
            places = currentPlaces(),
            label = normalizedLabel,
            excludePlaceId = placeId
        )
        val action = PendingFavoriteAction.AssignLabel(placeId, normalizedLabel)
        if (conflict != null && normalizedLabel != null) {
            lastSavedCallback = null
            mutableState.update {
                it.copy(
                    pendingConflict = LabelConflict(
                        label = normalizedLabel,
                        existingPlaceName = conflict.name,
                        newPlaceName = target.name,
                        action = action
                    )
                )
            }
            return
        }
        executeAction(action, null)
    }

    fun moveToGroup(place: FavoritePlace, group: String?) {
        val normalized = normalizeFavoriteGroup(group)?.takeUnless { it == OTHER_GROUP }
        updateFavorite(place.copy(group = normalized), defaultName = place.name)
    }

    fun confirmPendingConflict() {
        val conflict = mutableState.value.pendingConflict ?: return
        val callback = lastSavedCallback
        lastSavedCallback = null
        mutableState.update { it.copy(pendingConflict = null) }
        executeAction(conflict.action, callback)
    }

    fun dismissPendingConflict() {
        lastSavedCallback = null
        mutableState.update { it.copy(pendingConflict = null) }
    }

    fun deleteFavorite(id: Long) {
        viewModelScope.launch {
            try {
                repository.delete(id)
                mutableState.update { it.copy(actionError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(actionError = "Không xoá được địa điểm yêu thích.") }
            }
        }
    }

    fun clearActionError() {
        mutableState.update { it.copy(actionError = null) }
    }

    private fun currentPlaces(): List<FavoritePlace> = mutableState.value.places

    private fun executeAction(action: PendingFavoriteAction, onSaved: (() -> Unit)?) {
        viewModelScope.launch {
            try {
                when (action) {
                    is PendingFavoriteAction.Save -> repository.save(
                        name = action.name,
                        defaultName = action.defaultName,
                        label = action.label,
                        group = action.group,
                        lat = action.lat,
                        lng = action.lng
                    )
                    is PendingFavoriteAction.Update -> repository.update(action.place)
                    is PendingFavoriteAction.AssignLabel ->
                        repository.assignReservedLabel(action.placeId, action.label)
                }
                mutableState.update { it.copy(actionError = null) }
                onSaved?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(actionError = "Không lưu được địa điểm yêu thích.") }
            }
        }
    }
}
