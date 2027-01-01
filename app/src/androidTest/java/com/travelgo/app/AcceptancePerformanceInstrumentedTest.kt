package com.travelgo.app

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.PlaceSource
import com.travelgo.app.feature.dataupdate.data.BaselineDataUpdater
import com.travelgo.app.feature.dataupdate.data.HttpDataUpdateRemoteSource
import com.travelgo.app.feature.dataupdate.data.PreferencesDataUpdateStateStore
import com.travelgo.app.feature.dataupdate.data.PreferencesServerEndpointStore
import com.travelgo.app.feature.journey.data.CachingWalkRouteProvider
import com.travelgo.app.feature.journey.data.FallbackWalkRouteProvider
import com.travelgo.app.feature.journey.data.OsrmFootWalkRouteProvider
import com.travelgo.app.feature.journey.data.RemoteWalkRouteProvider
import com.travelgo.app.feature.journey.domain.JourneyPlanner
import com.travelgo.app.feature.journey.domain.PlanResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

@RunWith(AndroidJUnit4::class)
class AcceptancePerformanceInstrumentedTest {
    private data class SamplePair(val id: String, val origin: PlacePoint, val destination: PlacePoint)

    private val representativePairs = listOf(
        SamplePair(
            "ACC-01",
            PlacePoint("Gần Công Trường Mê Linh (Q.1)", 10.776490, 106.705556, PlaceSource.Address),
            PlacePoint("Gần Bến xe buýt Chợ Lớn A (Q.6)", 10.751653, 106.652865, PlaceSource.Address)
        ),
        SamplePair(
            "ACC-03",
            PlacePoint("Gần Bến xe buýt Sài Gòn (Q.1)", 10.768076, 106.689662, PlaceSource.Address),
            PlacePoint("Gần Đại học Quốc gia (Thủ Đức)", 10.873405, 106.801725, PlaceSource.Address)
        ),
        SamplePair(
            "ACC-07",
            PlacePoint("Gần Nhà thờ Huyện Sỹ / BX Sài Gòn (Q.1)", 10.767976, 106.688962, PlaceSource.Address),
            PlacePoint("Gần Bến xe An Sương (Q.12)", 10.843438, 106.613773, PlaceSource.Address)
        ),
        SamplePair(
            "ACC-13",
            PlacePoint("Gần Trạm KCN Tân Bình (Tân Phú)", 10.819786, 106.630815, PlaceSource.Address),
            PlacePoint("Gần Đại học Văn hoá cơ sở 2 (Q.9)", 10.822542, 106.770247, PlaceSource.Address)
        ),
        SamplePair(
            "ACC-16",
            PlacePoint("Gần Công ty Đại Càng Phát, đường Mã Lò (Bình Tân)", 10.772750, 106.602049, PlaceSource.Address),
            PlacePoint("Gần Xã Nhị Bình (Hóc Môn)", 10.911275, 106.676381, PlaceSource.Address)
        )
    )

    @Test
    fun measuresColdAndWarmCachePlanningLatency() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val stateStore = PreferencesDataUpdateStateStore(context)
        val dataRepo = BaselineDataRepository(context, stateStore)
        if (!dataRepo.hasLocalRelease()) {
            val updater = BaselineDataUpdater(
                repository = dataRepo,
                remoteSource = HttpDataUpdateRemoteSource(PreferencesServerEndpointStore(context)),
                stateStore = stateStore
            )
            val syncResult = updater.checkAndApply(manual = true)
            assertTrue("Đồng bộ dữ liệu nền thất bại trước benchmark: $syncResult", syncResult is DataUpdateResult.Updated)
        }
        val baseline = dataRepo.loadBaseline()
        val database = TravelGoDatabase.create(context)
        try {
            val dao = database.walkRouteCacheDao()
            val walkProvider = CachingWalkRouteProvider(
                cacheDao = dao,
                remote = FallbackWalkRouteProvider(
                    primary = OsrmFootWalkRouteProvider(),
                    secondary = RemoteWalkRouteProvider()
                ),
                serviceName = OsrmFootWalkRouteProvider.SERVICE_NAME
            )
            val planner = JourneyPlanner(baseline, walkProvider)

            val coldLatencies = mutableListOf<Long>()
            val warmLatencies = mutableListOf<Long>()
            val failedPairs = mutableListOf<String>()

            for (pair in representativePairs) {
                dao.clearAll()
                var coldResult: PlanResult? = null
                val coldMs = measureTimeMillis {
                    coldResult = planner.plan(pair.origin, pair.destination)
                }
                Log.i(
                    TAG,
                    "device=${Build.MODEL} android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} " +
                        "assetBytes=${baseline.manifest.sizeBytes} case=${pair.id} mode=COLD ms=$coldMs " +
                        "result=${coldResult?.javaClass?.simpleName}"
                )

                if (coldResult !is PlanResult.Ready) {
                    failedPairs += "${pair.id}:COLD=${coldResult?.javaClass?.simpleName}"
                    continue
                }
                coldLatencies += coldMs

                var warmResult: PlanResult? = null
                val warmMs = measureTimeMillis {
                    warmResult = planner.plan(pair.origin, pair.destination)
                }
                Log.i(
                    TAG,
                    "device=${Build.MODEL} android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} " +
                        "assetBytes=${baseline.manifest.sizeBytes} case=${pair.id} mode=WARM ms=$warmMs " +
                        "result=${warmResult?.javaClass?.simpleName}"
                )
                if (warmResult !is PlanResult.Ready) {
                    failedPairs += "${pair.id}:WARM=${warmResult?.javaClass?.simpleName}"
                    continue
                }
                warmLatencies += warmMs
            }

            assertTrue(
                "Không đo đủ 5/5 cặp điểm (lỗi mạng hoặc HTTP 429): $failedPairs. " +
                    "Chạy lại trên thiết bị thật có 4G/Wi-Fi ổn định.",
                failedPairs.isEmpty()
            )
            assertAndLogSummary("COLD", coldLatencies)
            assertAndLogSummary("WARM", warmLatencies)
        } finally {
            database.close()
        }
    }

    private fun assertAndLogSummary(mode: String, latencies: List<Long>) {
        val sorted = latencies.sorted()
        val p50 = sorted[sorted.size / 2]
        val max = sorted.last()
        Log.i(TAG, "SUMMARY mode=$mode count=${sorted.size} p50=${p50}ms max=${max}ms")
        assertTrue("Expected $mode max <= 3000ms, got ${max}ms", max <= 3_000L)
    }

    companion object {
        private const val TAG = "TravelGoPerf"
    }
}
