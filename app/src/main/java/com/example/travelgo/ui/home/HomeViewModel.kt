package com.example.travelgo.ui.home

import androidx.lifecycle.ViewModel
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeUiState(
    val initializing: Boolean = true,
    val location: LatLng? = null,
    val tileError: Boolean = false
) {
    val previewCenter: LatLng
        get() = location ?: LatLng(10.7769, 106.7009)
}

class HomeViewModel : ViewModel() {
    private val mutableState = MutableStateFlow(HomeUiState())
    val state = mutableState.asStateFlow()

    fun updateLocation(location: LatLng?) {
        mutableState.update { it.copy(initializing = false, location = location) }
    }

    fun updateTileError(failed: Boolean) {
        mutableState.update { it.copy(tileError = failed) }
    }
}
