package com.example.travelgo.ui.routesearch

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.travelgo.domain.CurrentLocationProvider
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.LocationResult
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.Plan
import com.example.travelgo.domain.PlanResult
import com.example.travelgo.domain.PlanningConfig
import com.example.travelgo.domain.RankingMode
import com.example.travelgo.domain.RoutePlanner
import com.example.travelgo.domain.isFreshAt
import com.example.travelgo.domain.model.BaselineData
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.domain.model.Stop
import com.example.travelgo.domain.rankedBy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class PointSlot {
    ORIGIN,
    DESTINATION
}

sealed interface RouteSearchStatus {
    data object Idle : RouteSearchStatus
    data object Resolving : RouteSearchStatus
    data class Ready(
        val plans: List<Plan>,
        val selectedIndex: Int = 0,
        val rankingMode: RankingMode = RankingMode.FEWEST_TRANSFERS
    ) : RouteSearchStatus

    data object NoRoute : RouteSearchStatus
    data object OriginTooFar : RouteSearchStatus
    data object DestinationTooFar : RouteSearchStatus
    data object WalkUnavailable : RouteSearchStatus
    data object LocationPermissionDenied : RouteSearchStatus
}

data class RouteSearchUiState(
    val origin: PlacePoint? = null,
    val destination: PlacePoint? = null,
    val rankingMode: RankingMode = RankingMode.FEWEST_TRANSFERS,
    val status: RouteSearchStatus = RouteSearchStatus.Idle,
    val favorites: List<FavoritePlace> = emptyList(),
    val stations: List<Stop> = emptyList(),
    val routeNumbersById: Map<Int, String> = emptyMap(),
    val currentLocation: LatLng? = null,
    val locationNotice: String? = null
) {
    val canSearch: Boolean
        get() = origin != null && destination != null && status !is RouteSearchStatus.Resolving
}

