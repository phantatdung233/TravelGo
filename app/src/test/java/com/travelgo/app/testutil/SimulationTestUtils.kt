package com.travelgo.app.testutil

import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.osmdroid.views.MapView

internal class FakeLifecycleOwner(
    initialState: Lifecycle.State = Lifecycle.State.RESUMED
) : LifecycleOwner {
    private val registry = LifecycleRegistry(this).apply {
        currentState = initialState
    }

    override val lifecycle: Lifecycle
        get() = registry

    fun moveTo(state: Lifecycle.State) {
        registry.currentState = state
    }
}

internal fun ComposeTestRule.settleImmediateFrames() {
    waitForIdle()
    mainClock.advanceTimeByFrame()
    waitForIdle()
    mainClock.advanceTimeByFrame()
    waitForIdle()
}

internal fun findMapView(view: View): MapView? {
    if (view is MapView) return view
    if (view is ViewGroup) {
        for (index in 0 until view.childCount) {
            findMapView(view.getChildAt(index))?.let { return it }
        }
    }
    return null
}
