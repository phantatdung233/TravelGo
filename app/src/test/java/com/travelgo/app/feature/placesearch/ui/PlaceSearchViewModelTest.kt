package com.travelgo.app.feature.placesearch.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.LatLng
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlaceSearchViewModelTest {

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    private val samplePlace = GeocodePlace(
        shortName = "Chợ Bến Thành",
        fullAddress = "Chợ Bến Thành, Quận 1, TP.HCM",
        secondaryAddress = "Quận 1, TP.HCM",
        location = LatLng(10.7725, 106.6980),
        type = "market",
        outOfServiceArea = false
    )

    private class FakeGeocodingProvider(
        var handler: suspend (String, LatLng?) -> GeocodeResult
    ) : GeocodingProvider {
        var calls: Int = 0
        override suspend fun search(query: String, near: LatLng?): GeocodeResult {
            calls++
            return handler(query, near)
        }
    }

    @Test
    fun typingNeverCallsProviderAndShortQueryDisablesSubmit() {
        val fake = FakeGeocodingProvider { _, _ -> GeocodeResult.Empty }
        val vm = PlaceSearchViewModel(fake, ioDispatcher = Dispatchers.Unconfined)

        vm.updateQuery("a")
        vm.updateQuery("ab")
        idleMain()
        assertFalse(vm.state.value.canSubmit)
        vm.submitSearch()
        idleMain()
        assertEquals(0, fake.calls)

        vm.updateQuery("cho ben thanh")
        idleMain()
        assertTrue(vm.state.value.canSubmit)
        assertEquals(0, fake.calls)
        assertEquals(PlaceSearchStatus.Idle, vm.state.value.status)
    }

    @Test
    fun submitTransitionsThroughSuccessEmptyAndErrorStates() {
        var next: GeocodeResult = GeocodeResult.Ok(listOf(samplePlace))
        val fake = FakeGeocodingProvider { _, _ -> next }
        val vm = PlaceSearchViewModel(fake, ioDispatcher = Dispatchers.Unconfined)

        vm.updateQuery("cho ben thanh")
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Success(listOf(samplePlace)), vm.state.value.status)
        assertEquals(listOf(samplePlace), vm.state.value.lastSuccessItems)

        next = GeocodeResult.Empty
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Empty, vm.state.value.status)
        assertTrue(vm.state.value.lastSuccessItems.isEmpty())

        next = GeocodeResult.Error(GeocodeErrorKind.Server)
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Error(GeocodeErrorKind.Server), vm.state.value.status)

        next = GeocodeResult.Error(GeocodeErrorKind.Timeout)
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Error(GeocodeErrorKind.Timeout), vm.state.value.status)
    }

    @Test
    fun offlineErrorAfterPriorSuccessPreservesItemsAndShowsStaleBanner() {
        var next: GeocodeResult = GeocodeResult.Ok(listOf(samplePlace))
        val fake = FakeGeocodingProvider { _, _ -> next }
        val vm = PlaceSearchViewModel(fake, ioDispatcher = Dispatchers.Unconfined)

        vm.updateQuery("cho ben thanh")
        vm.submitSearch()
        idleMain()
        assertFalse(vm.state.value.showStaleResults)

        next = GeocodeResult.Error(GeocodeErrorKind.Network)
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Error(GeocodeErrorKind.Network), vm.state.value.status)
        assertEquals("cho ben thanh", vm.state.value.query)
        assertEquals(listOf(samplePlace), vm.state.value.lastSuccessItems)
        assertTrue(vm.state.value.showStaleResults)
    }

    @Test
    fun cancelSearchStopsLoadingKeepsQueryAndIgnoresLateResponse() {
        val pending = CompletableDeferred<GeocodeResult>()
        val fake = FakeGeocodingProvider { _, _ -> pending.await() }
        val vm = PlaceSearchViewModel(fake, ioDispatcher = Dispatchers.Unconfined)

        vm.updateQuery("cho ben thanh")
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Loading, vm.state.value.status)

        vm.cancelSearch()
        assertEquals(PlaceSearchStatus.Idle, vm.state.value.status)
        assertEquals("cho ben thanh", vm.state.value.query)

        pending.complete(GeocodeResult.Ok(listOf(samplePlace)))
        idleMain()
        assertEquals(PlaceSearchStatus.Idle, vm.state.value.status)
    }

    @Test
    fun newSubmitCancelsPreviousInFlightRequest() {
        val first = CompletableDeferred<GeocodeResult>()
        val second = CompletableDeferred<GeocodeResult>()
        var count = 0
        val fake = FakeGeocodingProvider { _, _ ->
            count++
            if (count == 1) first.await() else second.await()
        }
        val vm = PlaceSearchViewModel(fake, ioDispatcher = Dispatchers.Unconfined)

        vm.updateQuery("cho ben thanh")
        vm.submitSearch()
        idleMain()
        assertEquals(PlaceSearchStatus.Loading, vm.state.value.status)

        vm.updateQuery("bach khoa")
        vm.submitSearch()
        idleMain()

        val secondPlace = samplePlace.copy(shortName = "Đại học Bách Khoa")
        second.complete(GeocodeResult.Ok(listOf(secondPlace)))
        idleMain()
        first.complete(GeocodeResult.Ok(listOf(samplePlace)))
        idleMain()

        assertEquals(PlaceSearchStatus.Success(listOf(secondPlace)), vm.state.value.status)
    }
}
