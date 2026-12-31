package com.travelgo.app.navigation

import android.app.Application
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.travelgo.app.core.designsystem.theme.TravelGoTheme
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Config(sdk = [34], fontScale = 1.0f, qualifiers = "w360dp-h800dp", application = Application::class)
class TravelGoBottomBarTest : TravelGoBottomBarChecks()

@Config(sdk = [34], fontScale = 1.3f, qualifiers = "w360dp-h800dp", application = Application::class)
class TravelGoBottomBarLargeFontTest : TravelGoBottomBarChecks()

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
abstract class TravelGoBottomBarChecks {

    @get:Rule
    val compose = createComposeRule()

    private fun navTab(label: String): SemanticsMatcher =
        (hasText(label) or hasContentDescription(label)) and hasClickAction() and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun hoverAndPressIndicationIsConfinedToIconPillAndCenterMapIsRaisedIconOnly() {
        val recorder = RecordingIndication()
        var selected: TopLevelDestination? = null

        compose.setContent {
            TravelGoTheme {
                CompositionLocalProvider(LocalIndication provides recorder) {
                    TravelGoBottomBar(
                        selectedDestination = TopLevelDestination.HOME,
                        onSelectDestination = { selected = it }
                    )
                }
            }
        }

        // Thứ tự 5 tab: Trang chủ - Yêu thích - Bản đồ - Tuyến - Cài đặt
        val orderedNodes = listOf("Trang chủ", "Yêu thích", "Bản đồ", "Tuyến", "Cài đặt")
            .map { label ->
                compose.onNode(navTab(label))
                    .assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp)
            }
        compose.onNodeWithText("Trang chính").assertDoesNotExist()
        val leftPositions = orderedNodes.map { it.fetchSemanticsNode().boundsInRoot.left }
        assertTrue(
            "Expected tab order Trang chủ < Yêu thích < Bản đồ < Tuyến < Cài đặt, got $leftPositions",
            leftPositions.zipWithNext().all { (a, b) -> a < b }
        )

