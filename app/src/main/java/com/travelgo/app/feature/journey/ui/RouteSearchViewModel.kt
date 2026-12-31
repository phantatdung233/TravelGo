package com.travelgo.app.feature.journey.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.travelgo.app.core.domain.CurrentLocationProvider
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.ElapsedClock
import com.travelgo.app.core.domain.FavoriteStopsRepository
import com.travelgo.app.core.domain.LocationResult
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.domain.isFreshAt
import com.travelgo.app.core.model.BaselineData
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
    private val locationProvider: CurrentLocationProvider,
    private val plannerFactory: (BaselineData) -> RoutePlanner,
    private val initialOriginPoint: PlacePoint? = null,
    private val initialDestinationPoint: PlacePoint? = null,
    private val searchHistoryRepository: SearchHistoryRepository? = null,
    private val favoriteStopsRepository: FavoriteStopsRepository? = null,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val clock: ElapsedClock = ElapsedClock { 0L },
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    @Inject
    constructor(
        dataRepository: DataRepository,
        favoriteStopsRepository: FavoriteStopsRepository,
        walkRouteProvider: WalkRouteProvider,
        currentLocationProvider: CurrentLocationProvider,
        searchHistoryRepository: SearchHistoryRepository,
        clock: ElapsedClock,
        savedStateHandle: SavedStateHandle
    ) : this(
        dataRepository = dataRepository,
        locationProvider = currentLocationProvider,
        plannerFactory = { data -> JourneyPlanner(data, walkRouteProvider) },
        initialOriginPoint = RouteSearchSavedState.readInitialOrigin(savedStateHandle),
        initialDestinationPoint = RouteSearchSavedState.readInitialDestination(savedStateHandle),
        searchHistoryRepository = searchHistoryRepository,
        favoriteStopsRepository = favoriteStopsRepository,
        savedStateHandle = savedStateHandle,
        clock = clock
    )

    private val savedState = RouteSearchSavedState(savedStateHandle)

    private val mutableState = MutableStateFlow(
        withPresentation(
            RouteSearchUiState(
                origin = savedState.restoreOrigin(),
                destination = savedState.restoreDestination(),
                maxRoutes = savedState.restoreMaxRoutes()
            )
        )
    )
    val state = mutableState.asStateFlow()

    private val plannerMutex = Mutex()
    private var cachedPlanner: RoutePlanner? = null
    private var stopsById: Map<Int, Stop> = emptyMap()
    private var directionsById: Map<String, RouteDirection> = emptyMap()
    private var savedStopIds: Set<Int> = emptySet()
    private var searchJob: Job? = null
    private var locationPickJob: Job? = null
    private var requestVersion: Long = 0L

    init {
        observeSavedStops()
        preloadBaseline()
        refreshCachedCurrentLocation()

        if (savedState.consumeInitialArgsApplied()) {
            applyInitialState()
        }
    }

    private fun observeSavedStops() {
        favoriteStopsRepository?.let { repo ->
            viewModelScope.launch {
                try {
                    repo.observeSavedStopIds().collect { ids ->
                        savedStopIds = ids
                        publishSavedStops()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    savedStopIds = emptySet()
                    publishSavedStops()
                }
            }
        }
    }

    private fun publishSavedStops() {
        val resolvedSavedStops = savedStopIds.mapNotNull { id -> stopsById[id] }
        mutableState.update { it.copy(savedStops = resolvedSavedStops) }
    }

    private fun preloadBaseline() {
        viewModelScope.launch {
            try {
                ensurePlanner()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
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
        publishSavedStops()
        mutableState.update { current ->
            withPresentation(
                current.copy(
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
        val freshOrigin = if (locationProvider.hasPermission()) {
            val lastKnown = locationProvider.lastKnownLocation()
            if (lastKnown != null && lastKnown.isFreshAt(clock.elapsedRealtimeMillis())) {
                lastKnown.point
            } else {
                null
            }
        } else {
            null
        }
        val originPoint = initialOriginPoint ?: freshOrigin?.toCurrentLocationPoint()
        val destinationPoint = initialDestinationPoint
        if (originPoint != null) savedState.saveOrigin(originPoint)
        if (destinationPoint != null) savedState.saveDestination(destinationPoint)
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

    fun setOrigin(point: PlacePoint) {
        cancelActiveJobs()
        savedState.saveOrigin(point)
        updateWithPresentation {
            it.copy(
                origin = point,
                status = RouteSearchStatus.Idle,
                locationNotice = null,
                isPlanDetailOpen = false
            )
        }
    }

    fun setDestination(point: PlacePoint) {
        cancelActiveJobs()
        savedState.saveDestination(point)
        updateWithPresentation {
            it.copy(
                destination = point,
                status = RouteSearchStatus.Idle,
                locationNotice = null,
                isPlanDetailOpen = false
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
        if (lastKnown != null && lastKnown.isFreshAt(clock.elapsedRealtimeMillis())) {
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
        savedState.saveOrigin(newOrigin)
        savedState.saveDestination(newDestination)
        updateWithPresentation {
            it.copy(
                origin = newOrigin,
                destination = newDestination,
                status = RouteSearchStatus.Idle,
                locationNotice = null,
                isPlanDetailOpen = false
            )
        }
    }

    fun setMaxRoutes(maxRoutes: Int) {
        val clamped = maxRoutes.coerceIn(
            PlanningConfig.MIN_MAX_ROUTES,
            PlanningConfig.MAX_MAX_ROUTES
        )
        if (clamped == mutableState.value.maxRoutes) return
        savedState.saveMaxRoutes(clamped)
        val shouldResearch = mutableState.value.origin != null &&
            mutableState.value.destination != null &&
            mutableState.value.status !is RouteSearchStatus.Idle
        if (shouldResearch) {
            cancelActiveJobs()
            updateWithPresentation {
                it.copy(
                    maxRoutes = clamped,
                    status = RouteSearchStatus.Idle,
                    isPlanDetailOpen = false
                )
            }
            search()
        } else {
            updateWithPresentation {
                it.copy(
                    maxRoutes = clamped,
                    isPlanDetailOpen = false
                )
            }
        }
    }

    fun selectPlan(index: Int) {
        updateWithPresentation { current ->
            val status = current.status
            if (status is RouteSearchStatus.Ready && index in status.plans.indices) {
                current.copy(status = status.copy(selectedIndex = index))
            } else {
                current
            }
        }
    }

    fun openPlanDetail(index: Int) {
        updateWithPresentation { current ->
            val status = current.status
            if (status is RouteSearchStatus.Ready && index in status.plans.indices) {
                current.copy(
                    status = status.copy(selectedIndex = index),
                    isPlanDetailOpen = true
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

        val reqId = ++requestVersion
        updateWithPresentation {
            it.copy(
                status = RouteSearchStatus.Resolving,
                locationNotice = null,
                isPlanDetailOpen = false
            )
        }

        searchJob = viewModelScope.launch {
            val resolvedEndpoints = resolveCurrentLocationEndpoints(
                origin = origin,
                destination = destination,
                usesCurrentLocation = usesCurrentLocation,
                reqId = reqId
            ) ?: return@launch
            val (resolvedOrigin, resolvedDestination) = resolvedEndpoints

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
            updateWithPresentation { it.copy(status = nextStatus) }
        }
    }

    private suspend fun resolveCurrentLocationEndpoints(
        origin: PlacePoint,
        destination: PlacePoint,
        usesCurrentLocation: Boolean,
        reqId: Long
    ): Pair<PlacePoint, PlacePoint>? {
        if (!usesCurrentLocation) return origin to destination
        val now = clock.elapsedRealtimeMillis()
        val lastKnown = locationProvider.lastKnownLocation()
        val freshPoint = if (lastKnown != null && lastKnown.isFreshAt(now)) {
            lastKnown.point
        } else {
            resolveFreshLocation(reqId) ?: return null
        }
        mutableState.update { it.copy(currentLocation = freshPoint) }
        val resolvedOrigin = if (origin.source == PlaceSource.CurrentLocation) {
            freshPoint.toCurrentLocationPoint().also(savedState::saveOrigin)
        } else {
            origin
        }
        val resolvedDestination = if (destination.source == PlaceSource.CurrentLocation) {
            freshPoint.toCurrentLocationPoint().also(savedState::saveDestination)
        } else {
            destination
        }
        mutableState.update { it.copy(origin = resolvedOrigin, destination = resolvedDestination) }
        return resolvedOrigin to resolvedDestination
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

    private fun assignCurrentLocation(slot: PointSlot, point: LatLng) {
        val placePoint = point.toCurrentLocationPoint()
        savedState.savePointForSlot(slot, placePoint)
        updateWithPresentation { current ->
            current.copy(
                origin = if (slot == PointSlot.ORIGIN) placePoint else current.origin,
                destination = if (slot == PointSlot.DESTINATION) placePoint else current.destination,
                currentLocation = point,
                status = RouteSearchStatus.Idle,
                locationNotice = null,
                isPlanDetailOpen = false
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
            }
        }
    }

    private fun cancelActiveJobs() {
        searchJob?.cancel()
        locationPickJob?.cancel()
        requestVersion++
    }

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

        const val ARG_ORIG_NAME: String = "origName"
        const val ARG_ORIG_LAT: String = "origLat"
        const val ARG_ORIG_LNG: String = "origLng"
        const val ARG_DEST_NAME: String = "destName"
        const val ARG_DEST_LAT: String = "destLat"
        const val ARG_DEST_LNG: String = "destLng"
    }
}
