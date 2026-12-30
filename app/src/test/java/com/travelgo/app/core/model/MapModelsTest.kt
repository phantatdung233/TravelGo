package com.travelgo.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapModelsTest {
    @Test
    fun emptyPointsPreserveExistingCamera() {
        assertNull(computeCameraBounds(emptyList()))
    }

    @Test
    fun oneOrRepeatedPointUsesZoom16() {
        val point = LatLng(10.7769, 106.7009)
        for (points in listOf(listOf(point), List(3) { point })) {
            val bounds = computeCameraBounds(points)!!
            assertEquals(16.0, bounds.fixedZoom!!, 0.0)
            assertEquals(point, bounds.center)
        }
    }

    @Test
    fun spreadPointsUseTheirExtremes() {
        val bounds = computeCameraBounds(
            listOf(
                LatLng(10.0, 105.0), LatLng(12.0, 107.0), LatLng(11.0, 106.0)
            )
        )!!
        assertEquals(10.0, bounds.south, 0.0)
        assertEquals(12.0, bounds.north, 0.0)
        assertEquals(105.0, bounds.west, 0.0)
        assertEquals(107.0, bounds.east, 0.0)
        assertNull(bounds.fixedZoom)
    }

    @Test
    fun collinearPointsAreNotTreatedAsOnePoint() {
        assertNull(computeCameraBounds(listOf(LatLng(10.0, 105.0), LatLng(10.0, 107.0)))!!.fixedZoom)
    }

    @Test
    fun permissionMappingHandlesFirstRequestDenialAndSettingsReturn() {
        assertEquals(LocationPermissionState.Denied, resolveLocationPermission(false, false, false))
        assertEquals(LocationPermissionState.Denied, resolveLocationPermission(false, true, true))
        assertEquals(LocationPermissionState.PermanentlyDenied, resolveLocationPermission(false, true, false))
        assertEquals(LocationPermissionState.Granted, resolveLocationPermission(true, true, false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidCoordinatesAreRejected() {
        computeCameraBounds(listOf(LatLng(Double.NaN, 106.0)))
    }
}
