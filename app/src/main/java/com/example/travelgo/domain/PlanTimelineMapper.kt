package com.example.travelgo.domain

import com.example.travelgo.domain.model.RouteDirection
import com.example.travelgo.domain.model.Stop
import kotlin.math.roundToInt

sealed interface TimelineStep {
    data class AtStop(
        val stopId: Int,
        val stopName: String,
        val isOrigin: Boolean
    ) : TimelineStep {
        val headline: String get() = "Tại trạm $stopName"
    }

    data class Walk(
        val meters: Int,
        val seconds: Int,
        val targetName: String,
        val isOriginWalk: Boolean
    ) : TimelineStep {
        val headline: String get() = "Đi bộ $meters m · ≈ $seconds giây"
    }

    data class Ride(
        val routeId: Int,
        val routeNo: String,
        val directionTitle: String,
        val boardStopName: String,
        val alightStopName: String,
        val stopCount: Int,
        val durationMinutes: Int,
        val waitMinutes: Int,
        val estimated: Boolean,
        val hasIllustrativeSegments: Boolean
    ) : TimelineStep {
        val durationLabel: String
            get() = if (estimated) "≈ $durationMinutes phút (ước tính)" else "≈ $durationMinutes phút"
    }

    data class TransferSameStop(
        val stationId: Int,
        val stopName: String
    ) : TimelineStep {
        val headline: String get() = "Chuyển tuyến tại $stopName"
    }

    data class TransferWalk(
        val fromStationId: Int,
        val fromStopName: String,
        val toStationId: Int,
        val toStopName: String,
        val meters: Int,
        val seconds: Int
    ) : TimelineStep {
        val headline: String
            get() = "Đi bộ $meters m sang trạm $toStopName · ≈ $seconds giây"
    }
}

data class PlanTimeline(
    val routeSummary: String,
    val totalDurationLabel: String,
    val transfersLabel: String,
    val walkLabel: String,
    val fare: FormattedPlanFare,
    val steps: List<TimelineStep>,
    val hasIllustrativeSegments: Boolean,
    val hasEstimatedDuration: Boolean
)

object PlanTimelineMapper {
    const val ILLUSTRATIVE_CAPTION: String = "Đoạn minh hoạ — chưa có hình dạng đường"

