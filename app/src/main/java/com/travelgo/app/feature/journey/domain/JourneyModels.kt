package com.travelgo.app.feature.journey.domain

import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.RoutingDefaults

/**
 * Tham số cấu hình cho [JourneyPlanner].
 */
data class PlanningConfig(
    val speedKmh: Double = DEFAULT_SPEED_KMH,
    val topStops: Int = DEFAULT_TOP_STOPS,
    val maxTransferWalkMeters: Int = DEFAULT_MAX_TRANSFER_WALK_METERS,
    val maxEndWalkMeters: Int = DEFAULT_MAX_END_WALK_METERS,
    val candidateRadiusMeters: Int = DEFAULT_CANDIDATE_RADIUS_METERS,
    val transferPenaltyWalkDedupeMeters: Int = DEFAULT_WALK_DEDUPE_METERS,
    val maxPlans: Int = DEFAULT_MAX_PLANS,
    val maxTransfers: Int = DEFAULT_MAX_TRANSFERS
) {
    init {
        require(speedKmh.isFinite() && speedKmh > 0.0) { "speedKmh must be finite and positive" }
        require(topStops > 0) { "topStops must be positive" }
        require(maxTransferWalkMeters >= 0) { "maxTransferWalkMeters must be non-negative" }
        require(maxEndWalkMeters >= 0) { "maxEndWalkMeters must be non-negative" }
        require(candidateRadiusMeters >= 0) { "candidateRadiusMeters must be non-negative" }
        require(transferPenaltyWalkDedupeMeters >= 0) {
            "transferPenaltyWalkDedupeMeters must be non-negative"
        }
        require(maxPlans > 0) { "maxPlans must be positive" }
        require(maxTransfers >= 0) { "maxTransfers must be non-negative" }
    }

    val speedMetersPerSecond: Double get() = speedKmh * 1000.0 / 3600.0

    companion object {
        const val DEFAULT_SPEED_KMH: Double = RoutingDefaults.DEFAULT_SPEED_KMH
        const val DEFAULT_TOP_STOPS: Int = 10
        const val DEFAULT_MAX_TRANSFER_WALK_METERS: Int = RoutingDefaults.DEFAULT_MAX_TRANSFER_WALK_METERS
        const val DEFAULT_MAX_END_WALK_METERS: Int = RoutingDefaults.DEFAULT_MAX_END_WALK_METERS
        const val DEFAULT_CANDIDATE_RADIUS_METERS: Int = 2000
        const val DEFAULT_WALK_DEDUPE_METERS: Int = 50
        const val DEFAULT_MAX_PLANS: Int = 3
        const val DEFAULT_MAX_TRANSFERS: Int = RoutingDefaults.DEFAULT_MAX_TRANSFERS
        const val MIN_MAX_ROUTES: Int = 1
        const val MAX_MAX_ROUTES: Int = 3
        const val DEFAULT_MAX_ROUTES: Int = 2
    }
}

enum class RankingMode {
    FEWEST_TRANSFERS,
    FASTEST,
    LEAST_WALKING
}

sealed interface Leg {
    data class Walk(
        val from: LatLng,
        val to: LatLng,
        val geometry: List<LatLng>,
        val meters: Double,
        val seconds: Int
    ) : Leg

    data class Ride(
        val routeId: Int,
        val directionId: String,
        val boardStationId: Int,
        val alightStationId: Int,
        val stopCount: Int,
        val geometry: List<LatLng>,
        val fareVnd: Int = 0,
        val seconds: Int = 0,
        val waitSeconds: Int = 0,
        val distanceMeters: Double = 0.0
    ) : Leg
}

data class PlanFare(
    val totalAmountVnd: Int,
    val legFaresVnd: List<Int>
)

data class Plan(
    val legs: List<Leg>,
    val totalSeconds: Int,
    val transferCount: Int,
    val walkMeters: Double,
    val fare: PlanFare
) {
    val totalDistanceMeters: Double
        get() = legs.sumOf { leg ->
            when (leg) {
                is Leg.Walk -> leg.meters
                is Leg.Ride -> leg.distanceMeters
            }
        }
}

sealed interface PlanResult {
    data class Ready(val plans: List<Plan>) : PlanResult
    data object NoRoute : PlanResult
    data object OriginTooFar : PlanResult
    data object DestinationTooFar : PlanResult
    data object WalkUnavailable : PlanResult
}

/**
 * Đổi thứ tự xếp hạng trên danh sách [Plan] đã dựng mà không chạy lại Dijkstra hay gọi mạng.
 */
fun List<Plan>.rankedBy(mode: RankingMode): List<Plan> = when (mode) {
    RankingMode.FEWEST_TRANSFERS -> sortedWith(
        compareBy<Plan>({ it.transferCount }, { it.totalSeconds }, { it.walkMeters })
    )
    RankingMode.FASTEST -> sortedWith(
        compareBy<Plan>({ it.totalSeconds }, { it.transferCount }, { it.walkMeters })
    )
    RankingMode.LEAST_WALKING -> sortedWith(
        compareBy<Plan>({ it.walkMeters }, { it.totalSeconds }, { it.transferCount })
    )
}

internal fun summarizeFares(faresVnd: List<Int>): PlanFare =
    PlanFare(totalAmountVnd = faresVnd.sum(), legFaresVnd = faresVnd)

fun interface RoutePlanner {
    suspend fun plan(origin: PlacePoint, destination: PlacePoint): PlanResult

    suspend fun plan(
        origin: PlacePoint,
        destination: PlacePoint,
        maxTransfers: Int
    ): PlanResult = plan(origin, destination)
}
