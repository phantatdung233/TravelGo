package com.example.travelgo

import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.remote.walk.RemoteWalkRouteProvider
import com.example.travelgo.data.source.BaselineDataRepository
import com.example.travelgo.data.walk.CachingWalkRouteProvider
import com.example.travelgo.domain.JourneyPlanner
import com.example.travelgo.domain.PlacePoint
import com.example.travelgo.domain.PlaceSource
import com.example.travelgo.domain.PlanResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

/**
 * Đo hiệu năng thực tế trên thiết bị/máy ảo Android (`TASK-13B`, #46).
 * Chạy 5 cặp điểm đại diện (3 đi thẳng, 2 một lần chuyển tuyến) ở cả hai điều kiện:
 * cache trống (`walk_route_cache` bị xoá sạch trước lượt đo) và cache ấm.
 */
@RunWith(AndroidJUnit4::class)
class AcceptancePerformanceInstrumentedTest {
    private data class SamplePair(val id: String, val origin: PlacePoint, val destination: PlacePoint)

    private val representativePairs = listOf(
        SamplePair(
            "ACC-01",
            PlacePoint("Gần Công Trường Mê Linh (Q.1)", 10.776490, 106.705556, PlaceSource.MapPin),
            PlacePoint("Gần Bến xe buýt Chợ Lớn A (Q.6)", 10.751653, 106.652865, PlaceSource.MapPin)
        ),
        SamplePair(
            "ACC-03",
            PlacePoint("Gần Bến xe buýt Sài Gòn (Q.1)", 10.768076, 106.689662, PlaceSource.MapPin),
            PlacePoint("Gần Đại học Quốc gia (Thủ Đức)", 10.873405, 106.801725, PlaceSource.MapPin)
        ),
        SamplePair(
            "ACC-04",
            PlacePoint("Gần Bến xe Miền Đông cũ (Bình Thạnh)", 10.814333, 106.711594, PlaceSource.MapPin),
            PlacePoint("Gần Bến xe Miền Tây (Bình Tân)", 10.739886, 106.619738, PlaceSource.MapPin)
        ),
        SamplePair(
            "ACC-13",
            PlacePoint("Gần Trạm KCN Tân Bình (Tân Phú)", 10.814084, 106.631734, PlaceSource.MapPin),
            PlacePoint("Gần Đại học Văn hoá cơ sở 2 (Q.9)", 10.822684, 106.774530, PlaceSource.MapPin)
        ),
        SamplePair(
            "ACC-16",
            PlacePoint("Gần Công ty Đại Càng Phát (Bình Tân)", 10.772816, 106.605060, PlaceSource.MapPin),
            PlacePoint("Gần Xã Nhị Bình (Hóc Môn)", 10.903890, 106.695163, PlaceSource.MapPin)
        )
    )

    @Test
    fun measuresColdAndWarmCachePlanningLatency() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dataRepo = BaselineDataRepository(context)
        val baseline = dataRepo.loadBaseline()
        val dao = TravelGoDatabase.getInstance(context).walkRouteCacheDao()
        val walkProvider = CachingWalkRouteProvider(dao, RemoteWalkRouteProvider())
        val planner = JourneyPlanner(baseline, walkProvider)

        val coldLatencies = mutableListOf<Long>()
        val warmLatencies = mutableListOf<Long>()
        var networkUnavailableCount = 0

        for (pair in representativePairs) {
            dao.clearAll()
            var coldResult: PlanResult? = null
            val coldMs = measureTimeMillis {
                coldResult = planner.plan(pair.origin, pair.destination)
            }
            Log.i(TAG, "device=${Build.MODEL} sdk=${Build.VERSION.SDK_INT} assetBytes=${baseline.manifest.sizeBytes} case=${pair.id} mode=COLD ms=$coldMs result=${coldResult?.javaClass?.simpleName}")

            if (coldResult is PlanResult.WalkUnavailable) {
                networkUnavailableCount++
                continue
            }
            assertTrue("${pair.id} COLD expected Ready, got $coldResult", coldResult is PlanResult.Ready)
            coldLatencies += coldMs

            var warmResult: PlanResult? = null
            val warmMs = measureTimeMillis {
                warmResult = planner.plan(pair.origin, pair.destination)
            }
            Log.i(TAG, "device=${Build.MODEL} sdk=${Build.VERSION.SDK_INT} assetBytes=${baseline.manifest.sizeBytes} case=${pair.id} mode=WARM ms=$warmMs result=${warmResult?.javaClass?.simpleName}")
            assertTrue("${pair.id} WARM expected Ready, got $warmResult", warmResult is PlanResult.Ready)
            warmLatencies += warmMs
        }

        if (networkUnavailableCount == representativePairs.size) {
            Log.w(TAG, "All pairs returned WalkUnavailable (offline or rate-limited HTTP 429). Re-run on stable 4G/Wi-Fi.")
            return@runBlocking
        }

        if (coldLatencies.isNotEmpty()) {
            val coldSorted = coldLatencies.sorted()
            val coldP50 = coldSorted[coldSorted.size / 2]
            val coldMax = coldSorted.last()
            Log.i(TAG, "SUMMARY mode=COLD count=${coldSorted.size} p50=${coldP50}ms max=${coldMax}ms")
            assertTrue("Expected COLD max <= 3000ms, got ${coldMax}ms", coldMax <= 3_000L)
        }
        if (warmLatencies.isNotEmpty()) {
            val warmSorted = warmLatencies.sorted()
            val warmP50 = warmSorted[warmSorted.size / 2]
            val warmMax = warmSorted.last()
            Log.i(TAG, "SUMMARY mode=WARM count=${warmSorted.size} p50=${warmP50}ms max=${warmMax}ms")
            assertTrue("Expected WARM max <= 3000ms, got ${warmMax}ms", warmMax <= 3_000L)
        }
    }

    companion object {
        private const val TAG = "TravelGoPerf"
    }
}
