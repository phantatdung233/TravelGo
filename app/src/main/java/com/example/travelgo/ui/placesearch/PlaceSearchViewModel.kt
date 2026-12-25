package com.example.travelgo.ui.placesearch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.GEOCODE_MAX_RESULTS
import com.example.travelgo.domain.GEOCODE_MIN_QUERY_LENGTH
import com.example.travelgo.domain.GeocodeErrorKind
import com.example.travelgo.domain.GeocodePlace
import com.example.travelgo.domain.GeocodeResult
import com.example.travelgo.domain.GeocodingProvider
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val staleResultsBanner: String? = null
) {
    val canSubmit: Boolean
        get() = query.trim().length >= GEOCODE_MIN_QUERY_LENGTH &&
            status !is PlaceSearchStatus.Loading
}

class PlaceSearchViewModel(
    private val geocodingProvider: GeocodingProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val mutableState = MutableStateFlow(PlaceSearchUiState())
    val state = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private var requestVersion: Long = 0L

    fun updateQuery(value: String) {
        // ADR-0006: tuyệt đối không gọi mạng khi người dùng đang gõ.
        mutableState.update { it.copy(query = value) }
    }

    fun reset(initialQuery: String = "") {
        searchJob?.cancel()
        requestVersion++
        mutableState.value = PlaceSearchUiState(query = initialQuery.trim())
    }

    fun submitSearch(near: LatLng? = null) {
        val submittedQuery = mutableState.value.query.trim()
        if (submittedQuery.length < GEOCODE_MIN_QUERY_LENGTH) return

        searchJob?.cancel()
        val reqId = ++requestVersion
        mutableState.update {
            it.copy(
                status = PlaceSearchStatus.Loading,
                staleResultsBanner = null
            )
        }

        searchJob = viewModelScope.launch {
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
                        val capped = result.items.take(GEOCODE_MAX_RESULTS)
                        if (capped.isEmpty()) {
                            current.copy(
                                status = PlaceSearchStatus.Empty,
                                lastSuccessItems = emptyList(),
                                staleResultsBanner = null
                            )
                        } else {
                            current.copy(
                                status = PlaceSearchStatus.Success(capped),
                                lastSuccessItems = capped,
                                staleResultsBanner = null
                            )
                        }
                    }
                    GeocodeResult.Empty -> current.copy(
                        status = PlaceSearchStatus.Empty,
                        lastSuccessItems = emptyList(),
                        staleResultsBanner = null
                    )
                    is GeocodeResult.Error -> {
                        val banner = if (result.kind == GeocodeErrorKind.Network &&
                            current.lastSuccessItems.isNotEmpty()
                        ) {
                            STALE_RESULTS_BANNER
                        } else {
                            null
                        }
                        current.copy(
                            status = PlaceSearchStatus.Error(result.kind),
                            staleResultsBanner = banner
                        )
                    }
                }
            }
        }
    }

    companion object {
        const val STALE_RESULTS_BANNER: String = "Đang dùng kết quả đã lưu"
    }
}
