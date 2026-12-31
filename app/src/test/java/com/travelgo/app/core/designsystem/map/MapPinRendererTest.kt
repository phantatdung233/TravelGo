package com.travelgo.app.core.designsystem.map

import android.app.Application
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapPinRendererTest {

    @Test
    fun gpsLocationBitmapDrawsPersonGlyphInsideBlueMedallion() {
        val size = 144
        val halo = Color.argb(51, 25, 118, 210)
        val haloStroke = Color.argb(107, 25, 118, 210)
        val ring = Color.WHITE
        val core = Color.rgb(25, 118, 210)
        val shadow = Color.argb(61, 22, 29, 23)

        val bitmap = cachedGpsLocationBitmap(
            haloColor = halo,
            haloStrokeColor = haloStroke,
            ringColor = ring,
            coreColor = core,
            shadowColor = shadow,
            sizePx = size
        )

        assertEquals(size, bitmap.width)
        assertEquals(size, bitmap.height)

        val cx = size / 2
        val cy = size / 2
        val r = size * 0.255f
        val u = r * 0.78f

        // Đầu và thân hình con người màu trắng nằm bên trong huy hiệu xanh
        val headY = (cy - u * 0.62f).toInt()
        val torsoY = (cy + u * 0.05f).toInt()
        assertEquals("Expected white person head pixel at ($cx, $headY)", ring, bitmap.getPixel(cx, headY))
        assertEquals("Expected white person torso pixel at ($cx, $torsoY)", ring, bitmap.getPixel(cx, torsoY))

        // Khoảng trống giữa hai chân vẫn giữ màu xanh của huy hiệu (tách rõ 2 chân)
        val betweenLegsY = (cy + u * 0.60f).toInt()
        assertEquals("Expected medallion blue gap between legs at ($cx, $betweenLegsY)", core, bitmap.getPixel(cx, betweenLegsY))

        // Vòng ngoài trắng và vòng sáng định vị đều được vẽ
        val outerRingX = (cx + size * 0.28f).toInt()
        assertEquals("Expected white outer ring pixel", ring, bitmap.getPixel(outerRingX, cy))
        val haloPixel = bitmap.getPixel((cx + size * 0.40f).toInt(), cy)
        assertTrue("Expected translucent halo pixel alpha > 0", Color.alpha(haloPixel) > 0)
    }
}
