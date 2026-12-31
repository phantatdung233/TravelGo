package com.travelgo.app.core.designsystem.theme

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import com.travelgo.app.core.designsystem.components.AppHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TravelGoThemeTest {

    @get:Rule
    val compose = createComposeRule()

    private fun contrastRatio(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    @Test
    fun colorSchemeUsesBannerMidpointGreenAsPrimaryAcrossLightAndDarkModes() {
        val expectedPrimary = Color(0xFF0CA656)
        val expectedLightContainer = Color(0xFF34D37B)

        assertEquals(expectedPrimary, TravelGoLightColorScheme.primary)
        assertEquals(expectedLightContainer, TravelGoLightColorScheme.primaryContainer)
        assertNotEquals(TravelGoLightColorScheme.primary, TravelGoLightColorScheme.primaryContainer)
        assertEquals(expectedPrimary, TravelGoDarkColorScheme.primaryContainer)

        val primaryContrast = contrastRatio(
            TravelGoLightColorScheme.primary,
            TravelGoLightColorScheme.onPrimary
        )
        assertTrue(
            "Expected onPrimary/primary UI contrast >= 3.0:1, got $primaryContrast",
            primaryContrast >= 3.0f
        )
    }

    @Test
    fun travelGoThemePropagatesNewPrimaryColorToComposeComponents() {
        var resolvedPrimary: Color? = null

        compose.setContent {
            TravelGoTheme(darkTheme = false) {
                AppHeader {
                    resolvedPrimary = MaterialTheme.colorScheme.primary
                    Text("TravelGo")
                }
            }
        }

        assertEquals(Color(0xFF0CA656), resolvedPrimary)
    }

    @Test
    fun favoriteYellowIsGoldenYellowDistinctFromOrangeTertiary() {
        assertEquals(Color(0xFFF5C000), FavoriteYellow)
        assertNotEquals(TravelGoLightColorScheme.tertiary, FavoriteYellow)
    }
}
