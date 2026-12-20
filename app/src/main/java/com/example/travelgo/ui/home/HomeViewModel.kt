package com.example.travelgo.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.commutePair
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val initializing: Boolean = true,
    val location: LatLng? = null,
    val tileError: Boolean = false,
    val commutePair: Pair<FavoritePlace, FavoritePlace>? = null
) {
    val previewCenter: LatLng
        get() = location ?: LatLng(10.7769, 106.7009)
}

class HomeViewModel(
    favoritesRepository: FavoritesRepository? = null
) : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state = mutableState.asStateFlow()

    init {
        favoritesRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeAll().collect { places ->
                        updateFavorites(places)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Nếu đọc yêu thích thất bại, ẩn cặp chip lộ trình quen thuộc thay vì crash trang chính.
                    mutableState.update { it.copy(commutePair = null) }
                }
            }
        }
    }

    fun updateLocation(location: LatLng?) {
        mutableState.update { it.copy(initializing = false, location = location) }
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }

    fun updateFavorites(places: List<FavoritePlace>) {
        mutableState.update { it.copy(commutePair = commutePair(places)) }
    }
}
