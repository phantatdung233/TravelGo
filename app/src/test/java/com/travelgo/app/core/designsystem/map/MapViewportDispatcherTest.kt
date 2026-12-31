package com.travelgo.app.core.designsystem.map

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MapViewportDispatcherTest {

    @Test
    fun clearBlocksLateEmitNowAndScheduleEmitUntilReactivated() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        ensureOsmdroidConfigured(app)
        val mapView = MapView(app).apply {
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(10.7721, 106.6983))
            layout(0, 0, 400, 600)
        }

        val emitted = mutableListOf<MapViewport>()
        val dispatcher = MapViewportDispatcher { { vp -> emitted += vp } }

        dispatcher.emitNow(mapView)
        assertEquals(1, emitted.size)

        dispatcher.clear()
        dispatcher.emitNow(mapView)
        dispatcher.scheduleEmit(mapView)
        shadowOf(Looper.getMainLooper()).idleFor(1_000L, TimeUnit.MILLISECONDS)
        assertEquals(1, emitted.size)

        dispatcher.activate()
        dispatcher.emitNow(mapView)
        assertEquals(2, emitted.size)
        mapView.onDetach()
    }
}
