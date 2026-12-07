package com.example.travelgo.ui.home

import com.example.travelgo.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
