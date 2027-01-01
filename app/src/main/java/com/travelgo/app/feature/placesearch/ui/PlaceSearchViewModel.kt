package com.travelgo.app.feature.placesearch.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.DEFAULT_ADDRESS_DEBOUNCE_MS
import com.travelgo.app.core.domain.DebouncedGeocoder
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.LatLng
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

sealed interface PlaceSearchStatus {
    data object Idle : PlaceSearchStatus
    data object Loading : PlaceSearchStatus
    data object Empty : PlaceSearchStatus
    data class Success(val items: List<GeocodePlace>) : PlaceSearchStatus
    data class Error(val kind: GeocodeErrorKind) : PlaceSearchStatus
}

data class PlaceSearchUiState(
    val query: String = "",
    val status: PlaceSearchStatus = PlaceSearchStatus.Idle,
    val lastSuccessItems: List<GeocodePlace> = emptyList(),
    val showStaleResults: Boolean = false
) {
    val canSubmit: Boolean
        get() = query.trim().length >= GEOCODE_MIN_QUERY_LENGTH &&
            status !is PlaceSearchStatus.Loading
}

@HiltViewModel
class PlaceSearchViewModel(
    geocodingProvider: GeocodingProvider,
    ioDispatcher: CoroutineDispatcher,
    debounceMillis: Long = DEFAULT_ADDRESS_DEBOUNCE_MS
) : ViewModel() {

    @Inject
    constructor(geocodingProvider: GeocodingProvider) : this(
        geocodingProvider = geocodingProvider,
        ioDispatcher = Dispatchers.IO,
        debounceMillis = DEFAULT_ADDRESS_DEBOUNCE_MS
    )

    private val mutableState = MutableStateFlow(PlaceSearchUiState())
    val state = mutableState.asStateFlow()

    private val geocoder = DebouncedGeocoder(
        provider = geocodingProvider,
        scope = viewModelScope,
        ioDispatcher = ioDispatcher,
        debounceMillis = debounceMillis
    )

    fun updateQuery(value: String, near: LatLng? = null) {
        mutableState.update {
            it.copy(
                query = value,
                showStaleResults = false
            )
        }
        geocoder.search(
            query = value,
            nearProvider = { near },
            applyDebounce = true,
            onState = ::applyAddressState
        )
    }

    fun reset(initialQuery: String = "") {
        geocoder.cancel()
        mutableState.value = PlaceSearchUiState(query = initialQuery.trim())
    }

    fun cancelSearch() {
        geocoder.cancel()
        mutableState.update { current ->
            if (current.status is PlaceSearchStatus.Loading) {
                current.copy(status = PlaceSearchStatus.Idle)
            } else {
                current
            }
        }
    }

    fun submitSearch(near: LatLng? = null) {
        val submittedQuery = mutableState.value.query.trim()
        if (submittedQuery.length < GEOCODE_MIN_QUERY_LENGTH) return
        mutableState.update { it.copy(showStaleResults = false) }
        geocoder.search(
            query = submittedQuery,
            nearProvider = { near },
            applyDebounce = false,
            onState = ::applyAddressState
        )
    }

    private fun applyAddressState(addressState: AddressSearchState) {
        mutableState.update { current ->
            when (addressState) {
                AddressSearchState.Idle -> current.copy(
                    status = PlaceSearchStatus.Idle,
                    showStaleResults = false
                )
                AddressSearchState.Loading -> current.copy(
                    status = PlaceSearchStatus.Loading,
                    showStaleResults = false
                )
                AddressSearchState.Empty -> current.copy(
                    status = PlaceSearchStatus.Empty,
                    lastSuccessItems = emptyList(),
                    showStaleResults = false
                )
                is AddressSearchState.Success -> current.copy(
                    status = PlaceSearchStatus.Success(addressState.items),
                    lastSuccessItems = addressState.items,
                    showStaleResults = false
                )
                is AddressSearchState.Error -> current.copy(
                    status = PlaceSearchStatus.Error(addressState.kind),
                    showStaleResults = addressState.kind == GeocodeErrorKind.Network &&
                        current.lastSuccessItems.isNotEmpty()
                )
            }
        }
    }
}
