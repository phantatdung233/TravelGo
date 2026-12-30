package com.travelgo.app.acceptance

import com.travelgo.app.core.baseline.AssetDataRepository
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.domain.LocationFix
import com.travelgo.app.core.domain.LocationResult
import com.travelgo.app.core.domain.haversineMeters
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.feature.journey.domain.JourneyPlanner
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.ui.RouteSearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

@Serializable
enum class CaseCategory {
    DIRECT,
    ONE_TRANSFER,
    NO_ROUTE,
    ORIGIN_TOO_FAR,
    DESTINATION_TOO_FAR
}

@Serializable
enum class TransferType {
    SAME_STOP,
    DIFFERENT_STOP
}

@Serializable
data class AcceptanceFixture(
    val schemaVersion: Int,
    val datasetVersion: String,
    val walkModel: AcceptanceWalkModel,
    val summary: AcceptanceSummary,
    val cases: List<AcceptanceCase>
)

@Serializable
data class AcceptanceWalkModel(
    val type: String,
    val distanceFactor: Double,
    val candidateRadiusMeters: Int,
    val topStops: Int,
    val maxEndWalkMeters: Int,
    val maxTransferWalkMeters: Int
)

@Serializable
data class AcceptanceSummary(
    val total: Int,
    val direct: Int,
    val oneTransfer: Int,
    val noRoute: Int,
    val originTooFar: Int,
    val destinationTooFar: Int
)

@Serializable
data class AcceptanceCase(
    val id: String,
    val name: String,
    val category: CaseCategory,
    val transferType: TransferType? = null,
    val origin: AcceptancePoint,
    val destination: AcceptancePoint,
    val acceptableRoutes: List<AcceptableRoute>,
    val notes: String
)

@Serializable
data class AcceptancePoint(
    val name: String,
    val lat: Double,
    val lng: Double,
    val nearestStopId: Int,
    val nearestStopDistanceMeters: Double
) {
    val location: LatLng get() = LatLng(lat, lng)
    fun toPlacePoint(source: PlaceSource = PlaceSource.MapPin): PlacePoint =
        PlacePoint(name = name, lat = lat, lng = lng, source = source)
}

@Serializable
data class AcceptableRoute(
    val legs: List<AcceptableLeg>,
    val transferWalk: TransferWalkInfo? = null
)

@Serializable
data class AcceptableLeg(
    val routeId: Int,
    val routeNo: String,
    val directionId: String,
    val boardStationId: Int,
    val boardStationOrder: Int,
    val alightStationId: Int,
    val alightStationOrder: Int
)

@Serializable
data class TransferWalkInfo(
    val fromStationId: Int,
    val toStationId: Int,
    val straightMeters: Double,
    val estimatedWalkMeters: Double
)

internal fun loadAcceptanceFixture(): AcceptanceFixture {
    val jsonStream = AcceptanceFixture::class.java.classLoader
        ?.getResourceAsStream("acceptance/cases.json")
        ?: error("Missing test resource acceptance/cases.json on classpath")
    val rawJson = jsonStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    return Json.decodeFromString(AcceptanceFixture.serializer(), rawJson)
}

internal fun readTestBaselineResource(name: String): ByteArray {
    val stream = AcceptanceFixture::class.java.classLoader
        ?.getResourceAsStream("baseline/$name")
        ?: error("Missing test resource baseline/$name on classpath")
    return stream.use { it.readBytes() }
}

internal suspend fun loadRealBaseline(): BaselineData {
    val repo = AssetDataRepository(::readTestBaselineResource)
    return repo.loadBaseline()
}

internal fun deterministicAcceptanceWalkProvider(
    distanceFactor: Double = 1.25
): WalkRouteProvider = object : WalkRouteProvider {
    override suspend fun route(from: LatLng, to: LatLng): WalkResult {
        val meters = haversineMeters(from, to) * distanceFactor
        return WalkResult.Ok(
            geometry = listOf(from, to),
            distanceMeters = meters,
            durationSeconds = (meters / 1.25).roundToInt(),
            source = WalkSource.Cache,
            retrievedAt = 0L
        )
    }
}

internal fun buildAcceptanceRouteSearchViewModel(
    baseline: BaselineData,
    distanceFactor: Double
): RouteSearchViewModel = RouteSearchViewModel(
    dataRepository = object : DataRepository {
        override suspend fun loadBaseline() = baseline
    },
    favoritesRepository = object : FavoritesRepository {
        private val flow = MutableStateFlow<List<FavoritePlace>>(emptyList())
        override fun observeAll(): Flow<List<FavoritePlace>> = flow
        override suspend fun getAll(): List<FavoritePlace> = emptyList()
        override suspend fun getById(id: Long): FavoritePlace? = null
        override suspend fun save(
            name: String,
            defaultName: String,
            label: String?,
            group: String?,
            lat: Double,
            lng: Double
        ) = 0L
        override suspend fun update(place: FavoritePlace) = Unit
        override suspend fun assignReservedLabel(placeId: Long, label: String?) = Unit
        override suspend fun delete(id: Long) = Unit
    },
    locationProvider = object : CurrentLocationProvider {
        override fun hasPermission() = false
        override fun lastKnownLocation(): LocationFix? = null
        override suspend fun requestFreshLocation() = LocationResult.PermissionDenied
    },
    plannerFactory = { data ->
        JourneyPlanner(data, deterministicAcceptanceWalkProvider(distanceFactor))
    },
    computeDispatcher = Dispatchers.Unconfined
)
