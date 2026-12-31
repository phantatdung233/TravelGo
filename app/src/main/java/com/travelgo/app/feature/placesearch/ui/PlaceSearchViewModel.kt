package com.travelgo.app.feature.placesearch.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

const val DEFAULT_PLACE_SEARCH_DEBOUNCE_MS = 500L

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
    private val geocodingProvider: GeocodingProvider,
    private val ioDispatcher: CoroutineDispatcher,
    private val debounceMillis: Long = DEFAULT_PLACE_SEARCH_DEBOUNCE_MS
) : ViewModel() {

    @Inject
    constructor(geocodingProvider: GeocodingProvider) : this(
        geocodingProvider = geocodingProvider,
        ioDispatcher = Dispatchers.IO,
        debounceMillis = DEFAULT_PLACE_SEARCH_DEBOUNCE_MS
    )

    private val mutableState = MutableStateFlow(PlaceSearchUiState())
    val state = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private var requestVersion: Long = 0L

    fun updateQuery(value: String, near: LatLng? = null) {
        searchJob?.cancel()
        val reqId = ++requestVersion
        val trimmed = value.trim()
        if (trimmed.length < GEOCODE_MIN_QUERY_LENGTH) {
            mutableState.update {
                it.copy(
                    query = value,
                    status = PlaceSearchStatus.Idle,
                    showStaleResults = false
                )
            }
            return
        }
        mutableState.update {
            it.copy(
                query = value,
                status = PlaceSearchStatus.Loading,
                showStaleResults = false
            )
        }
        launchSearch(submittedQuery = trimmed, near = near, reqId = reqId, applyDebounce = true)
    }

    fun reset(initialQuery: String = "") {
        searchJob?.cancel()
        requestVersion++
        mutableState.value = PlaceSearchUiState(query = initialQuery.trim())
    }

    fun cancelSearch() {
        searchJob?.cancel()
        requestVersion++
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

        searchJob?.cancel()
        val reqId = ++requestVersion
        mutableState.update {
            it.copy(
                status = PlaceSearchStatus.Loading,
                showStaleResults = false
            )
        }
        launchSearch(submittedQuery = submittedQuery, near = near, reqId = reqId, applyDebounce = false)
    }

    private fun launchSearch(
        submittedQuery: String,
        near: LatLng?,
        reqId: Long,
        applyDebounce: Boolean
    ) {
        searchJob = viewModelScope.launch {
            if (applyDebounce && debounceMillis > 0L) {
                delay(debounceMillis)
            }
            ensureActive()
            if (reqId != requestVersion) return@launch

            val result = try {
                withContext(ioDispatcher) {
                    geocodingProvider.search(submittedQuery, near)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Error(GeocodeErrorKind.Network)
            }

            ensureActive()
            if (reqId != requestVersion) return@launch

            mutableState.update { current ->
                when (result) {
                    is GeocodeResult.Ok -> {
                        val capped = result.items
                            .filterNot { it.outOfServiceArea }
                            .take(GEOCODE_MAX_RESULTS)
                        if (capped.isEmpty()) {
                            current.copy(
                                status = PlaceSearchStatus.Empty,
                                lastSuccessItems = emptyList(),
                                showStaleResults = false
                            )
                        } else {
                            current.copy(
                                status = PlaceSearchStatus.Success(capped),
                                lastSuccessItems = capped,
                                showStaleResults = false
                            )
                        }
                    }
                    GeocodeResult.Empty -> current.copy(
                        status = PlaceSearchStatus.Empty,
                        lastSuccessItems = emptyList(),
                        showStaleResults = false
                    )
                    is GeocodeResult.Error -> {
                        val showStale = result.kind == GeocodeErrorKind.Network &&
                            current.lastSuccessItems.isNotEmpty()
                        current.copy(
                            status = PlaceSearchStatus.Error(result.kind),
                            showStaleResults = showStale
                        )
                    }
                }
            }
        }
    }
}