class RouteSearchViewModel(
    private val dataRepository: DataRepository,
    private val favoritesRepository: FavoritesRepository,
    private val locationProvider: CurrentLocationProvider,
    private val plannerFactory: (BaselineData) -> RoutePlanner,
    private val initialFromId: Long? = null,
    private val initialToId: Long? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val clockMillis: () -> Long = { SystemClock.elapsedRealtime() },
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val mutableState = MutableStateFlow(
        RouteSearchUiState(
            origin = restorePoint(KEY_ORIGIN_PREFIX),
            destination = restorePoint(KEY_DEST_PREFIX),
            rankingMode = restoreRankingMode()
        )
    )
    val state = mutableState.asStateFlow()

    private val plannerMutex = Mutex()
    private var cachedPlanner: RoutePlanner? = null
    private var initialArgsJob: Job? = null
    private var searchJob: Job? = null
    private var locationPickJob: Job? = null
    private var requestVersion: Long = 0L

    init {
        observeFavorites()
        preloadBaseline()
        refreshCachedCurrentLocation()

        val initialApplied = savedStateHandle.get<Boolean>(KEY_INITIAL_ARGS_APPLIED) == true
        if (!initialApplied) {
            savedStateHandle[KEY_INITIAL_ARGS_APPLIED] = true
            applyInitialState()
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            try {
                favoritesRepository.observeAll().collect { places ->
                    mutableState.update { it.copy(favorites = places) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mutableState.update { it.copy(favorites = emptyList()) }
            }
        }
    }

    private fun preloadBaseline() {
        viewModelScope.launch {
            try {
                ensurePlanner()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Lỗi tải nền sẽ được báo khi người dùng thực hiện tìm đường.
            }
        }
    }

    private suspend fun ensurePlanner(): RoutePlanner = plannerMutex.withLock {
        cachedPlanner?.let { return@withLock it }
        val data = dataRepository.loadBaseline()
        val planner = plannerFactory(data)
        cachedPlanner = planner
        mutableState.update {
            it.copy(
                stations = data.stops,
                routeNumbersById = data.routes.associate { route -> route.id to route.routeNo }
            )
        }
        planner
    }

    private fun refreshCachedCurrentLocation() {
        if (!locationProvider.hasPermission()) {
            mutableState.update { it.copy(currentLocation = null) }
            return
        }
        val lastKnown = locationProvider.lastKnownLocation()
        if (lastKnown != null) {
            mutableState.update { it.copy(currentLocation = lastKnown.point) }
        }
    }

    private fun applyInitialState() {
        if (initialFromId != null || initialToId != null) {
            initialArgsJob = viewModelScope.launch {
                val fromPlace = initialFromId?.let { id ->
                    try {
                        favoritesRepository.getById(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                val toPlace = initialToId?.let { id ->
                    try {
                        favoritesRepository.getById(id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                val originPoint = fromPlace?.toPlacePoint()
                val destinationPoint = toPlace?.toPlacePoint()
                if (originPoint != null) savePoint(KEY_ORIGIN_PREFIX, originPoint)
                if (destinationPoint != null) savePoint(KEY_DEST_PREFIX, destinationPoint)
                mutableState.update { current ->
                    current.copy(
                        origin = originPoint ?: current.origin,
                        destination = destinationPoint ?: current.destination
                    )
                }
                if (initialFromId != null && initialToId != null &&
                    originPoint != null && destinationPoint != null
                ) {
                    search()
                }
            }
        } else if (locationProvider.hasPermission()) {
            val lastKnown = locationProvider.lastKnownLocation()
            if (lastKnown != null && lastKnown.isFreshAt(clockMillis())) {
                val point = lastKnown.point.toCurrentLocationPoint()
                savePoint(KEY_ORIGIN_PREFIX, point)
                mutableState.update {
                    it.copy(
                        origin = point,
                        currentLocation = lastKnown.point
                    )
                }
            }
        }
    }

    fun setOrigin(point: PlacePoint) {
        cancelActiveJobs()
        savePoint(KEY_ORIGIN_PREFIX, point)
        mutableState.update {
            it.copy(
                origin = point,
                status = RouteSearchStatus.Idle,
                locationNotice = null
            )
        }
    }

    fun setDestination(point: PlacePoint) {
        cancelActiveJobs()
        savePoint(KEY_DEST_PREFIX, point)
        mutableState.update {
            it.copy(
                destination = point,
                status = RouteSearchStatus.Idle,
                locationNotice = null
            )
        }
    }

    fun pickCurrentLocation(slot: PointSlot) {
        cancelActiveJobs()
        if (!locationProvider.hasPermission()) {
            mutableState.update {
                it.copy(status = RouteSearchStatus.LocationPermissionDenied)
            }
            return
        }
        val lastKnown = locationProvider.lastKnownLocation()
        if (lastKnown != null && lastKnown.isFreshAt(clockMillis())) {
            assignCurrentLocation(slot, lastKnown.point)
            return
        }
        val reqId = requestVersion
        mutableState.update {
            it.copy(
                status = RouteSearchStatus.Resolving,
                locationNotice = null
            )
        }
        locationPickJob = viewModelScope.launch {
            val result = locationProvider.requestFreshLocation()
            ensureActive()
            if (reqId != requestVersion) return@launch
            when (result) {
                is LocationResult.Success -> assignCurrentLocation(slot, result.fix.point)
                LocationResult.PermissionDenied -> {
                    mutableState.update { it.copy(status = RouteSearchStatus.LocationPermissionDenied) }
                }
                LocationResult.Unavailable -> {
                    mutableState.update {
                        it.copy(
                            status = RouteSearchStatus.Idle,
                            locationNotice = LOCATION_UNAVAILABLE_NOTICE
                        )
                    }
                }
            }
        }
    }

    fun onLocationPermissionDenied() {
        cancelActiveJobs()
        mutableState.update { it.copy(status = RouteSearchStatus.LocationPermissionDenied) }
    }

    fun onLocationPermissionResult(granted: Boolean, pendingSlot: PointSlot?) {
        if (!granted) {
            onLocationPermissionDenied()
            return
        }
        refreshCachedCurrentLocation()
        if (pendingSlot != null) {
            pickCurrentLocation(pendingSlot)
        } else {
            mutableState.update { current ->
                if (current.status is RouteSearchStatus.LocationPermissionDenied) {
                    current.copy(status = RouteSearchStatus.Idle)
                } else {
                    current
                }
            }
        }
    }

    fun swapPoints() {
        cancelActiveJobs()
        val current = mutableState.value
        val newOrigin = current.destination
        val newDestination = current.origin
        savePoint(KEY_ORIGIN_PREFIX, newOrigin)
        savePoint(KEY_DEST_PREFIX, newDestination)
        mutableState.update {
            it.copy(
                origin = newOrigin,
                destination = newDestination,
                status = RouteSearchStatus.Idle,
                locationNotice = null
            )
        }
    }

    fun setRankingMode(mode: RankingMode) {
        savedStateHandle[KEY_RANKING_MODE] = mode.name
        mutableState.update { current ->
            val updatedStatus = when (val status = current.status) {
                is RouteSearchStatus.Ready -> status.copy(
                    plans = status.plans.rankedBy(mode).take(PlanningConfig.DEFAULT_MAX_PLANS),
                    selectedIndex = 0,
                    rankingMode = mode
                )
                else -> status
            }
            current.copy(
                rankingMode = mode,
                status = updatedStatus
            )
        }
    }

    fun selectPlan(index: Int) {
        mutableState.update { current ->
            val status = current.status
            if (status is RouteSearchStatus.Ready && index in status.plans.indices) {
                current.copy(status = status.copy(selectedIndex = index))
            } else {
                current
            }
        }
    }

    fun cancelSearch() {
        cancelActiveJobs()
        mutableState.update { current ->
            if (current.status is RouteSearchStatus.Resolving) {
                current.copy(status = RouteSearchStatus.Idle)
            } else {
                current
            }
        }
    }

    fun clearLocationNotice() {
        mutableState.update { it.copy(locationNotice = null) }
    }

    fun search() {
        val current = mutableState.value
        if (current.status is RouteSearchStatus.Resolving) return
        val origin = current.origin ?: return
        val destination = current.destination ?: return

        val usesCurrentLocation = origin.source == PlaceSource.CurrentLocation ||
            destination.source == PlaceSource.CurrentLocation
        if (usesCurrentLocation && !locationProvider.hasPermission()) {
            mutableState.update { it.copy(status = RouteSearchStatus.LocationPermissionDenied) }
            return
        }

        initialArgsJob?.cancel()
        val reqId = ++requestVersion
        mutableState.update {
            it.copy(
                status = RouteSearchStatus.Resolving,
                locationNotice = null
            )
        }

        searchJob = viewModelScope.launch {
            var resolvedOrigin = origin
            var resolvedDestination = destination

            if (usesCurrentLocation) {
                val now = clockMillis()
                val lastKnown = locationProvider.lastKnownLocation()
                val freshPoint = if (lastKnown != null && lastKnown.isFreshAt(now)) {
                    lastKnown.point
                } else {
                    when (val locResult = locationProvider.requestFreshLocation()) {
                        is LocationResult.Success -> locResult.fix.point
                        LocationResult.PermissionDenied -> {
                            ensureActive()
                            if (reqId == requestVersion) {
                                mutableState.update {
                                    it.copy(status = RouteSearchStatus.LocationPermissionDenied)
                                }
                            }
                            return@launch
                        }
                        LocationResult.Unavailable -> null
                    }
                }
                ensureActive()
                if (reqId != requestVersion) return@launch
                if (freshPoint != null) {
                    mutableState.update { it.copy(currentLocation = freshPoint) }
                    if (resolvedOrigin.source == PlaceSource.CurrentLocation) {
                        resolvedOrigin = freshPoint.toCurrentLocationPoint()
                        savePoint(KEY_ORIGIN_PREFIX, resolvedOrigin)
                    }
                    if (resolvedDestination.source == PlaceSource.CurrentLocation) {
                        resolvedDestination = freshPoint.toCurrentLocationPoint()
                        savePoint(KEY_DEST_PREFIX, resolvedDestination)
                    }
                    mutableState.update {
                        it.copy(origin = resolvedOrigin, destination = resolvedDestination)
                    }
                }
            }

            val planner = try {
                ensurePlanner()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                if (reqId == requestVersion) {
                    mutableState.update { it.copy(status = RouteSearchStatus.WalkUnavailable) }
                }
                return@launch
            }

            val result = try {
                withContext(computeDispatcher) {
                    planner.plan(resolvedOrigin, resolvedDestination)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                PlanResult.WalkUnavailable
            }

            ensureActive()
            if (reqId != requestVersion) return@launch

            val rankingMode = mutableState.value.rankingMode
            val nextStatus = when (result) {
                is PlanResult.Ready -> {
                    val ranked = result.plans
                        .rankedBy(rankingMode)
                        .take(PlanningConfig.DEFAULT_MAX_PLANS)
                    if (ranked.isEmpty()) {
                        RouteSearchStatus.NoRoute
                    } else {
                        RouteSearchStatus.Ready(
                            plans = ranked,
                            selectedIndex = 0,
                            rankingMode = rankingMode
                        )
                    }
                }
                PlanResult.NoRoute -> RouteSearchStatus.NoRoute
                PlanResult.OriginTooFar -> RouteSearchStatus.OriginTooFar
                PlanResult.DestinationTooFar -> RouteSearchStatus.DestinationTooFar
                PlanResult.WalkUnavailable -> RouteSearchStatus.WalkUnavailable
            }
            mutableState.update { it.copy(status = nextStatus) }
        }
    }

    private fun assignCurrentLocation(slot: PointSlot, point: LatLng) {
        val placePoint = point.toCurrentLocationPoint()
        when (slot) {
            PointSlot.ORIGIN -> {
                savePoint(KEY_ORIGIN_PREFIX, placePoint)
                mutableState.update {
                    it.copy(
                        origin = placePoint,
                        currentLocation = point,
                        status = RouteSearchStatus.Idle,
                        locationNotice = null
                    )
                }
            }
            PointSlot.DESTINATION -> {
                savePoint(KEY_DEST_PREFIX, placePoint)
                mutableState.update {
                    it.copy(
                        destination = placePoint,
                        currentLocation = point,
                        status = RouteSearchStatus.Idle,
                        locationNotice = null
                    )
                }
            }
        }
    }

    private fun cancelActiveJobs() {
        initialArgsJob?.cancel()
        searchJob?.cancel()
        locationPickJob?.cancel()
        requestVersion++
    }

    private fun savePoint(prefix: String, point: PlacePoint?) {
        if (point == null) {
            savedStateHandle.remove<String>("${prefix}_name")
            savedStateHandle.remove<Double>("${prefix}_lat")
            savedStateHandle.remove<Double>("${prefix}_lng")
            savedStateHandle.remove<String>("${prefix}_source")
        } else {
            savedStateHandle["${prefix}_name"] = point.name
            savedStateHandle["${prefix}_lat"] = point.lat
            savedStateHandle["${prefix}_lng"] = point.lng
            savedStateHandle["${prefix}_source"] = point.source.name
        }
    }

    private fun restorePoint(prefix: String): PlacePoint? {
        val name = savedStateHandle.get<String>("${prefix}_name") ?: return null
        val lat = savedStateHandle.get<Double>("${prefix}_lat") ?: return null
        val lng = savedStateHandle.get<Double>("${prefix}_lng") ?: return null
        val sourceName = savedStateHandle.get<String>("${prefix}_source") ?: return null
        val source = PlaceSource.entries.firstOrNull { it.name == sourceName } ?: return null
        return PlacePoint(name = name, lat = lat, lng = lng, source = source)
    }

    private fun restoreRankingMode(): RankingMode {
        val name = savedStateHandle.get<String>(KEY_RANKING_MODE) ?: return RankingMode.FEWEST_TRANSFERS
        return RankingMode.entries.firstOrNull { it.name == name } ?: RankingMode.FEWEST_TRANSFERS
    }

    private fun FavoritePlace.toPlacePoint(): PlacePoint = PlacePoint(
        name = name,
        lat = lat,
        lng = lng,
        source = PlaceSource.Favorite
    )

    private fun LatLng.toCurrentLocationPoint(): PlacePoint = PlacePoint(
        name = CURRENT_LOCATION_NAME,
        lat = latitude,
        lng = longitude,
        source = PlaceSource.CurrentLocation
    )

    companion object {
        const val CURRENT_LOCATION_NAME: String = "Vị trí hiện tại"
        const val LOCATION_UNAVAILABLE_NOTICE: String =
            "Chưa lấy được vị trí hiện tại. Thử lại hoặc chọn điểm thủ công."

        private const val KEY_ORIGIN_PREFIX = "route_search_origin"
        private const val KEY_DEST_PREFIX = "route_search_dest"
        private const val KEY_RANKING_MODE = "route_search_ranking_mode"
        private const val KEY_INITIAL_ARGS_APPLIED = "route_search_initial_args_applied"
    }
}
