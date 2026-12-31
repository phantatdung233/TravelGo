package com.travelgo.app.core.designsystem.map

import android.app.Application
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.View
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import com.travelgo.app.core.designsystem.theme.MapBadgeShadow
import com.travelgo.app.core.designsystem.theme.MapBusBadgeBorder
import com.travelgo.app.core.designsystem.theme.MapBusOutboundGlyph
import com.travelgo.app.core.designsystem.theme.MapBusReturnGlyph
import com.travelgo.app.core.designsystem.theme.RouteOutboundBlue
import com.travelgo.app.core.designsystem.theme.RouteReturnYellow
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.testutil.findMapView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.views.overlay.Marker
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MapPinRendererTest {

    @get:Rule
    val compose = createComposeRule()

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
        val border = MapBusBadgeBorder.toArgb()
        val outboundGlyph = MapBusOutboundGlyph.toArgb()
        val returnGlyph = MapBusReturnGlyph.toArgb()
        val shadow = MapBadgeShadow.toArgb()
        val outboundBlue = RouteOutboundBlue.toArgb()
        val returnYellow = RouteReturnYellow.toArgb()

        val cx = size / 2
        val cy = size / 2
        val pointerProbe = (size * 0.37f).toInt()
        val borderProbe = (size * 0.295f).toInt()

        // Verify both directions (white bus on blue, dark high-contrast bus on yellow) and all 4 cardinal bearings (N/E/S/W)
        data class Case(val fill: Int, val glyph: Int, val bearing: Float, val label: String)
        val cases = listOf(
            Case(outboundBlue, outboundGlyph, 0f, "North"),
            Case(outboundBlue, outboundGlyph, 90f, "East"),
            Case(returnYellow, returnGlyph, 180f, "South"),
            Case(returnYellow, returnGlyph, 270f, "West")
        )

        for ((fillColor, glyph, bearing, label) in cases) {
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

    @Test
    fun movingBusBitmapShadowHasUniformAlphaWithoutCompoundingSeams() {
        val size = 180
        val shadow = Color.argb(61, 22, 29, 23)
        // Render with transparent border/fill/glyph so ONLY the shadow silhouette is painted,
        // exposing any overlapping circle+pointer+stroke alpha-compounding seam directly.
        for (bearing in listOf(0f, 90f, 180f, 270f)) {
            val bitmap = cachedMovingBusBitmap(
                fillColor = Color.TRANSPARENT,
                borderColor = Color.TRANSPARENT,
                glyphColor = Color.TRANSPARENT,
                shadowColor = shadow,
                bearingDegrees = bearing,
                sizePx = size
            )
            var maxAlpha = 0
            var shadowPixels = 0
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val a = Color.alpha(bitmap.getPixel(x, y))
                    if (a > 0) shadowPixels++
                    if (a > maxAlpha) maxAlpha = a
                }
            }
            assertTrue("Expected visible shadow pixels at bearing $bearing°", shadowPixels > 100)
            assertTrue(
                "Shadow alpha must not compound above source alpha (${Color.alpha(shadow)}) at bearing $bearing°, got maxAlpha=$maxAlpha",
                maxAlpha <= Color.alpha(shadow) + 1
            )
        }
    }

    @Test
    fun darkThemeTravelGoMapRendersCrispWhiteBorderHighContrastGlyphAndDarkShadowForMovingBuses() {
        val outboundId = "sim-bus-dark-0"
        val returnId = "sim-bus-dark-1"
        var hostView: View? = null

        compose.setContent {
            hostView = LocalView.current
            TravelGoTheme(darkTheme = true) {
                TravelGoMap(
                    busMarkers = listOf(
                        MapBusMarker(
                            id = outboundId,
                            point = LatLng(10.772, 106.698),
                            bearingDegrees = 0f,
                            direction = MapBusDirection.Outbound
                        ),
                        MapBusMarker(
                            id = returnId,
                            point = LatLng(10.776, 106.702),
                            bearingDegrees = 180f,
                            direction = MapBusDirection.Return
                        )
                    ),
                    offline = true
                )
            }
        }

        compose.runOnIdle {
            val map = findMapView(hostView!!.rootView)!!
            val outboundMarker = map.overlays.filterIsInstance<Marker>().single { it.id == outboundId }
            val returnMarker = map.overlays.filterIsInstance<Marker>().single { it.id == returnId }

            val outboundBitmap = (outboundMarker.icon as BitmapDrawable).bitmap
            val returnBitmap = (returnMarker.icon as BitmapDrawable).bitmap
            val size = outboundBitmap.width
            val cx = size / 2
            val cy = size / 2f
            val innerRadius = size * 0.27f
            val borderWidth = (size * 0.05f).coerceAtLeast(1.8f)
            val borderMidRadius = innerRadius + borderWidth * 0.5f
            val southBorderY = (cy + borderMidRadius).toInt()
            val northBorderY = (cy - borderMidRadius).toInt()
            val glyphRadius = innerRadius * 0.62f
            val lowerFrontY = (cy + glyphRadius * 0.25f).toInt()
            val windshieldY = (cy - glyphRadius * 0.30f).toInt()

            // Crisp white border in Dark Theme (NOT dark surfaceContainerLowest)
            assertEquals(
                "Outbound bus must keep crisp white border in Dark Theme",
                MapBusBadgeBorder.toArgb(),
                outboundBitmap.getPixel(cx, southBorderY)
            )
            assertEquals(
                "Return bus must keep crisp white border in Dark Theme",
                MapBusBadgeBorder.toArgb(),
                returnBitmap.getPixel(cx, northBorderY)
            )

            // High-contrast bus glyphs on their respective fill colors
            assertEquals(
                "Outbound bus glyph must stay white on blue in Dark Theme",
                MapBusOutboundGlyph.toArgb(),
                outboundBitmap.getPixel(cx, lowerFrontY)
            )
            assertEquals(
                "Outbound windshield must show RouteOutboundBlue",
                RouteOutboundBlue.toArgb(),
                outboundBitmap.getPixel(cx, windshieldY)
            )
            assertEquals(
                "Return bus glyph must use dark high-contrast ink on amber in Dark Theme",
                MapBusReturnGlyph.toArgb(),
                returnBitmap.getPixel(cx, lowerFrontY)
            )
            assertEquals(
                "Return windshield must show RouteReturnYellow",
                RouteReturnYellow.toArgb(),
                returnBitmap.getPixel(cx, windshieldY)
            )

            // Consistent dark shadow below badge in Dark Theme (NOT light onSurface glow)
            val shadowY = (cy + size * 0.335f).toInt().coerceAtMost(size - 1)
            val shadowPixel = outboundBitmap.getPixel(cx, shadowY)
            assertTrue("Expected visible dark shadow pixel in Dark Theme", Color.alpha(shadowPixel) > 0)
            assertTrue(
                "Shadow in Dark Theme must remain dark (R=${Color.red(shadowPixel)} G=${Color.green(shadowPixel)} B=${Color.blue(shadowPixel)})",
                Color.red(shadowPixel) < 80 && Color.green(shadowPixel) < 80 && Color.blue(shadowPixel) < 80
            )
        }
    }

    @Test
    fun movingBusBitmapCacheIsBoundedLruAndNeverEvictsStaticPins() {
        val staticPin = cachedPinBitmap(
            pinColor = RouteOutboundBlue.toArgb(),
            borderColor = MapBusBadgeBorder.toArgb(),
            glyphColor = MapBusOutboundGlyph.toArgb(),
            shadowColor = MapBadgeShadow.toArgb(),
            widthPx = 48,
            heightPx = 60,
            glyph = PinGlyph.BUS,
            showGroundShadow = false
        )
        val staticGps = cachedGpsLocationBitmap(
            haloColor = Color.argb(51, 25, 118, 210),
            haloStrokeColor = Color.argb(107, 25, 118, 210),
            ringColor = Color.WHITE,
            coreColor = Color.rgb(25, 118, 210),
            shadowColor = MapBadgeShadow.toArgb(),
            sizePx = 64
        )

        // Generate > 2 MB of moving-bus bitmaps across unique bearings & sizes to force LRU eviction
        for (step in 0 until 40) {
            cachedMovingBusBitmap(
                fillColor = RouteOutboundBlue.toArgb(),
                borderColor = MapBusBadgeBorder.toArgb(),
                glyphColor = MapBusOutboundGlyph.toArgb(),
                shadowColor = MapBadgeShadow.toArgb(),
                bearingDegrees = (step * 5f) % 360f,
                sizePx = 160 + (step % 4) * 4
            )
        }

        assertTrue(
            "Moving bus LRU cache (${movingBusBitmapCacheSizeKb()} KB) must stay <= ${movingBusBitmapCacheMaxSizeKb()} KB",
            movingBusBitmapCacheSizeKb() <= movingBusBitmapCacheMaxSizeKb()
        )
        assertSame(
            "Static stop pin must never be evicted by moving-bus cache churn",
            staticPin,
            cachedPinBitmap(
                pinColor = RouteOutboundBlue.toArgb(),
                borderColor = MapBusBadgeBorder.toArgb(),
                glyphColor = MapBusOutboundGlyph.toArgb(),
                shadowColor = MapBadgeShadow.toArgb(),
                widthPx = 48,
                heightPx = 60,
                glyph = PinGlyph.BUS,
                showGroundShadow = false
            )
        )
        assertSame(
            "Static GPS puck must never be evicted by moving-bus cache churn",
            staticGps,
            cachedGpsLocationBitmap(
                haloColor = Color.argb(51, 25, 118, 210),
                haloStrokeColor = Color.argb(107, 25, 118, 210),
                ringColor = Color.WHITE,
                coreColor = Color.rgb(25, 118, 210),
                shadowColor = MapBadgeShadow.toArgb(),
                sizePx = 64
            )
        )
    }
}
