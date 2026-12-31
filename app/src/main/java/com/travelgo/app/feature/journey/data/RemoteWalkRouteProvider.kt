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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

@Serializable
data class ValhallaRouteRequest(
    val locations: List<ValhallaLocation>,
    val costing: String = "pedestrian",
    val units: String = "kilometers"
)

@Serializable
data class ValhallaLocation(
    val lat: Double,
    val lon: Double
)

@Serializable
data class ValhallaRouteResponse(
    val trip: ValhallaTrip? = null
)

@Serializable
data class ValhallaTrip(
    val summary: ValhallaSummary? = null,
    val legs: List<ValhallaLeg> = emptyList()
)

@Serializable
data class ValhallaSummary(
    val length: Double? = null,
    val time: Double? = null
)

@Serializable
data class ValhallaLeg(
    val shape: JsonElement? = null
)

@Serializable
data class ValhallaErrorResponse(
    @SerialName("error_code")
    val errorCode: Int? = null,
    val error: String? = null
)

/**
 * Adapter mạng gọi dịch vụ Valhalla (`POST /route`, `costing = "pedestrian"`) theo `ADR-0009`.
 * Không tự retry khi gặp mã `429` và không trả đoạn thẳng giả lập khi lỗi.
 */
class RemoteWalkRouteProvider(
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logger: (String) -> Unit = { message -> Log.w(TAG, message) }
) : WalkRouteProvider {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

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

        val payload = ValhallaRouteRequest(
            locations = listOf(
                ValhallaLocation(lat = from.latitude, lon = from.longitude),
                ValhallaLocation(lat = to.latitude, lon = to.longitude)
            )
        )
        val bodyText = json.encodeToString(payload)
        val request = Request.Builder()
            .url(buildEndpointUrl(baseUrl))
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .post(bodyText.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return withContext(ioDispatcher) {
            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body.string()
                    when (response.code) {
                        in 200..299 -> parseSuccess(rawBody)
                        400 -> parseBadRequest(rawBody)
                        404 -> WalkResult.Error(WalkErrorKind.NoRoute)
                        429 -> {
                            logger("Walk route HTTP 429 from $baseUrl (no retry)")
                            WalkResult.Error(WalkErrorKind.Server)
                        }
                        else -> {
                            logger("Walk route HTTP ${response.code} from $baseUrl")
                            WalkResult.Error(WalkErrorKind.Server)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SocketTimeoutException) {
                logger("Walk route socket timeout from $baseUrl")
                WalkResult.Error(WalkErrorKind.Timeout)
            } catch (_: InterruptedIOException) {
                logger("Walk route interrupted timeout from $baseUrl")
                WalkResult.Error(WalkErrorKind.Timeout)
            } catch (e: IOException) {
                logger("Walk route network error: ${e.javaClass.simpleName}")
                WalkResult.Error(WalkErrorKind.Network)
            }
        }
    }

    private fun parseSuccess(rawBody: String): WalkResult {
        val parsed = try {
            json.decodeFromString<ValhallaRouteResponse>(rawBody)
        } catch (_: SerializationException) {
            logger("Walk route malformed JSON response")
            return WalkResult.Error(WalkErrorKind.Server)
        } catch (_: IllegalArgumentException) {
            logger("Walk route invalid JSON response")
            return WalkResult.Error(WalkErrorKind.Server)
        }

        val trip = parsed.trip ?: return WalkResult.Error(WalkErrorKind.NoRoute)
        val leg = trip.legs.firstOrNull() ?: return WalkResult.Error(WalkErrorKind.NoRoute)
        val geometry = parseShape(leg.shape) ?: return WalkResult.Error(WalkErrorKind.NoRoute)
        if (geometry.isEmpty()) return WalkResult.Error(WalkErrorKind.NoRoute)

        val summary = trip.summary ?: return WalkResult.Error(WalkErrorKind.Server)
        val lengthKm = summary.length ?: return WalkResult.Error(WalkErrorKind.Server)
        val durationSec = summary.time ?: return WalkResult.Error(WalkErrorKind.Server)
        if (!lengthKm.isFinite() || lengthKm < 0.0 || !durationSec.isFinite() || durationSec < 0.0) {
            return WalkResult.Error(WalkErrorKind.Server)
        }

        return WalkResult.Ok(
            geometry = geometry,
            distanceMeters = lengthKm * 1000.0,
            durationSeconds = durationSec.roundToInt(),
            source = WalkSource.Network,
            retrievedAt = clock()
        )
    }

    private fun parseShape(shape: JsonElement?): List<LatLng>? {
        return when (shape) {
            null -> null
            is JsonPrimitive -> {
                if (!shape.isString) return null
                val encoded = shape.contentOrNull.orEmpty()
                if (encoded.isBlank()) emptyList() else decodePolyline6(encoded)
            }
            is JsonArray -> emptyList()
            else -> null
        }
    }

    private fun parseBadRequest(rawBody: String): WalkResult {
        val errorCode = try {
            json.decodeFromString<ValhallaErrorResponse>(rawBody).errorCode
        } catch (_: Exception) {
            null
        }
        return if (errorCode != null && errorCode in NO_ROUTE_ERROR_CODES) {
            WalkResult.Error(WalkErrorKind.NoRoute)
        } else {
            logger("Walk route HTTP 400 error_code=$errorCode")
            WalkResult.Error(WalkErrorKind.Server)
        }
    }

    companion object {
        const val TAG = "WalkRoute"
        const val SERVICE_NAME = "valhalla"
        const val DEFAULT_BASE_URL = "https://valhalla1.openstreetmap.de"
        const val DEFAULT_USER_AGENT = "TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val NO_ROUTE_ERROR_CODES = setOf(154, 170, 171, 172, 442, 443, 444, 445)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()

        internal fun buildEndpointUrl(baseUrl: String): String =
            baseUrl.trimEnd('/') + "/route"
    }
}
