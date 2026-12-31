package com.travelgo.app.core.designsystem.map

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.travelgo.app.testutil.FakeLifecycleOwner
import com.travelgo.app.testutil.settleImmediateFrames
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LiveSimulationClockTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun ticksAtIntervalWhileEnabledTabActiveAndResumed() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var currentTime = 10_000L

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides true
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = true,
                    intervalMillis = 1_000L,
                    nowMillisProvider = { currentTime }
                )
                Text("tick=$now")
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=10000").assertIsDisplayed()

        currentTime = 11_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=11000").assertIsDisplayed()

        currentTime = 12_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=12000").assertIsDisplayed()
    }

    @Test
    fun pausesWhenTabInactiveAndRefreshesImmediatelyWhenTabBecomesActive() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var tabActive by mutableStateOf(true)
        var currentTime = 20_000L
        var providerCalls = 0

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides tabActive
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = true,
                    intervalMillis = 1_000L,
                    nowMillisProvider = {
                        providerCalls++
                        currentTime
                    }
                )
                Text("tick=$now")
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=20000").assertIsDisplayed()

        // Switch away to another tab
        compose.runOnUiThread { tabActive = false }
        compose.settleImmediateFrames()
        val callsAfterDeactivate = providerCalls

        // Advance 5 seconds while hidden — provider must NOT be called and UI stays frozen
        currentTime = 25_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(callsAfterDeactivate, providerCalls)
        compose.onNodeWithText("tick=20000").assertIsDisplayed()

        // Return to tab — must refresh immediately WITHOUT waiting another 1000ms
        currentTime = 99_000L
        compose.runOnUiThread { tabActive = true }
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=99000").assertIsDisplayed()
    }

    @Test
    fun pausesWhenLifecycleLeavesResumedAndRefreshesImmediatelyOnResume() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var currentTime = 30_000L
        var providerCalls = 0

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides true
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = true,
                    intervalMillis = 1_000L,
                    nowMillisProvider = {
                        providerCalls++
                        currentTime
                    }
                )
                Text("tick=$now")
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=30000").assertIsDisplayed()

        // Pause lifecycle (backgrounding / ON_PAUSE -> STARTED)
        compose.runOnUiThread { owner.moveTo(Lifecycle.State.STARTED) }
        compose.settleImmediateFrames()
        val callsAfterPause = providerCalls

        currentTime = 35_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(callsAfterPause, providerCalls)
        compose.onNodeWithText("tick=30000").assertIsDisplayed()

        // Resume lifecycle (ON_RESUME -> RESUMED) — must refresh immediately
        currentTime = 88_000L
        compose.runOnUiThread { owner.moveTo(Lifecycle.State.RESUMED) }
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=88000").assertIsDisplayed()
    }

    @Test
    fun staysPausedWhenDisabledAndRefreshesImmediatelyWhenEnabled() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var enabled by mutableStateOf(false)
        var currentTime = 40_000L
        var providerCalls = 0

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides true
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = enabled,
                    intervalMillis = 1_000L,
                    nowMillisProvider = {
                        providerCalls++
                        currentTime
                    }
                )
                Text("tick=$now")
            }
        }

        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=40000").assertIsDisplayed()
        val callsAfterInit = providerCalls

        // Advance 5 seconds while disabled — zero extra ticks
        currentTime = 45_000L
        compose.mainClock.advanceTimeBy(5_000L)
        compose.settleImmediateFrames()
        assertEquals(callsAfterInit, providerCalls)

        // Enable — immediate refresh + resumes ticking
        currentTime = 77_000L
        compose.runOnUiThread { enabled = true }
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=77000").assertIsDisplayed()

        currentTime = 78_000L
        compose.mainClock.advanceTimeBy(1_000L)
        compose.settleImmediateFrames()
        compose.onNodeWithText("tick=78000").assertIsDisplayed()
    }

    @Test
    fun avoidsInitialFrame2DoubleRecompositionAndSingleFrameStaleFlashOnReactivation() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var tabActive by mutableStateOf(true)
        var currentTime = 60_000L
        var providerCalls = 0
        val observedValuesWhileActive = mutableListOf<Long>()

        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides tabActive
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = true,
                    intervalMillis = 1_000L,
                    nowMillisProvider = {
                        providerCalls++
                        currentTime
                    }
                )
                if (tabActive) {
                    observedValuesWhileActive.add(now)
                }
                Text("tick=$now")
            }
        }

        // Real wall clock advances slightly between frame 1 and LaunchedEffect:
        // initial active composition must NOT call provider twice or recompose on frame 2.
        currentTime = 60_005L
        compose.settleImmediateFrames()
        assertEquals("Initial active composition must only sample provider once", 1, providerCalls)
        assertEquals(listOf(60_000L), observedValuesWhileActive)

        // Deactivate tab, advance time, then reactivate:
        // the VERY FIRST active composition frame must already observe the fresh timestamp (zero 1-frame stale flash).
        compose.runOnUiThread { tabActive = false }
        compose.settleImmediateFrames()
        observedValuesWhileActive.clear()

        currentTime = 120_000L
        compose.runOnUiThread { tabActive = true }
        compose.settleImmediateFrames()
        assertEquals("Reactivation must sample provider exactly once", 2, providerCalls)
        assertEquals(
            "Reactivation must never emit stale timestamp before fresh timestamp",
            setOf(120_000L),
            observedValuesWhileActive.toSet()
        )
    }

    @Test
    fun doesNotBlockWaitForIdleUnderDefaultAutoAdvanceClock() {
        val owner = FakeLifecycleOwner(Lifecycle.State.RESUMED)
        var currentTime = 50_000L

        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalTabActive provides true
            ) {
                val now = rememberSimulationClockMillis(
                    enabled = true,
                    intervalMillis = 1_000L,
                    nowMillisProvider = { currentTime }
                )
                Text("auto=$now")
            }
        }

        compose.onNodeWithText("auto=50000").assertIsDisplayed()
    }
}
