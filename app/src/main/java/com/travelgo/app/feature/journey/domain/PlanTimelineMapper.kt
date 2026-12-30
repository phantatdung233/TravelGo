package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import kotlin.math.roundToInt

sealed interface TimelineStep {
    data class AtStop(
        val stopId: Int,
        val stopName: String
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
        val fareVnd: Int
    ) : TimelineStep {
        val durationLabel: String
            get() = "≈ $durationMinutes phút"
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
    val fareLabel: String,
    val steps: List<TimelineStep>,
    val routeNumbers: List<String> = emptyList(),
    val totalDurationApproxLabel: String = totalDurationLabel,
    val totalDistanceLabel: String = ""
)

object PlanTimelineMapper {
    fun map(
        plan: Plan,
        destination: PlacePoint,
        stopsById: Map<Int, Stop>,
        directionsById: Map<String, RouteDirection>,
        routeNumbersById: Map<Int, String>
    ): PlanTimeline {
        val routeSummary = plan.routeSummary(routeNumbersById)
        val steps = mutableListOf<TimelineStep>()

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
                    stopName = firstBoardName
                )
            }

            rideIndices.forEachIndexed { pos, legIndex ->
                val ride = plan.legs[legIndex] as Leg.Ride
                val boardName = stopName(ride.boardStationId, stopsById)
                val alightName = stopName(ride.alightStationId, stopsById)
                val durationMinutes = ((ride.seconds + ride.waitSeconds) / 60.0).roundToInt().coerceAtLeast(1)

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
                    fareVnd = ride.fareVnd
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
                    } else {
                        steps += TimelineStep.TransferWalk(
                            fromStationId = ride.alightStationId,
                            fromStopName = alightName,
                            toStationId = nextRide.boardStationId,
                            toStopName = nextBoardName,
                            meters = (transferWalk?.meters ?: 0.0).roundToInt(),
                            seconds = transferWalk?.seconds ?: 0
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
                    stopName = lastAlightName
                )
            }
        }

        return PlanTimeline(
            routeSummary = routeSummary,
            totalDurationLabel = formatPlanDuration(plan.totalSeconds),
            transfersLabel = formatPlanTransfers(plan.transferCount),
            walkLabel = formatPlanWalk(plan.walkMeters),
            fareLabel = formatPlanFare(plan.fare),
            steps = steps,
            routeNumbers = plan.routeNumbers(routeNumbersById),
            totalDurationApproxLabel = formatPlanDurationApprox(plan.totalSeconds),
            totalDistanceLabel = formatPlanDistance(plan.totalDistanceMeters)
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
        if (visits.size >= 2) {
            val first = stopsById[visits.first().stopId]?.name
            val last = stopsById[visits.last().stopId]?.name
            if (first != null && last != null) return "$first → $last"
        }
        return direction?.name?.takeIf { it.isNotBlank() } ?: "$boardName → $alightName"
    }
}
