package com.travelgo.app.core.domain

import com.travelgo.app.core.model.GEOCODE_RATE_LIMIT_MILLIS
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bộ giới hạn tần suất `1 yêu cầu/giây` dùng chung toàn ứng dụng theo `ADR-0006`.
 */
class GeocodeRateLimiter(
    private val minIntervalMillis: Long = GEOCODE_RATE_LIMIT_MILLIS,
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {
    private val mutex = Mutex()
    private var lastRequestAtMillis: Long = Long.MIN_VALUE

    suspend fun acquire() {
        mutex.withLock {
            if (lastRequestAtMillis != Long.MIN_VALUE) {
                while (true) {
                    val before = clockMillis()
                    val waitMs = minIntervalMillis - (before - lastRequestAtMillis)
                    if (waitMs <= 0L) break
                    sleeper(waitMs)
                    if (clockMillis() <= before) break
                }
            }
            lastRequestAtMillis = clockMillis()
        }
    }
}
