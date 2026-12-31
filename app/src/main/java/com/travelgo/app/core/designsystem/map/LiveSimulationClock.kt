package com.travelgo.app.core.designsystem.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/**
 * Đồng hồ mô phỏng định kỳ (mặc định 1 giây) tự động dừng khi màn hình bị tắt,
 * chuyển sang tab khác (`LocalTabActive = false`) hoặc vòng đời rời trạng thái `RESUMED`,
 * và cập nhật tức thì mốc thời gian mới ngay khi hoạt động trở lại.
 */
@Composable
fun rememberSimulationClockMillis(
    enabled: Boolean,
    intervalMillis: Long = 1_000L,
    nowMillisProvider: () -> Long = System::currentTimeMillis
): Long {
    val isTabActive = LocalTabActive.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestNowMillisProvider by rememberUpdatedState(nowMillisProvider)
    val safeIntervalMillis = intervalMillis.coerceAtLeast(1L)

    var nowMillis by remember { mutableLongStateOf(latestNowMillisProvider()) }

    LaunchedEffect(enabled, isTabActive, lifecycleOwner, safeIntervalMillis) {
        if (!enabled || !isTabActive) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                nowMillis = latestNowMillisProvider()
                delay(safeIntervalMillis)
            }
        }
    }

    return nowMillis
}
