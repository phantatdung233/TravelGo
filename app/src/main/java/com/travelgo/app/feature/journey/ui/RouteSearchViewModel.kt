package com.travelgo.app.feature.journey.ui

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.domain.LocationResult
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.domain.isFreshAt
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.RouteDirection
import com.travelgo.app.core.model.Stop
import com.travelgo.app.feature.journey.domain.JourneyPlanner
import com.travelgo.app.feature.journey.domain.PlanOverlayMapper
import com.travelgo.app.feature.journey.domain.PlanResult
import com.travelgo.app.feature.journey.domain.PlanTimelineMapper
import com.travelgo.app.feature.journey.domain.PlanningConfig
import com.travelgo.app.feature.journey.domain.RankingMode
import com.travelgo.app.feature.journey.domain.RoutePlanner
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.rankedBy
import dagger.hilt.android.lifecycle.HiltViewModel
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
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

@HiltViewModel
class RouteSearchViewModel(
    private val dataRepository: DataRepository,
    private val favoritesRepository: FavoritesRepository,
    private val locationProvider: CurrentLocationProvider,
    private val plannerFactory: (BaselineData) -> RoutePlanner,
    private val initialFromId: Long? = null,
    private val initialToId: Long? = null,
    private val initialOriginPoint: PlacePoint? = null,
    private val initialDestinationPoint: PlacePoint? = null,
    private val searchHistoryRepository: SearchHistoryRepository? = null,
    private val favoriteStopsRepository: FavoriteStopsRepository? = null,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val clockMillis: () -> Long = { SystemClock.elapsedRealtime() },
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        favoritesRepository: FavoritesRepository,
        favoriteStopsRepository: FavoriteStopsRepository,
        walkRouteProvider: WalkRouteProvider,
        currentLocationProvider: CurrentLocationProvider,
        searchHistoryRepository: SearchHistoryRepository,
        savedStateHandle: SavedStateHandle
    ) : this(
        dataRepository = dataRepository,
        favoritesRepository = favoritesRepository,
        locationProvider = currentLocationProvider,
        plannerFactory = { data -> JourneyPlanner(data, walkRouteProvider) },
        initialFromId = savedStateHandle.readLongArg(ARG_FROM),
        initialToId = savedStateHandle.readLongArg(ARG_TO),
        initialOriginPoint = savedStateHandle.readPlacePoint(ARG_ORIG_NAME, ARG_ORIG_LAT, ARG_ORIG_LNG),
        initialDestinationPoint = savedStateHandle.readPlacePoint(ARG_DEST_NAME, ARG_DEST_LAT, ARG_DEST_LNG),
        searchHistoryRepository = searchHistoryRepository,
        favoriteStopsRepository = favoriteStopsRepository,
        savedStateHandle = savedStateHandle
    )

    private val mutableState = MutableStateFlow(
        withPresentation(
            RouteSearchUiState(
                origin = restorePoint(KEY_ORIGIN_PREFIX),
                destination = restorePoint(KEY_DEST_PREFIX),
                maxRoutes = restoreMaxRoutes()
            )
        )
    )
    val state = mutableState.asStateFlow()

    private val plannerMutex = Mutex()
    private var cachedPlanner: RoutePlanner? = null
    private var stopsById: Map<Int, Stop> = emptyMap()
    private var directionsById: Map<String, RouteDirection> = emptyMap()
    private var legacyFavoritePlaces: List<FavoritePlace> = emptyList()
    private var savedStopIds: Set<Int> = emptySet()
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
                    legacyFavoritePlaces = places
                    publishFavoriteChoices()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                legacyFavoritePlaces = emptyList()
                publishFavoriteChoices()
            }
        }
        favoriteStopsRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeSavedStopIds().collect { ids ->
                        savedStopIds = ids
                        publishFavoriteChoices()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    savedStopIds = emptySet()
                    publishFavoriteChoices()
                }
            }
        }
    }

    private fun publishFavoriteChoices() {
        val resolvedSavedStops = savedStopIds.mapNotNull { id -> stopsById[id] }
        val savedStopsAsPlaces = resolvedSavedStops.map { stop ->
            FavoritePlace(
                id = stop.id.toLong(),
                name = stop.name,
                label = null,
                group = null,
                lat = stop.location.latitude,
                lng = stop.location.longitude,
                createdAt = 0L
            )
        }
        val combined = if (savedStopsAsPlaces.isNotEmpty()) savedStopsAsPlaces else legacyFavoritePlaces
        mutableState.update { it.copy(favorites = combined, savedStops = resolvedSavedStops) }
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
        val planner = withContext(computeDispatcher) {
            plannerFactory(data)
        }
        cachedPlanner = planner
        stopsById = data.stops.associateBy { it.id }
        directionsById = data.directions.associateBy { it.id }
        publishFavoriteChoices()
        mutableState.update { current ->
            withPresentation(
                current.copy(
                    stations = data.stops,
                    routeNumbersById = data.routes.associate { route -> route.id to route.routeNo }
                )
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
                val originPoint = fetchFavoritePoint(initialFromId)
                val destinationPoint = fetchFavoritePoint(initialToId)
                if (originPoint != null) savePoint(KEY_ORIGIN_PREFIX, originPoint)
                if (destinationPoint != null) savePoint(KEY_DEST_PREFIX, destinationPoint)
                mutableState.update { current ->
                    withPresentation(
                        current.copy(
                            origin = originPoint ?: current.origin,
                            destination = destinationPoint ?: current.destination
                        )
                    )
                }
                if (initialFromId != null && initialToId != null &&
                    originPoint != null && destinationPoint != null
                ) {
                    search()
                }
            }
        } else {
            val freshOrigin = if (locationProvider.hasPermission()) {
                val lastKnown = locationProvider.lastKnownLocation()
                if (lastKnown != null && lastKnown.isFreshAt(clockMillis())) {
                    lastKnown.point
                } else {
                    null
                }
            } else {
                null
            }
            val originPoint = initialOriginPoint ?: freshOrigin?.toCurrentLocationPoint()
            val destinationPoint = initialDestinationPoint
            if (originPoint != null) savePoint(KEY_ORIGIN_PREFIX, originPoint)
            if (destinationPoint != null) savePoint(KEY_DEST_PREFIX, destinationPoint)
            if (originPoint != null || destinationPoint != null) {
                updateWithPresentation { current ->
                    current.copy(
                        origin = originPoint ?: current.origin,
                        destination = destinationPoint ?: current.destination,
                        currentLocation = freshOrigin ?: current.currentLocation
                    )
                }
            }
            if (initialOriginPoint != null && initialDestinationPoint != null) {
                search()
            }
        }
    }

    fun setOrigin(point: PlacePoint) {
        cancelActiveJobs()
        savePoint(KEY_ORIGIN_PREFIX, point)
        mutableState.update {
            withPresentation(
                it.copy(
                    origin = point,
                    status = RouteSearchStatus.Idle,
                    locationNotice = null,
                    isPlanDetailOpen = false
                )
            )
        }
    }

    fun setDestination(point: PlacePoint) {
        cancelActiveJobs()
        savePoint(KEY_DEST_PREFIX, point)
        mutableState.update {
            withPresentation(
                it.copy(
                    destination = point,
                    status = RouteSearchStatus.Idle,
                    locationNotice = null,
                    isPlanDetailOpen = false
                )
            )
        }
    }

    fun pickCurrentLocation(slot: PointSlot) {
        cancelActiveJobs()
        if (!locationProvider.hasPermission()) {
            updateWithPresentation {
                it.copy(status = RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied))
            }
            return
        }
        val lastKnown = locationProvider.lastKnownLocation()
        if (lastKnown != null && lastKnown.isFreshAt(clockMillis())) {
            assignCurrentLocation(slot, lastKnown.point)
            return
        }
        val reqId = requestVersion
        updateWithPresentation {
            it.copy(
                status = RouteSearchStatus.Resolving,
                locationNotice = null,
                isPlanDetailOpen = false
            )
        }
        locationPickJob = viewModelScope.launch {
            val freshPoint = resolveFreshLocation(reqId) ?: return@launch
            assignCurrentLocation(slot, freshPoint)
        }
    }

    fun onLocationPermissionResult(
        permissionState: LocationPermissionState,
        pendingSlot: PointSlot?
    ) {
        if (permissionState != LocationPermissionState.Granted) {
            cancelActiveJobs()
            updateWithPresentation {
                it.copy(status = RouteSearchStatus.LocationPermissionDenied(permissionState))
            }
            return
        }
        refreshCachedCurrentLocation()
        if (pendingSlot != null) {
            pickCurrentLocation(pendingSlot)
        } else {
            updateWithPresentation { current ->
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
            withPresentation(
                it.copy(
                    origin = newOrigin,
                    destination = newDestination,
                    status = RouteSearchStatus.Idle,
                    locationNotice = null,
                    isPlanDetailOpen = false
                )
            )
        }
    }

    fun setMaxRoutes(maxRoutes: Int) {
        val clamped = maxRoutes.coerceIn(
            PlanningConfig.MIN_MAX_ROUTES,
            PlanningConfig.MAX_MAX_ROUTES
        )
        if (clamped == mutableState.value.maxRoutes) return
        savedStateHandle[KEY_MAX_ROUTES] = clamped
        val shouldResearch = mutableState.value.origin != null &&
            mutableState.value.destination != null &&
            mutableState.value.status !is RouteSearchStatus.Idle
        if (shouldResearch) {
            cancelActiveJobs()
            mutableState.update {
                withPresentation(
                    it.copy(
                        maxRoutes = clamped,
                        status = RouteSearchStatus.Idle,
                        isPlanDetailOpen = false
                    )
                )
            }
            search()
        } else {
            mutableState.update {
                withPresentation(
                    it.copy(
                        maxRoutes = clamped,
                        isPlanDetailOpen = false
                    )
                )
            }
        }
    }

    fun selectPlan(index: Int) {
        mutableState.update { current ->
            val status = current.status
            if (status is RouteSearchStatus.Ready && index in status.plans.indices) {
                withPresentation(current.copy(status = status.copy(selectedIndex = index)))
            } else {
                current
            }
        }
    }

    fun openPlanDetail(index: Int) {
        mutableState.update { current ->
            val status = current.status
            if (status is RouteSearchStatus.Ready && index in status.plans.indices) {
                withPresentation(
                    current.copy(
                        status = status.copy(selectedIndex = index),
                        isPlanDetailOpen = true
                    )
                )
            } else {
                current
            }
        }
    }

    fun closePlanDetail() {
        mutableState.update { it.copy(isPlanDetailOpen = false) }
    }

    fun cancelSearch() {
        cancelActiveJobs()
        updateWithPresentation { current ->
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
            updateWithPresentation {
                it.copy(status = RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied))
            }
            return
        }

        initialArgsJob?.cancel()
        val reqId = ++requestVersion
        mutableState.update {
            withPresentation(
                it.copy(
                    status = RouteSearchStatus.Resolving,
                    locationNotice = null,
                    isPlanDetailOpen = false
                )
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
                    resolveFreshLocation(reqId) ?: return@launch
                }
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

            val planner = try {
                ensurePlanner()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                if (reqId == requestVersion) {
                    updateWithPresentation { it.copy(status = RouteSearchStatus.DataUnavailable) }
                }
                return@launch
            }

            val maxTransfers = (mutableState.value.maxRoutes - 1).coerceAtLeast(0)
            val result = try {
                withContext(computeDispatcher) {
                    planner.plan(resolvedOrigin, resolvedDestination, maxTransfers)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ensureActive()
                if (reqId == requestVersion) {
                    updateWithPresentation { it.copy(status = RouteSearchStatus.DataUnavailable) }
                }
                return@launch
            }

            ensureActive()
            if (reqId != requestVersion) return@launch

            val nextStatus = when (result) {
                is PlanResult.Ready -> {
                    val ranked = result.plans
                        .filter { it.transferCount <= maxTransfers }
                        .rankedBy(RankingMode.FEWEST_TRANSFERS)
                        .take(PlanningConfig.DEFAULT_MAX_PLANS)
                    if (ranked.isEmpty()) {
                        RouteSearchStatus.NoRoute
                    } else {
                        recordSearchHistory(resolvedOrigin, resolvedDestination)
                        RouteSearchStatus.Ready(
                            plans = ranked,
                            selectedIndex = 0
                        )
                    }
                }
                PlanResult.NoRoute -> RouteSearchStatus.NoRoute
                PlanResult.OriginTooFar -> RouteSearchStatus.OriginTooFar
                PlanResult.DestinationTooFar -> RouteSearchStatus.DestinationTooFar
                PlanResult.WalkUnavailable -> RouteSearchStatus.WalkUnavailable
            }
            mutableState.update { withPresentation(it.copy(status = nextStatus)) }
        }
    }

    private inline fun updateWithPresentation(
        crossinline transform: (RouteSearchUiState) -> RouteSearchUiState
    ) {
        mutableState.update { withPresentation(transform(it)) }
    }

    private fun withPresentation(state: RouteSearchUiState): RouteSearchUiState {
        val status = state.status
        val origin = state.origin
        val destination = state.destination
        if (status is RouteSearchStatus.Ready && origin != null && destination != null) {
            val selectedPlan = status.plans.getOrNull(status.selectedIndex)
            if (selectedPlan != null) {
                return state.copy(
                    selectedPlanOverlay = PlanOverlayMapper.map(
                        plan = selectedPlan,
                        origin = origin,
                        destination = destination,
                        stopsById = stopsById,
                        directionsById = directionsById
                    ),
                    selectedPlanTimeline = PlanTimelineMapper.map(
                        plan = selectedPlan,
                        destination = destination,
                        stopsById = stopsById,
                        directionsById = directionsById,
                        routeNumbersById = state.routeNumbersById
                    )
                )
            }
        }
        return state.copy(
            selectedPlanOverlay = PlanOverlayMapper.mapEndpointsOnly(origin, destination),
            selectedPlanTimeline = null,
            isPlanDetailOpen = false
        )
    }

    private suspend fun resolveFreshLocation(reqId: Long): LatLng? {
        val result = locationProvider.requestFreshLocation()
        coroutineContext.ensureActive()
        if (reqId != requestVersion) return null
        return when (result) {
            is LocationResult.Success -> result.fix.point
            LocationResult.PermissionDenied -> {
                updateWithPresentation {
                    it.copy(status = RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied))
                }
                null
            }
            LocationResult.Unavailable -> {
                updateWithPresentation {
                    it.copy(
                        status = RouteSearchStatus.Idle,
                        locationNotice = LOCATION_UNAVAILABLE_NOTICE
                    )
                }
                null
            }
        }
    }

    private suspend fun fetchFavoritePoint(id: Long?): PlacePoint? {
        if (id == null) return null
        return try {
            favoritesRepository.getById(id)?.toPlacePoint()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun assignCurrentLocation(slot: PointSlot, point: LatLng) {
        val placePoint = point.toCurrentLocationPoint()
        val keyPrefix = if (slot == PointSlot.ORIGIN) KEY_ORIGIN_PREFIX else KEY_DEST_PREFIX
        savePoint(keyPrefix, placePoint)
        mutableState.update { current ->
            withPresentation(
                current.copy(
                    origin = if (slot == PointSlot.ORIGIN) placePoint else current.origin,
                    destination = if (slot == PointSlot.DESTINATION) placePoint else current.destination,
                    currentLocation = point,
                    status = RouteSearchStatus.Idle,
                    locationNotice = null,
                    isPlanDetailOpen = false
                )
            )
        }
    }

    private fun recordSearchHistory(origin: PlacePoint, destination: PlacePoint) {
        val repo = searchHistoryRepository ?: return
        viewModelScope.launch {
            try {
                repo.record(origin, destination)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Không làm ảnh hưởng kết quả tìm đường nếu ghi lịch sử thất bại.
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

    private fun restoreMaxRoutes(): Int {
        val stored = savedStateHandle.get<Int>(KEY_MAX_ROUTES) ?: return PlanningConfig.DEFAULT_MAX_ROUTES
        return stored.coerceIn(PlanningConfig.MIN_MAX_ROUTES, PlanningConfig.MAX_MAX_ROUTES)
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

        const val ARG_FROM: String = "from"
        const val ARG_TO: String = "to"
        const val ARG_ORIG_NAME: String = "origName"
        const val ARG_ORIG_LAT: String = "origLat"
        const val ARG_ORIG_LNG: String = "origLng"
        const val ARG_DEST_NAME: String = "destName"
        const val ARG_DEST_LAT: String = "destLat"
        const val ARG_DEST_LNG: String = "destLng"

        private const val KEY_ORIGIN_PREFIX = "route_search_origin"
        private const val KEY_DEST_PREFIX = "route_search_dest"
        private const val KEY_MAX_ROUTES = "route_search_max_routes"
        private const val KEY_INITIAL_ARGS_APPLIED = "route_search_initial_args_applied"
    }
}

private fun SavedStateHandle.readLongArg(key: String): Long? = when (val raw = get<Any?>(key)) {
    is Long -> raw
    is Int -> raw.toLong()
    is String -> raw.toLongOrNull()
    else -> null
}

private fun SavedStateHandle.readDoubleArg(key: String): Double? = when (val raw = get<Any?>(key)) {
    is Double -> raw
    is Float -> raw.toDouble()
    is Number -> raw.toDouble()
    is String -> raw.toDoubleOrNull()
    else -> null
}

private fun SavedStateHandle.readPlacePoint(
    nameKey: String,
    latKey: String,
    lngKey: String
): PlacePoint? {
    val name = (get<Any?>(nameKey) as? String)?.takeIf { it.isNotBlank() } ?: return null
    val lat = readDoubleArg(latKey) ?: return null
    val lng = readDoubleArg(lngKey) ?: return null
    return PlacePoint(
        name = name,
        lat = lat,
        lng = lng,
        source = PlaceSource.Address
    )
}
