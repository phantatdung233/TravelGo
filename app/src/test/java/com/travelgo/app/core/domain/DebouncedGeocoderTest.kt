package com.travelgo.app.core.domain

import com.travelgo.app.core.model.AddressSearchState
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebouncedGeocoderTest {

    private fun place(index: Int, outOfArea: Boolean = false) = GeocodePlace(
        shortName = "Place $index",
        fullAddress = "Place $index, TP.HCM",
        secondaryAddress = "TP.HCM",
        location = LatLng(10.77 + index * 0.001, 106.70),
        type = "road",
        outOfServiceArea = outOfArea
    )

    @Test
    fun shortQueryEmitsIdleWithoutCallingProvider() = runBlocking {
        var calls = 0
        val provider = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult {
                calls++
                return GeocodeResult.Empty
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val geocoder = DebouncedGeocoder(
                provider = provider,
                scope = scope,
                ioDispatcher = Dispatchers.Unconfined,
                debounceMillis = 0L
            )
            val states = mutableListOf<AddressSearchState>()
            geocoder.search("ab", nearProvider = { null }, onState = { states += it })

            assertEquals(listOf(AddressSearchState.Idle), states)
            assertEquals(0, calls)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun filtersOutOfAreaAndCapsResultsToGeocodeMax() = runBlocking {
        val items = (1..8).map { idx -> place(idx, outOfArea = idx == 2) }
        val provider = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult = GeocodeResult.Ok(items)
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val geocoder = DebouncedGeocoder(
                provider = provider,
                scope = scope,
                ioDispatcher = Dispatchers.Unconfined,
                debounceMillis = 0L
            )
            val states = mutableListOf<AddressSearchState>()
            geocoder.search("ben thanh", nearProvider = { LatLng(10.77, 106.70) }, onState = { states += it })

            assertEquals(AddressSearchState.Loading, states.first())
            val success = states.last() as AddressSearchState.Success
            assertEquals(GEOCODE_MAX_RESULTS, success.items.size)
            assertTrue(success.items.none { it.outOfServiceArea })
            assertEquals(listOf("Place 1", "Place 3", "Place 4", "Place 5", "Place 6"), success.items.map { it.shortName })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun debouncedSearchCancelsSupersededRequestAndHandlesExceptions() = runBlocking {
        val seenQueries = mutableListOf<String>()
        val provider = object : GeocodingProvider {
            override suspend fun search(query: String, near: LatLng?): GeocodeResult {
                seenQueries += query
                if (query == "boom") throw IllegalStateException("network failure")
                return GeocodeResult.Ok(listOf(place(1)))
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val geocoder = DebouncedGeocoder(
                provider = provider,
                scope = scope,
                ioDispatcher = Dispatchers.Default,
                debounceMillis = 40L
            )
            val states = mutableListOf<AddressSearchState>()
            geocoder.search("first query", nearProvider = { null }, onState = { states += it })
            geocoder.search("boom", nearProvider = { null }, onState = { states += it })
            delay(120L)

            assertEquals(listOf("boom"), seenQueries)
            assertEquals(AddressSearchState.Error(GeocodeErrorKind.Network), states.last())
        } finally {
            scope.cancel()
        }
    }
}
