package com.travelgo.app.core.model

import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val chunks = Regex("[0-9]+|[^0-9]+")
private val marks = Regex("\\p{M}+")
private val spaces = Regex("[\\s\\p{Z}]+")
private val VIETNAM_DATETIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy")

fun formatFare(fareVnd: Int): String =
    "%,dđ".format(Locale.ROOT, fareVnd).replace(',', '.')

fun formatDistance(totalMeters: Double): String {
    val safeMeters = totalMeters.coerceAtLeast(0.0)
    return if (safeMeters < 1000.0) {
        "${safeMeters.roundToInt()} m"
    } else {
        "%.1f km".format(Locale.ROOT, safeMeters / 1000.0).replace('.', ',')
    }
}

fun formatVietnamDateTime(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): String = VIETNAM_DATETIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))

fun formatHeadway(headway: Headway): String =
    if (headway.minimum == headway.maximum) "${headway.minimum} phút"
    else "${headway.minimum} - ${headway.maximum} phút"

fun formatHeadwayPerTrip(headway: Headway): String =
    if (headway.minimum == headway.maximum) {
        "${headway.minimum} phút/chuyến"
    } else {
        "${headway.minimum}-${headway.maximum} phút/chuyến"
    }

private fun clock(minutes: Int) = "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

fun formatHours(hours: OperatingHours): String =
    "${clock(hours.startMinutes)} - ${clock(hours.endMinutes)}"

fun directionTabLabel(index: Int): String = when (index) {
    0 -> "Chiều đi"
    1 -> "Chiều về"
    else -> "Chiều ${index + 1}"
}

const val SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS = 60

fun formatSimulatedEtaCompact(secondsUntilArrival: Int): String {
    val safeSeconds = secondsUntilArrival.coerceAtLeast(0)
    return if (safeSeconds < SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS) {
        "Đang tới"
    } else {
        "~${safeSeconds / 60} phút"
    }
}

fun formatSimulatedEtaDetailed(secondsUntilArrival: Int): String {
    val safeSeconds = secondsUntilArrival.coerceAtLeast(0)
    return if (safeSeconds < SIMULATED_ARRIVING_SOON_THRESHOLD_SECONDS) {
        "Xe đang tới"
    } else {
        "Xe tới ~${safeSeconds / 60} phút"
    }
}

fun naturalCompare(a: String, b: String): Int {
    val left = chunks.findAll(a).iterator()
    val right = chunks.findAll(b).iterator()
    while (left.hasNext() && right.hasNext()) {
        val x = left.next().value
        val y = right.next().value
        val comparison = if (x.first() in '0'..'9' && y.first() in '0'..'9') {
            val n = x.trimStart('0')
            val m = y.trimStart('0')
            if (n.length == m.length) n.compareTo(m) else n.length.compareTo(m.length)
        } else x.compareTo(y, ignoreCase = true)
        if (comparison != 0) return comparison
    }
    return left.hasNext().compareTo(right.hasNext())
}

fun normalizeQuery(input: String): String =
    Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(marks, "").replace('đ', 'd').replace(spaces, " ").trim()

fun matchesWordPrefix(normalizedText: String, normalizedQuery: String): Boolean =
    normalizedText.startsWith(normalizedQuery) || normalizedText.contains(" " + normalizedQuery)