        // Tab Bản đồ ở giữa không hiện text mô tả và nổi cao hơn các tab cạnh bên
        compose.onNodeWithText("Bản đồ").assertDoesNotExist()
        val mapButtonBounds = compose.onNodeWithTag("bottom-bar-map-fab")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val homeBounds = orderedNodes.first().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected center map circle top (${mapButtonBounds.top}) to rise above side tab top (${homeBounds.top})",
            mapButtonBounds.top < homeBounds.top
        )
        assertEquals(
            "Expected center map button to be circular (width == height)",
            mapButtonBounds.width,
            mapButtonBounds.height,
            2f
        )

        // Hover lên tab phụ ("Yêu thích"): vùng indication chỉ nằm gọn trong viên thuốc icon
        compose.onNode(navTab("Yêu thích")).performMouseInput {
            enter(center)
        }
        compose.waitForIdle()

        assertTrue("Expected hover interaction to reach side icon indication", recorder.hoverEvents > 0)
        assertTrue("Expected active indication size during hover", recorder.activeDrawSizes.isNotEmpty())
        recorder.activeDrawSizes.forEach { drawnSize ->
            assertTrue(
                "Expected side tab hover indication confined to icon pill <= 56dp x 32dp, got $drawnSize",
                drawnSize.width <= 56.5.dp && drawnSize.height <= 32.5.dp
            )
        }

        recorder.activeDrawSizes.clear()

        // Press lên nút Bản đồ ở giữa: vùng indication chỉ nằm gọn trong nút tròn <= 56dp x 56dp
        compose.onNode(navTab("Bản đồ")).performTouchInput {
            down(center)
        }
        compose.waitForIdle()

        assertTrue("Expected press interaction to reach map button indication", recorder.pressEvents > 0)
        assertTrue("Expected active indication size during press", recorder.activeDrawSizes.isNotEmpty())
        recorder.activeDrawSizes.forEach { drawnSize ->
            assertTrue(
                "Expected map button indication confined to circular button <= 56dp x 56dp, got $drawnSize",
                drawnSize.width <= 56.5.dp && drawnSize.height <= 56.5.dp
            )
        }

        compose.onNode(navTab("Bản đồ")).performTouchInput { up() }
        compose.onNode(navTab("Bản đồ")).performClick()
        assertEquals(TopLevelDestination.MAP, selected)

        compose.onNode(navTab("Tuyến")).performClick()
        assertEquals(TopLevelDestination.ROUTES, selected)
    }

    @Test
    fun unselectedCenterMapButtonIsWhiteWithoutBorderAndUsesSameDarkIconTintAsOtherTabs() {
        val whiteSurface = com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme.surfaceContainerLowest
        val primaryColor = com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme.primary
        val darkIconColor = com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme.onSurfaceVariant
        val onPrimaryColor = com.travelgo.app.core.designsystem.theme.TravelGoLightColorScheme.onPrimary
        val selectedDest = androidx.compose.runtime.mutableStateOf(TopLevelDestination.HOME)

        compose.setContent {
            TravelGoTheme(darkTheme = false) {
                TravelGoBottomBar(
                    selectedDestination = selectedDest.value,
                    onSelectDestination = { selectedDest.value = it }
                )
            }
        }

        fun collectPainterTintColors(node: androidx.compose.ui.semantics.SemanticsNode): List<Long> {
            val found = mutableListOf<Long>()
            for (info in node.layoutInfo.getModifierInfo()) {
                val mod = info.modifier
                if (mod.javaClass.simpleName.contains("Painter", ignoreCase = true)) {
                    runCatching {
                        val cfField = mod.javaClass.getDeclaredField("colorFilter").apply { isAccessible = true }
                        val cf = cfField.get(mod)
                        if (cf != null) {
                            val colorField = cf.javaClass.getDeclaredField("color").apply { isAccessible = true }
                            found += colorField.getLong(cf)
                        }
                    }
                }
            }
            for (child in node.children) {
                found += collectPainterTintColors(child)
            }
            return found
        }

        fun inspectMapFab(): Triple<List<Long>, List<String>, List<Long>> {
            val node = compose.onNodeWithTag("bottom-bar-map-fab", useUnmergedTree = true).fetchSemanticsNode()
            val modifiers = node.layoutInfo.getModifierInfo().map { it.modifier }
            val bgColors = modifiers.mapNotNull { mod ->
                if (mod.javaClass.simpleName == "BackgroundElement") {
                    runCatching {
                        mod.javaClass.getDeclaredField("color").apply { isAccessible = true }.getLong(mod)
                    }.getOrNull()
                } else {
                    null
                }
            }
            val borders = modifiers
                .map { it.javaClass.simpleName }
                .filter { it.contains("Border", ignoreCase = true) }
            val iconTints = collectPainterTintColors(node)
            return Triple(bgColors, borders, iconTints)
        }

        val (unselectedColors, unselectedBorders, unselectedIconTints) = inspectMapFab()
        assertTrue(
            "Expected unselected center map button to have white surfaceContainerLowest background (${whiteSurface.value}), got $unselectedColors",
            whiteSurface.value.toLong() in unselectedColors
        )
        assertTrue(
            "Expected unselected center map button to have no border, got $unselectedBorders",
            unselectedBorders.isEmpty()
        )
        assertTrue(
            "Expected unselected center map icon to use dark onSurfaceVariant tint (${darkIconColor.value}) matching side icons, got $unselectedIconTints",
            darkIconColor.value.toLong() in unselectedIconTints
        )

        compose.runOnIdle { selectedDest.value = TopLevelDestination.MAP }
        compose.waitForIdle()

        val (selectedColors, selectedBorders, selectedIconTints) = inspectMapFab()
        assertTrue(
            "Expected selected center map button to keep primary background (${primaryColor.value}), got $selectedColors",
            primaryColor.value.toLong() in selectedColors
        )
        assertTrue(
            "Expected selected center map button to have no border, got $selectedBorders",
            selectedBorders.isEmpty()
        )
        assertTrue(
            "Expected selected center map icon to keep onPrimary tint (${onPrimaryColor.value}), got $selectedIconTints",
            onPrimaryColor.value.toLong() in selectedIconTints
        )
    }

    private class RecordingIndication : IndicationNodeFactory {
        var hoverEvents = 0
        var pressEvents = 0
        val activeDrawSizes = mutableListOf<DpSize>()

        override fun create(interactionSource: InteractionSource): DelegatableNode =
            object : Modifier.Node(), DrawModifierNode {
                override fun onAttach() {
                    coroutineScope.launch {
                        interactionSource.interactions.collect { interaction ->
                            when (interaction) {
                                is HoverInteraction.Enter -> {
                                    hoverEvents++
                                    recordCurrentSize()
                                }
                                is PressInteraction.Press -> {
                                    pressEvents++
                                    recordCurrentSize()
                                }
                            }
                        }
                    }
                }

                private fun recordCurrentSize() {
                    val currentSize = requireLayoutCoordinates().size
                    if (currentSize != IntSize.Zero) {
                        with(requireDensity()) {
                            activeDrawSizes += DpSize(
                                currentSize.width.toDp(),
                                currentSize.height.toDp()
                            )
                        }
                    }
                }

                override fun ContentDrawScope.draw() {
                    drawContent()
                }
            }

        override fun equals(other: Any?): Boolean = this === other

        override fun hashCode(): Int = System.identityHashCode(this)
    }
}
