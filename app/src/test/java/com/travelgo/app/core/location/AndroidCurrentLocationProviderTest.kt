package com.travelgo.app.core.location

import android.Manifest
import android.app.Application
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.domain.LocationResult
import kotlinx.coroutines.runBlocking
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
class AndroidCurrentLocationProviderTest {

    @Test
    fun hasLocationPermissionReflectsRuntimeGrantState() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertFalse(app.hasLocationPermission())
        assertFalse(hasLocationPermission(app))

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertTrue(app.hasLocationPermission())
        assertTrue(hasLocationPermission(app))
    }

    @Test
    fun requestFreshLocationReturnsUnavailableImmediatelyWhenProvidersDisabled() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val manager = app.getSystemService(LocationManager::class.java)
        val shadowManager = shadowOf(manager)
        shadowManager.setProviderEnabled(LocationManager.GPS_PROVIDER, false)
        shadowManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, false)

        val provider = AndroidCurrentLocationProvider(context = app, timeoutMillis = 15_000L)
        val result = provider.requestFreshLocation()

        assertEquals(LocationResult.Unavailable, result)
    }
}
