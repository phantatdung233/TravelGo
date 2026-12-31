package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.formatDistance
import com.travelgo.app.core.model.formatFare
import kotlin.math.roundToInt

fun formatPlanDuration(totalSeconds: Int): String {
    val minutes = (totalSeconds / 60.0).roundToInt().coerceAtLeast(1)
    return "≈ $minutes phút (ước tính)"
}

fun formatPlanDurationCompact(totalSeconds: Int): String {
    val minutes = (totalSeconds / 60.0).roundToInt().coerceAtLeast(1)
    return "$minutes phút"
}

fun formatPlanDurationApprox(totalSeconds: Int): String {
    val minutes = (totalSeconds / 60.0).roundToInt().coerceAtLeast(1)
    return "≈ $minutes phút"
}

fun formatPlanDistance(totalMeters: Double): String = formatDistance(totalMeters)

fun formatPlanTransfers(transferCount: Int): String =
    if (transferCount <= 0) "Đi thẳng · 0 lần chuyển tuyến" else "$transferCount lần chuyển tuyến"

fun formatPlanWalk(walkMeters: Double): String =
    "Đi bộ ${formatDistance(walkMeters)}"

fun formatPlanFare(fare: PlanFare): String = formatFare(fare.totalAmountVnd)

fun Plan.routeNumbers(routeNumbersById: Map<Int, String>): List<String> =
    legs.filterIsInstance<Leg.Ride>().map { routeNumbersById[it.routeId] ?: "#${it.routeId}" }

fun Plan.routeSummary(routeNumbersById: Map<Int, String>): String {
    val numbers = routeNumbers(routeNumbersById)
    return if (numbers.isEmpty()) "Tuyến xe buýt" else "Tuyến ${numbers.joinToString(" → ")}"
}
