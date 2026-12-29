package com.example.travelgo.domain

import com.example.travelgo.domain.model.FareStatus
import java.util.Locale
import kotlin.math.roundToInt

sealed interface FormattedPlanFare {
    data class Normal(val text: String) : FormattedPlanFare
    data class Missing(val text: String) : FormattedPlanFare
    data class Conflict(val text: String) : FormattedPlanFare
}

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

fun formatPlanDistance(totalMeters: Double): String {
    val safeMeters = totalMeters.coerceAtLeast(0.0)
    return if (safeMeters < 1000.0) {
        "${safeMeters.roundToInt()} m"
    } else {
        "%.1f km".format(Locale.ROOT, safeMeters / 1000.0).replace('.', ',')
    }
}

fun formatPlanTransfers(transferCount: Int): String =
    if (transferCount <= 0) "Đi thẳng · 0 lần chuyển tuyến" else "$transferCount lần chuyển tuyến"

fun formatPlanWalk(walkMeters: Double): String =
    "Đi bộ ${walkMeters.roundToInt()} m"

fun formatPlanFare(fare: PlanFare): FormattedPlanFare {
    val parts = fare.legFares.map(::formatFare)
    return when {
        fare.hasConflict -> {
            val rawSummary = parts.ifEmpty { listOf("Không rõ") }.joinToString(" + ")
            FormattedPlanFare.Conflict("$rawSummary · Dữ liệu giá vé chưa thống nhất")
        }
        fare.hasMissing || fare.totalAmountVnd == null -> {
            val text = if (fare.legFares.any { it is FareStatus.Normal }) {
                parts.joinToString(" + ")
            } else {
                "Chưa có dữ liệu giá vé"
            }
            FormattedPlanFare.Missing(text)
        }
        else -> FormattedPlanFare.Normal(formatFare(FareStatus.Normal(fare.totalAmountVnd)))
    }
}

fun Plan.routeNumbers(routeNumbersById: Map<Int, String>): List<String> =
    legs.filterIsInstance<Leg.Ride>().map { routeNumbersById[it.routeId] ?: "#${it.routeId}" }

fun Plan.routeSummary(routeNumbersById: Map<Int, String>): String {
    val numbers = routeNumbers(routeNumbersById)
    return if (numbers.isEmpty()) "Tuyến xe buýt" else "Tuyến ${numbers.joinToString(" → ")}"
}
