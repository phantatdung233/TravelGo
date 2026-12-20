package com.example.travelgo.ui.home

import android.os.Looper
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.favorites.FakeFavoritesRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeViewModelTest {
    @Test fun usesDefaultCenterWithoutLocation() {
        val model = HomeViewModel()
        assertTrue(model.state.value.initializing)
        model.updateLocation(null)
        assertFalse(model.state.value.initializing)
        assertEquals(LatLng(10.7769, 106.7009), model.state.value.previewCenter)
    }

    @Test fun usesDeviceLocationAndFallsBackWhenItBecomesUnavailable() {
        val model = HomeViewModel()
        val location = LatLng(10.8, 106.7)
        model.updateLocation(location)
        assertEquals(location, model.state.value.previewCenter)
        model.updateLocation(null)
        assertEquals(LatLng(10.7769, 106.7009), model.state.value.previewCenter)
    }

    @Test fun observesCommutePairAndHidesWhenHomeIsDeleted() = runBlocking {
        val repo = FakeFavoritesRepository(
            listOf(
                FavoritePlace(1, "Nhà tôi", HOME_LABEL, null, 10.7, 106.6, 1),
                FavoritePlace(2, "Công ty", WORK_LABEL, null, 10.8, 106.7, 2)
            )
        )
        val model = HomeViewModel(repo)
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull(model.state.value.commutePair)
        assertEquals(1L, model.state.value.commutePair?.first?.id)
        assertEquals(2L, model.state.value.commutePair?.second?.id)

        repo.delete(1L)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(model.state.value.commutePair)
    }
}
