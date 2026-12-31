package com.travelgo.app.core.domain

import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DEFAULT_ADDRESS_DEBOUNCE_MS: Long = 500L

class DebouncedGeocoder(
    private val provider: GeocodingProvider,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val debounceMillis: Long = DEFAULT_ADDRESS_DEBOUNCE_MS
) {
    private var job: Job? = null
    private var requestVersion: Long = 0L

    fun prepareSearch(query: String): AddressSearchState {
        job?.cancel()
        job = null
        requestVersion++
        return if (query.trim().length < GEOCODE_MIN_QUERY_LENGTH) {
            AddressSearchState.Idle
        } else {
            AddressSearchState.Loading
        }
    }

    fun search(
        query: String,
        nearProvider: () -> LatLng?,
        applyDebounce: Boolean = true,
        emitInitialState: Boolean = true,
        onState: (AddressSearchState) -> Unit
    ) {
        val initial = prepareSearch(query)
        if (emitInitialState) {
            onState(initial)
        }
        if (initial == AddressSearchState.Idle) {
            return
        }
        val reqId = requestVersion
        val trimmed = query.trim()
        job = scope.launch {
            if (applyDebounce && debounceMillis > 0L) {
                delay(debounceMillis)
            }
            ensureActive()
            if (reqId != requestVersion) return@launch

            val near = nearProvider()
            val result = try {
                withContext(ioDispatcher) {
                    provider.search(trimmed, near)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                GeocodeResult.Error(GeocodeErrorKind.Network)
            }

            ensureActive()
            if (reqId != requestVersion) return@launch

            onState(result.toAddressSearchState())
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        requestVersion++
    }
}

private fun GeocodeResult.toAddressSearchState(): AddressSearchState = when (this) {
    is GeocodeResult.Ok -> {
        val capped = items
            .filterNot { it.outOfServiceArea }
            .take(GEOCODE_MAX_RESULTS)
        if (capped.isEmpty()) AddressSearchState.Empty else AddressSearchState.Success(capped)
    }
    GeocodeResult.Empty -> AddressSearchState.Empty
    is GeocodeResult.Error -> AddressSearchState.Error(kind)
}
