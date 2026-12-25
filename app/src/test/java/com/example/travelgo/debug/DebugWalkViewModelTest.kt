package com.example.travelgo.debug

import com.example.travelgo.debug.walk.DebugWalkUiState
import com.example.travelgo.debug.walk.DebugWalkViewModel
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkRouteProvider
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebugWalkViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun emptyUntilAllCoordinatesAreValid() {
        val fake = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val vm = DebugWalkViewModel(fake)

        assertEquals(DebugWalkUiState.Empty, vm.state.value.routeState)
        assertFalse(vm.state.value.canMeasure)

        vm.updateFromLat("10.7721")
        vm.updateFromLng("106.6983")
        vm.updateToLat("999.0")
        vm.updateToLng("106.6929")
        assertFalse(vm.state.value.canMeasure)

        vm.updateToLat("10.7695")
        assertTrue(vm.state.value.canMeasure)
    }

    @Test
    fun measureEmitsSuccessAndErrorWithLatency() = runTest {
        var now = 100L
        var returnError = false
        val fake = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                now += 42L
                return if (returnError) {
                    WalkResult.Error(WalkErrorKind.Timeout)
                } else {
                    WalkResult.Ok(
                        geometry = listOf(from, to),
                        distanceMeters = 835.0,
                        durationSeconds = 620,
                        source = WalkSource.Network,
                        retrievedAt = 1_000L
                    )
                }
            }
        }
        val vm = DebugWalkViewModel(fake, monotonicMillis = { now })
        vm.applyPreset(
            DebugWalkViewModel.PRESET_BEN_THANH_PARK.first,
            DebugWalkViewModel.PRESET_BEN_THANH_PARK.second
        )

        vm.measure()
        advanceUntilIdle()
        val okState = vm.state.value.routeState as DebugWalkUiState.Success
        assertEquals(835.0, okState.result.distanceMeters, 1e-6)
        assertEquals(WalkSource.Network, okState.result.source)
        assertEquals(42L, okState.latencyMs)

        returnError = true
        vm.measure()
        advanceUntilIdle()
        val errorState = vm.state.value.routeState as DebugWalkUiState.Error
        assertEquals(WalkErrorKind.Timeout, errorState.kind)
        assertEquals(42L, errorState.latencyMs)
    }

    @Test
    fun warmTenPairsPopulatesWarmReport() = runTest {
        var calls = 0
        val fake = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                calls++
                return if (calls == 4) {
                    WalkResult.Error(WalkErrorKind.Server)
                } else {
                    WalkResult.Ok(
                        geometry = listOf(from, to),
                        distanceMeters = 300.0,
                        durationSeconds = 220,
                        source = WalkSource.Cache,
                        retrievedAt = 1_000L
                    )
                }
            }
        }
        val vm = DebugWalkViewModel(fake, monotonicMillis = { 500L })
        vm.warmTenPairs()
        advanceUntilIdle()

        val report = vm.state.value.warmReport
        assertNotNull(report)
        assertEquals(9, report!!.succeeded)
        assertEquals(1, report.failed.size)
        assertEquals(WalkErrorKind.Server, report.failed.first().error)
    }
}
