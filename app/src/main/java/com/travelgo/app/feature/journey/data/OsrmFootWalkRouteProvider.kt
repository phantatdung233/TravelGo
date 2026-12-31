package com.travelgo.app.feature.journey.data

import android.util.Log
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.domain.decodePolyline6
import com.travelgo.app.feature.journey.domain.isSameWalkPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@Serializable
private data class OsrmRouteResponse(
    val code: String? = null,
    val routes: List<OsrmRouteItem> = emptyList()
)

@Serializable
private data class OsrmRouteItem(
    val geometry: String? = null,
    val distance: Double? = null,
    val duration: Double? = null
)

/**
 * Adapter mạng gọi máy chủ định tuyến đi bộ FOSSGIS OSM (`routed-foot`, hồ sơ đi bộ thực thụ,
 * trả hình dạng `polyline6`, khoảng cách mét và thời gian giây).
 * Không tự retry khi gặp HTTP `429` và không trả đường thẳng giả lập khi lỗi.
 */
class OsrmFootWalkRouteProvider(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logger: (String) -> Unit = { message -> Log.w(TAG, message) }
) : WalkRouteProvider {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun route(from: LatLng, to: LatLng): WalkResult {
        if (isSameWalkPoint(from, to)) {
            return WalkResult.Ok(
                geometry = listOf(from),
                distanceMeters = 0.0,
                durationSeconds = 0,
                source = WalkSource.Cache,
                retrievedAt = clock()
            )
        }

        val request = Request.Builder()
            .url(buildEndpointUrl(baseUrl, from, to))
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(ioDispatcher) {
            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body.string()
                    when (response.code) {
                        in 200..299 -> parseSuccess(rawBody)
                        400 -> parseClientError(rawBody)
                        404 -> WalkResult.Error(WalkErrorKind.NoRoute)
                        429 -> {
                            logger("OSRM foot HTTP 429 from $baseUrl (no retry)")
                            WalkResult.Error(WalkErrorKind.Server)
                        }
                        else -> {
                            logger("OSRM foot HTTP ${response.code} from $baseUrl")
                            WalkResult.Error(WalkErrorKind.Server)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SocketTimeoutException) {
                logger("OSRM foot socket timeout from $baseUrl")
                WalkResult.Error(WalkErrorKind.Timeout)
            } catch (_: InterruptedIOException) {
                logger("OSRM foot interrupted timeout from $baseUrl")
                WalkResult.Error(WalkErrorKind.Timeout)
            } catch (e: IOException) {
                logger("OSRM foot network error: ${e.javaClass.simpleName}")
                WalkResult.Error(WalkErrorKind.Network)
            }
        }
    }

    private fun parseSuccess(rawBody: String): WalkResult {
        val parsed = try {
            json.decodeFromString<OsrmRouteResponse>(rawBody)
        } catch (_: SerializationException) {
            logger("OSRM foot malformed JSON response")
            return WalkResult.Error(WalkErrorKind.Server)
        } catch (_: IllegalArgumentException) {
            logger("OSRM foot invalid JSON response")
            return WalkResult.Error(WalkErrorKind.Server)
        }

        val code = parsed.code.orEmpty()
        if (code in NO_ROUTE_CODES) return WalkResult.Error(WalkErrorKind.NoRoute)
        if (!code.equals("Ok", ignoreCase = true)) {
            logger("OSRM foot unexpected code=$code")
            return WalkResult.Error(WalkErrorKind.Server)
        }

        val firstRoute = parsed.routes.firstOrNull() ?: return WalkResult.Error(WalkErrorKind.NoRoute)
        val encoded = firstRoute.geometry.orEmpty()
        val geometry = if (encoded.isBlank()) emptyList() else decodePolyline6(encoded)
        if (geometry.isEmpty()) return WalkResult.Error(WalkErrorKind.NoRoute)

        val distanceMeters = firstRoute.distance ?: return WalkResult.Error(WalkErrorKind.Server)
        val durationSec = firstRoute.duration ?: return WalkResult.Error(WalkErrorKind.Server)
        if (!distanceMeters.isFinite() || distanceMeters < 0.0 || !durationSec.isFinite() || durationSec < 0.0) {
            return WalkResult.Error(WalkErrorKind.Server)
        }

        return WalkResult.Ok(
            geometry = geometry,
            distanceMeters = distanceMeters,
            durationSeconds = durationSec.roundToInt(),
            source = WalkSource.Network,
            retrievedAt = clock()
        )
    }

    private fun parseClientError(rawBody: String): WalkResult {
        val code = try {
            json.decodeFromString<OsrmRouteResponse>(rawBody).code.orEmpty()
        } catch (_: Exception) {
            ""
        }
        return if (code in NO_ROUTE_CODES) {
            WalkResult.Error(WalkErrorKind.NoRoute)
        } else {
            logger("OSRM foot HTTP 400 code=$code")
            WalkResult.Error(WalkErrorKind.Server)
        }
    }

    companion object {
        const val TAG = "WalkRoute"
        const val SERVICE_NAME = "osrm-foot"
        const val DEFAULT_BASE_URL = "https://routing.openstreetmap.de/routed-foot"
        const val DEFAULT_USER_AGENT = "TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)"

        private val NO_ROUTE_CODES = setOf("NoRoute", "NoSegment")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        internal fun buildEndpointUrl(baseUrl: String, from: LatLng, to: LatLng): String {
            val coords = String.format(
                Locale.ROOT,
                "%.6f,%.6f;%.6f,%.6f",
                from.longitude,
                from.latitude,
                to.longitude,
                to.latitude
            )
            return "${baseUrl.trimEnd('/')}/route/v1/foot/$coords?overview=full&geometries=polyline6"
        }
    }
}
