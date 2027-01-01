package com.travelgo.app.core.location

import android.Manifest
import android.app.Application
import android.content.Intent
import android.location.LocationManager
import android.net.ConnectivityManager
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlatformObserversTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun openAppDetailsSettingsAddsNewTaskFlagForNonActivityContext() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.openAppDetailsSettings()

        val started = shadowOf(app).nextStartedActivity
        assertNotNull(started)
        assertTrue((started.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }

    @Test
    fun observeLocationUpdatesInvokesPermissionRevokedOnceWhenAlreadyResumedWithoutPermission() {
        var revokedCount = 0

        compose.setContent {
            ObserveLocationUpdates(
                enabled = true,
                onLocation = {},
                onPermissionRevoked = { revokedCount++ }
            )
        }
        compose.waitForIdle()

        assertEquals(1, revokedCount)
    }

    @Test
    fun observeLocationUpdatesReportsUnavailableImmediatelyWhenNoProvidersRegistered() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val manager = app.getSystemService(LocationManager::class.java)
        val shadowManager = shadowOf(manager)
        shadowManager.removeProvider(LocationManager.GPS_PROVIDER)
        shadowManager.removeProvider(LocationManager.NETWORK_PROVIDER)

        var unavailableCount = 0
        compose.setContent {
            ObserveLocationUpdates(
                enabled = true,
                onLocation = {},
                timeoutMillis = 15_000L,
                onUnavailable = { unavailableCount++ }
            )
        }
        compose.waitForIdle()

        assertEquals(1, unavailableCount)
    }

    @Test
    fun observeNetworkConnectivityDispatchesCallbacksOnMainThreadAndUnregistersOnDispose() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val connectivity = app.getSystemService(ConnectivityManager::class.java)
        val shadowConnectivity = shadowOf(connectivity)
        val callbackThreads = mutableListOf<Boolean>()
        var show by mutableStateOf(true)

        compose.setContent {
            if (show) {
                ObserveNetworkConnectivity(
                    onOnlineChanged = {
                        callbackThreads += (Looper.myLooper() == Looper.getMainLooper())
                    }
                )
            }
        }
        compose.waitForIdle()

        val registeredCallbacks = shadowConnectivity.networkCallbacks
        assertEquals(1, registeredCallbacks.size)
        val activeNetwork = connectivity.activeNetwork
        if (activeNetwork != null) {
            val worker = Thread {
                registeredCallbacks.first().onAvailable(activeNetwork)
            }
            worker.start()
            worker.join()
            shadowOf(Looper.getMainLooper()).idle()
        }

        assertTrue(callbackThreads.isNotEmpty())
        assertTrue(callbackThreads.all { it })

        compose.runOnIdle { show = false }
        compose.waitForIdle()
        assertTrue(shadowConnectivity.networkCallbacks.isEmpty())
    }
}
