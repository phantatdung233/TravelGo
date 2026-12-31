package com.travelgo.app.core.designsystem.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

private class SimulationClockState(
    var wasActive: Boolean,
    var lastMillis: Long
) {
    fun currentMillis(tickVersion: Int): Long =
        if (tickVersion >= 0) lastMillis else lastMillis
}

/**
 * Đồng hồ mô phỏng định kỳ (mặc định 1 giây) tự động dừng khi màn hình bị tắt,
 * chuyển sang tab khác (`LocalTabActive = false`) hoặc vòng đời rời trạng thái `RESUMED`,
 * và cập nhật tức thì mốc thời gian mới ngay khi hoạt động trở lại mà không gây chớp khung hình cũ.
 */
@Composable
fun rememberSimulationClockMillis(
    enabled: Boolean,
    intervalMillis: Long = 1_000L,
    nowMillisProvider: () -> Long = System::currentTimeMillis
): Long {
    val isTabActive = LocalTabActive.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateAsState()
    val latestNowMillisProvider by rememberUpdatedState(nowMillisProvider)
    val safeIntervalMillis = intervalMillis.coerceAtLeast(1L)
    val isActive = enabled && isTabActive && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    val clockState = remember {
        SimulationClockState(
            wasActive = isActive,
            lastMillis = latestNowMillisProvider()
        )
    }
    var tickVersion by remember { mutableIntStateOf(0) }

    if (isActive && !clockState.wasActive) {
        clockState.wasActive = true
        clockState.lastMillis = latestNowMillisProvider()
    } else if (!isActive && clockState.wasActive) {
        clockState.wasActive = false
    }

    LaunchedEffect(isActive, lifecycleOwner, safeIntervalMillis) {
        if (!isActive) return@LaunchedEffect
        var resumedBefore = false
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (resumedBefore) {
                val refreshed = latestNowMillisProvider()
                if (refreshed != clockState.lastMillis) {
                    clockState.lastMillis = refreshed
                    tickVersion++
                }
            } else {
                resumedBefore = true
            }
            while (true) {
                delay(safeIntervalMillis)
                val next = latestNowMillisProvider()
                if (next != clockState.lastMillis) {
                    clockState.lastMillis = next
                    tickVersion++
                }
            }
        }
    }

    return clockState.currentMillis(tickVersion)
}