    fun map(
        plan: Plan,
        origin: PlacePoint,
        destination: PlacePoint,
        stopsById: Map<Int, Stop>,
        directionsById: Map<String, RouteDirection>,
        routeNumbersById: Map<Int, String>
    ): PlanTimeline {
        val routeNumbers = plan.routeNumbers(routeNumbersById)
        val routeSummary = if (routeNumbers.isEmpty()) {
            "Tuyến xe buýt"
        } else {
            "Tuyến ${routeNumbers.joinToString(" → ")}"
        }

        val steps = mutableListOf<TimelineStep>()
        var hasIllustrative = false
        var hasEstimated = plan.estimated

        val rideIndices = plan.legs.indices.filter { plan.legs[it] is Leg.Ride }
        if (rideIndices.isNotEmpty()) {
            val firstRideIdx = rideIndices.first()
            val firstRide = plan.legs[firstRideIdx] as Leg.Ride
            val firstBoardName = stopName(firstRide.boardStationId, stopsById)

            val originWalk = (0 until firstRideIdx).mapNotNull { plan.legs[it] as? Leg.Walk }.firstOrNull()
            if (originWalk != null && originWalk.meters >= PlanOverlayMapper.MIN_DRAWABLE_WALK_METERS) {
                steps += TimelineStep.Walk(
                    meters = originWalk.meters.roundToInt(),
                    seconds = originWalk.seconds,
                    targetName = firstBoardName,
                    isOriginWalk = true
                )
            } else {
                steps += TimelineStep.AtStop(
                    stopId = firstRide.boardStationId,
                    stopName = firstBoardName,
                    isOrigin = true
                )
            }

            rideIndices.forEachIndexed { pos, legIndex ->
                val ride = plan.legs[legIndex] as Leg.Ride
                val boardName = stopName(ride.boardStationId, stopsById)
                val alightName = stopName(ride.alightStationId, stopsById)
                val resolved = resolveRideSegments(ride, stopsById, directionsById)
                val rideIllustrative = resolved.hasIllustrativeSegments
                if (rideIllustrative) hasIllustrative = true
                if (ride.estimated) hasEstimated = true

                val durationMinutes = ((ride.seconds + ride.waitSeconds) / 60.0).roundToInt().coerceAtLeast(1)
                val waitMinutes = (ride.waitSeconds / 60.0).roundToInt()

                steps += TimelineStep.Ride(
                    routeId = ride.routeId,
                    routeNo = routeNumbersById[ride.routeId] ?: "#${ride.routeId}",
                    directionTitle = resolveDirectionTitle(
                        direction = directionsById[ride.directionId],
                        stopsById = stopsById,
                        boardName = boardName,
                        alightName = alightName
                    ),
                    boardStopName = boardName,
                    alightStopName = alightName,
                    stopCount = ride.stopCount,
                    durationMinutes = durationMinutes,
                    waitMinutes = waitMinutes,
                    estimated = ride.estimated,
                    hasIllustrativeSegments = rideIllustrative
                )

                if (pos < rideIndices.lastIndex) {
                    val nextLegIndex = rideIndices[pos + 1]
                    val nextRide = plan.legs[nextLegIndex] as Leg.Ride
                    val nextBoardName = stopName(nextRide.boardStationId, stopsById)
                    val transferWalk = (legIndex + 1 until nextLegIndex)
                        .mapNotNull { plan.legs[it] as? Leg.Walk }
                        .firstOrNull()

                    if (ride.alightStationId == nextRide.boardStationId) {
                        steps += TimelineStep.TransferSameStop(
                            stationId = ride.alightStationId,
                            stopName = alightName
                        )
                    } else if (transferWalk != null &&
                        transferWalk.meters >= PlanOverlayMapper.MIN_DRAWABLE_WALK_METERS
                    ) {
                        steps += TimelineStep.TransferWalk(
                            fromStationId = ride.alightStationId,
                            fromStopName = alightName,
                            toStationId = nextRide.boardStationId,
                            toStopName = nextBoardName,
                            meters = transferWalk.meters.roundToInt(),
                            seconds = transferWalk.seconds
                        )
                    } else {
                        steps += TimelineStep.TransferSameStop(
                            stationId = nextRide.boardStationId,
                            stopName = nextBoardName
                        )
                    }
                }
            }

            val lastRideIdx = rideIndices.last()
            val lastRide = plan.legs[lastRideIdx] as Leg.Ride
            val lastAlightName = stopName(lastRide.alightStationId, stopsById)
            val destWalk = (lastRideIdx + 1..plan.legs.lastIndex)
                .mapNotNull { plan.legs[it] as? Leg.Walk }
                .firstOrNull()
            if (destWalk != null && destWalk.meters >= PlanOverlayMapper.MIN_DRAWABLE_WALK_METERS) {
                steps += TimelineStep.Walk(
                    meters = destWalk.meters.roundToInt(),
                    seconds = destWalk.seconds,
                    targetName = destination.name,
                    isOriginWalk = false
                )
            } else {
                steps += TimelineStep.AtStop(
                    stopId = lastRide.alightStationId,
                    stopName = lastAlightName,
                    isOrigin = false
                )
            }
        }

        return PlanTimeline(
            routeSummary = routeSummary,
            totalDurationLabel = formatPlanDuration(plan.totalSeconds),
            transfersLabel = formatPlanTransfers(plan.transferCount),
            walkLabel = formatPlanWalk(plan.walkMeters),
            fare = formatPlanFare(plan.fare),
            steps = steps,
            hasIllustrativeSegments = hasIllustrative,
            hasEstimatedDuration = hasEstimated
        )
    }

    private fun stopName(stationId: Int, stopsById: Map<Int, Stop>): String =
        stopsById[stationId]?.name ?: "Trạm #$stationId"

    private fun resolveDirectionTitle(
        direction: RouteDirection?,
        stopsById: Map<Int, Stop>,
        boardName: String,
        alightName: String
    ): String {
        val visits = direction?.visits.orEmpty()
        if (visits.size == 1) {
            return stopsById[visits.first().stopId]?.name ?: boardName
        }
        if (visits.size >= 2) {
            val first = stopsById[visits.first().stopId]?.name
            val last = stopsById[visits.last().stopId]?.name
            if (first != null && last != null) return "$first → $last"
        }
        return direction?.name?.takeIf { it.isNotBlank() } ?: "$boardName → $alightName"
    }
}
