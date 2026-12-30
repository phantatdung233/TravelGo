package com.travelgo.app.acceptance

import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.baseline.BaselineStorageLayout
import com.travelgo.app.core.baseline.InMemoryDataUpdateStateStore
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.LocationPermissionState
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.core.model.RemoteDatasetMetadata
import com.travelgo.app.feature.dataupdate.data.BaselineDataUpdater
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import com.travelgo.app.feature.journey.data.CachingWalkRouteProvider
import com.travelgo.app.feature.journey.domain.JourneyPlanner
import com.travelgo.app.feature.journey.domain.Leg
import com.travelgo.app.feature.journey.domain.PlanResult
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.ui.PointSlot
import com.travelgo.app.feature.journey.ui.RouteSearchStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

/**
 * Kiểm chứng 4 tình huống dịch vụ (`TASK-13B`, #46) và benchmark 50 lượt JVM (`FR-62 ≤ 3.000 ms`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AcceptanceServiceScenariosTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var database: TravelGoDatabase
    private lateinit var baseline: BaselineData
    private lateinit var fixture: AcceptanceFixture

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        baseline = runBlocking { loadRealBaseline() }
        fixture = loadAcceptanceFixture()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun caseById(id: String): AcceptanceCase = fixture.cases.single { it.id == id }

    @Test
    fun scenario1_offlineWithEmptyCacheReturnsWalkUnavailable() = runBlocking {
        val acc01 = caseById("ACC-01")
        val dao = database.walkRouteCacheDao()
        val offlineRemote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng) =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val walkProvider = CachingWalkRouteProvider(dao, offlineRemote)
        val result = JourneyPlanner(baseline, walkProvider)
            .plan(acc01.origin.toPlacePoint(), acc01.destination.toPlacePoint())

        assertEquals(PlanResult.WalkUnavailable, result)
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun scenario2_offlineWithWarmCacheStillReturnsReadyPlans() = runBlocking {
        val acc01 = caseById("ACC-01")
        val expectedRouteIds = acc01.acceptableRoutes
            .flatMap { option -> option.legs.map { it.routeId } }
            .toSet()
        val dao = database.walkRouteCacheDao()
        val baseWalk = deterministicAcceptanceWalkProvider(fixture.walkModel.distanceFactor)
        val onlineSuccessCalls = AtomicInteger(0)
        val onlineRemote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                onlineSuccessCalls.incrementAndGet()
                val ok = baseWalk.route(from, to) as WalkResult.Ok
                return ok.copy(source = WalkSource.Network, retrievedAt = System.currentTimeMillis())
            }
        }
        val warmPlanner = JourneyPlanner(baseline, CachingWalkRouteProvider(dao, onlineRemote))
        val warmResult = warmPlanner.plan(acc01.origin.toPlacePoint(), acc01.destination.toPlacePoint())
        assertTrue(warmResult is PlanResult.Ready)
        assertTrue(onlineSuccessCalls.get() > 0)
        assertTrue(dao.getAll().isNotEmpty())

        val offlineRemote = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng) =
                WalkResult.Error(WalkErrorKind.Network)
        }
        val offlinePlanner = JourneyPlanner(baseline, CachingWalkRouteProvider(dao, offlineRemote))
        val offlineResult = offlinePlanner.plan(acc01.origin.toPlacePoint(), acc01.destination.toPlacePoint())
        assertTrue("Expected Ready from warm cache while offline, got $offlineResult", offlineResult is PlanResult.Ready)
        val firstRide = (offlineResult as PlanResult.Ready).plans.first().legs.filterIsInstance<Leg.Ride>().single()
        assertTrue(firstRide.routeId in expectedRouteIds)
    }

    @Test
    fun scenario3_deniedLocationPermissionStillAllowsManualRouteSearch() {
        val acc01 = caseById("ACC-01")
        val vm = buildAcceptanceRouteSearchViewModel(baseline, fixture.walkModel.distanceFactor)
        shadowOf(Looper.getMainLooper()).idle()

        vm.onLocationPermissionResult(LocationPermissionState.Denied, PointSlot.ORIGIN)
        assertEquals(
            RouteSearchStatus.LocationPermissionDenied(LocationPermissionState.Denied),
            vm.state.value.status
        )

        vm.setOrigin(acc01.origin.toPlacePoint(PlaceSource.Station))
        vm.setDestination(acc01.destination.toPlacePoint(PlaceSource.MapPin))
        vm.search()
        shadowOf(Looper.getMainLooper()).idle()

        val ready = vm.state.value.status as RouteSearchStatus.Ready
        assertTrue(ready.plans.isNotEmpty())
        assertEquals(0, ready.plans.first().transferCount)
    }

    @Test
    fun scenario4_httpSnapshotWithBadSha256IsRejectedAndCurrentDataPreserved() = runBlocking {
        val bundleZip = tempFolder.newFile("bad-sha-1.0.1.zip")
        ZipOutputStream(bundleZip.outputStream()).use { zip ->
            val manifestText = readTestBaselineResource("manifest.json").decodeToString()
                .replace("\"version\": \"1.0.0\"", "\"version\": \"1.0.1\"")
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestText.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (name in listOf("stops.json", "directions.json", "routes.json")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(readTestBaselineResource(name))
                zip.closeEntry()
            }
        }

        val layout = BaselineStorageLayout(tempFolder.newFolder("updates"))
        val store = InMemoryDataUpdateStateStore()
        val stagedCurrent = tempFolder.newFolder("current-1.0.0").apply {
            for (name in listOf("manifest.json", "stops.json", "directions.json", "routes.json")) {
                File(this, name).writeBytes(readTestBaselineResource(name))
            }
        }
        val repo = BaselineDataRepository(layout, store, fallbackLoader = null, logger = { _, _ -> })
        val currentSource = repo.activateRemote(
            version = "1.0.0",
            validatedDir = stagedCurrent,
            validatedData = baseline,
            appliedAtEpochMillis = 1_765_800_000_000L,
            packageSha256 = "a".repeat(64)
        )
        val updater = BaselineDataUpdater(
            repository = repo,
            remoteSource = object : DataUpdateRemoteSource {
                override suspend fun fetchLatestMetadata() = RemoteDatasetMetadata(
                    version = "1.0.1",
                    releasedAt = "2026-12-25T00:00:00+07:00",
                    sizeBytes = bundleZip.length(),
                    sha256 = "0".repeat(64),
                    url = "/api/releases/1.0.1/package.zip"
                )

                override suspend fun downloadPackage(url: String, destinationFile: File) {
                    bundleZip.copyTo(destinationFile, overwrite = true)
                }
            },
            stateStore = store,
            logger = { _, _ -> }
        )

        val result = updater.checkAndApply(manual = true)
        assertEquals(DataUpdateFailureReason.CHECKSUM_MISMATCH, (result as DataUpdateResult.Failed).reason)
        assertFalse(layout.pendingDir.exists())
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        assertEquals(currentSource, repo.activeSource())
    }

    @Test
    fun benchmark50RunsOnFiveRepresentativeCasesStaysWithinThreeSeconds() = runBlocking {
        val sampleIds = listOf("ACC-01", "ACC-03", "ACC-07", "ACC-13", "ACC-16")
        val planner = JourneyPlanner(baseline, deterministicAcceptanceWalkProvider(fixture.walkModel.distanceFactor))
        val allDurations = mutableListOf<Long>()

        for (id in sampleIds) {
            val c = caseById(id)
            val caseDurations = LongArray(10)
            repeat(10) { runIdx ->
                var result: PlanResult? = null
                caseDurations[runIdx] = measureTimeMillis {
                    result = planner.plan(c.origin.toPlacePoint(), c.destination.toPlacePoint())
                }
                assertTrue("$id run $runIdx expected Ready, got $result", result is PlanResult.Ready)
                allDurations += caseDurations[runIdx]
            }
            val sortedCase = caseDurations.sorted()
            val caseP50 = sortedCase[sortedCase.size / 2]
            val caseMax = sortedCase.last()
            println("BENCH_CASE id=$id category=${c.category} p50=${caseP50}ms max=${caseMax}ms runs=${caseDurations.joinToString(",")}")
        }

        val sorted = allDurations.sorted()
        val p50 = sorted[sorted.size / 2]
        val p95 = sorted[((sorted.size - 1) * 0.95).roundToInt()]
        val max = sorted.last()
        println(
            "BENCH_SUMMARY totalRuns=${sorted.size} jvm=${System.getProperty("java.version")} " +
                "cpus=${Runtime.getRuntime().availableProcessors()} p50=${p50}ms p95=${p95}ms max=${max}ms"
        )
        assertTrue("Expected p50 <= 3000ms, got ${p50}ms", p50 <= 3_000L)
        assertTrue("Expected p95 <= 3000ms, got ${p95}ms", p95 <= 3_000L)
        assertTrue("Expected max <= 3000ms, got ${max}ms", max <= 3_000L)
    }
}
