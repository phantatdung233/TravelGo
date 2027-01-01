package com.travelgo.app.core.domain

fun interface ElapsedClock {
    fun elapsedRealtimeMillis(): Long
}
