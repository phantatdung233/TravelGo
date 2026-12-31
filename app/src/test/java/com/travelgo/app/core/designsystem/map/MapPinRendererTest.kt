package com.travelgo.app.core.designsystem.map

import android.app.Application
import android.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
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

    @Test
    fun movingBusBitmapDrawsOutboundBlueAndReturnYellowWithWhiteBorderUprightBusAndCardinalArrows() {
        val size = 120
        val border = Color.WHITE
        val glyph = Color.WHITE
        val shadow = Color.argb(61, 22, 29, 23)
        val outboundBlue = RouteOutboundBlue.toArgb()
        val returnYellow = RouteReturnYellow.toArgb()

        val cx = size / 2
        val cy = size / 2
        val pointerProbe = (size * 0.37f).toInt()
        val borderProbe = (size * 0.295f).toInt()

        // Verify both colors (Outbound blue and Return yellow) and all 4 cardinal bearings (N/E/S/W)
        val cases = listOf(
            Triple(outboundBlue, 0f, "North"),
            Triple(outboundBlue, 90f, "East"),
            Triple(returnYellow, 180f, "South"),
            Triple(returnYellow, 270f, "West")
        )

        for ((fillColor, bearing, label) in cases) {
            val bitmap = cachedMovingBusBitmap(
                fillColor = fillColor,
                borderColor = border,
                glyphColor = glyph,
                shadowColor = shadow,
                bearingDegrees = bearing,
                sizePx = size
            )

            assertEquals(size, bitmap.width)
            assertEquals(size, bitmap.height)

            // Upright bus glyph in center stays oriented identically regardless of bearing:
            // roof/lower body in glyphColor, windshield in fillColor.
            val glyphRadius = size * 0.27f * 0.62f
            val roofY = (cy - glyphRadius * 0.72f).toInt()
            val windshieldY = (cy - glyphRadius * 0.30f).toInt()
            val lowerFrontY = (cy + glyphRadius * 0.25f).toInt()
            assertEquals(
                "Expected upright bus roof glyph pixel for $label",
                glyph,
                bitmap.getPixel(cx, roofY)
            )
            assertEquals(
                "Expected upright bus windshield fillColor pixel for $label",
                fillColor,
                bitmap.getPixel(cx, windshieldY)
            )
            assertEquals(
                "Expected upright bus lower front glyph pixel for $label",
                glyph,
                bitmap.getPixel(cx, lowerFrontY)
            )

            // Crisp white border on the side opposite the directional pointer
            val oppositeBorderPixel = when (bearing) {
                0f -> bitmap.getPixel(cx, cy + borderProbe)
                90f -> bitmap.getPixel(cx - borderProbe, cy)
                180f -> bitmap.getPixel(cx, cy - borderProbe)
                else -> bitmap.getPixel(cx + borderProbe, cy)
            }
            assertEquals("Expected crisp white border opposite $label arrow", border, oppositeBorderPixel)

            // Directional pointer triangle appears ONLY on the expected cardinal side
            val northPixel = bitmap.getPixel(cx, cy - pointerProbe)
            val eastPixel = bitmap.getPixel(cx + pointerProbe, cy)
            val southPixel = bitmap.getPixel(cx, cy + pointerProbe)
            val westPixel = bitmap.getPixel(cx - pointerProbe, cy)

            when (bearing) {
                0f -> {
                    assertEquals("Expected North arrow fillColor at 0°", fillColor, northPixel)
                    assertEquals("Expected no East arrow at 0°", 0, Color.alpha(eastPixel))
                    assertEquals("Expected no South arrow at 0°", 0, Color.alpha(southPixel))
                    assertEquals("Expected no West arrow at 0°", 0, Color.alpha(westPixel))
                }
                90f -> {
                    assertEquals("Expected East arrow fillColor at 90°", fillColor, eastPixel)
                    assertEquals("Expected no North arrow at 90°", 0, Color.alpha(northPixel))
                    assertEquals("Expected no South arrow at 90°", 0, Color.alpha(southPixel))
                    assertEquals("Expected no West arrow at 90°", 0, Color.alpha(westPixel))
                }
                180f -> {
                    assertEquals("Expected South arrow fillColor at 180°", fillColor, southPixel)
                    assertEquals("Expected no North arrow at 180°", 0, Color.alpha(northPixel))
                    assertEquals("Expected no East arrow at 180°", 0, Color.alpha(eastPixel))
                    assertEquals("Expected no West arrow at 180°", 0, Color.alpha(westPixel))
                }
                270f -> {
                    assertEquals("Expected West arrow fillColor at 270°", fillColor, westPixel)
                    assertEquals("Expected no North arrow at 270°", 0, Color.alpha(northPixel))
                    assertEquals("Expected no East arrow at 270°", 0, Color.alpha(eastPixel))
                    assertEquals("Expected no South arrow at 270°", 0, Color.alpha(southPixel))
                }
            }
        }
    }

    @Test
    fun movingBusBitmapQuantizesBearingTo5DegreeCacheSteps() {
        val size = 96
        val fill = RouteOutboundBlue.toArgb()
        val border = Color.WHITE
        val glyph = Color.WHITE
        val shadow = Color.argb(61, 22, 29, 23)

        val at89 = cachedMovingBusBitmap(fill, border, glyph, shadow, 89f, size)
        val at90 = cachedMovingBusBitmap(fill, border, glyph, shadow, 90f, size)
        val at91 = cachedMovingBusBitmap(fill, border, glyph, shadow, 91f, size)
        val at95 = cachedMovingBusBitmap(fill, border, glyph, shadow, 95f, size)

        assertSame("89° should quantize to 90° cache bucket", at90, at89)
        assertSame("91° should quantize to 90° cache bucket", at90, at91)
        assertNotSame("95° should use a distinct cache bucket from 90°", at90, at95)

        val at0 = cachedMovingBusBitmap(fill, border, glyph, shadow, 0f, size)
        val at358 = cachedMovingBusBitmap(fill, border, glyph, shadow, 358f, size)
        val atNeg90 = cachedMovingBusBitmap(fill, border, glyph, shadow, -90f, size)
        val at270 = cachedMovingBusBitmap(fill, border, glyph, shadow, 270f, size)

        assertSame("358° should wrap to 0° cache bucket", at0, at358)
        assertSame("-90° should normalize to 270° cache bucket", at270, atNeg90)
    }
}
