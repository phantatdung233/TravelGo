package com.travelgo.app.feature.placesearch.data

import android.util.Log
import com.travelgo.app.core.domain.GeocodeRateLimiter
import com.travelgo.app.core.domain.GeocodingProvider
import com.travelgo.app.core.model.GEOCODE_MAX_RESULTS
import com.travelgo.app.core.model.GEOCODE_MIN_QUERY_LENGTH
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodePlace
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.HCMC_VIEWBOX
import com.travelgo.app.core.model.LatLng
import com.travelgo.app.core.model.isValidLatLng
import com.travelgo.app.core.model.isWithinHcmcServiceArea
import com.travelgo.app.core.model.splitDisplayName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

@Serializable
data class NominatimPlaceDto(
    @SerialName("display_name")
    val displayName: String? = null,
    val lat: String? = null,
    val lon: String? = null,
    val type: String? = null
)

/**
 * Adapter gọi dịch vụ Nominatim công cộng (`GET /search`) theo `ADR-0006`:
 * - Mọi lượt gọi mạng đi qua [GeocodeRateLimiter] toàn cục (`1 yêu cầu/giây`).
 * - Gửi header `User-Agent` định danh ứng dụng và `Accept: application/json`.
 * - Không tự retry khi gặp mã `429` hoặc `5xx`.
 */
class NominatimGeocodingProvider(
    private val rateLimiter: GeocodeRateLimiter,
    private val client: OkHttpClient = defaultClient(),
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logger: (String) -> Unit = { message -> Log.w(TAG, message) }
) : GeocodingProvider {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun search(query: String, near: LatLng?): GeocodeResult {
        val trimmed = query.trim()
        if (trimmed.length < GEOCODE_MIN_QUERY_LENGTH) return GeocodeResult.Empty

        val url = baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addQueryParameter("q", trimmed)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", GEOCODE_MAX_RESULTS.toString())
            .addQueryParameter("accept-language", "vi")
            .addQueryParameter("viewbox", HCMC_VIEWBOX)
            .addQueryParameter("bounded", "1")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(ioDispatcher) {
            rateLimiter.acquire()
            try {
                client.newCall(request).execute().use { response ->
                    val rawBody = response.body.string()
                    when (response.code) {
                        in 200..299 -> parseSuccess(rawBody)
                        429 -> {
                            logger("Nominatim HTTP 429 (no retry)")
                            GeocodeResult.Error(GeocodeErrorKind.Server)
                        }
                        else -> {
                            logger("Nominatim HTTP ${response.code}")
                            GeocodeResult.Error(GeocodeErrorKind.Server)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SocketTimeoutException) {
                GeocodeResult.Error(GeocodeErrorKind.Timeout)
            } catch (_: InterruptedIOException) {
                GeocodeResult.Error(GeocodeErrorKind.Timeout)
            } catch (e: IOException) {
                logger("Nominatim network error: ${e.javaClass.simpleName}")
                GeocodeResult.Error(GeocodeErrorKind.Network)
            }
        }
    }

    private fun parseSuccess(rawBody: String): GeocodeResult {
        val rawItems = try {
            json.decodeFromString<List<NominatimPlaceDto>>(rawBody)
        } catch (_: SerializationException) {
            logger("Nominatim malformed JSON response")
            return GeocodeResult.Error(GeocodeErrorKind.Server)
        } catch (_: IllegalArgumentException) {
            logger("Nominatim invalid JSON response")
            return GeocodeResult.Error(GeocodeErrorKind.Server)
        }

        if (rawItems.isEmpty()) return GeocodeResult.Empty

        var validCoordinateCount = 0
        val parsed = rawItems.mapNotNull { dto ->
            val displayName = dto.displayName?.trim().orEmpty()
            val lat = dto.lat?.toDoubleOrNull()
            val lon = dto.lon?.toDoubleOrNull()
            val location = lat?.let { latValue ->
                lon?.let { lonValue -> LatLng(latValue, lonValue) }
            }
            if (displayName.isEmpty() || location == null || !isValidLatLng(location)) {
                null
            } else {
                validCoordinateCount++
                if (!isWithinHcmcServiceArea(location)) {
                    null
                } else {
                    val (shortName, secondary) = splitDisplayName(displayName)
                    GeocodePlace(
                        shortName = shortName.ifBlank { displayName },
                        fullAddress = displayName,
                        secondaryAddress = secondary,
                        location = location,
                        type = dto.type.orEmpty(),
                        outOfServiceArea = false
                    )
                }
            }
        }.take(GEOCODE_MAX_RESULTS)

        return when {
            validCoordinateCount == 0 -> {
                logger("Nominatim returned non-empty array without valid coordinates")
                GeocodeResult.Error(GeocodeErrorKind.Server)
            }
            parsed.isEmpty() -> GeocodeResult.Empty
            else -> GeocodeResult.Ok(items = parsed, fromCache = false)
        }
    }

    companion object {
        const val TAG = "NominatimGeocode"
        const val DEFAULT_BASE_URL = "https://nominatim.openstreetmap.org"
        const val DEFAULT_USER_AGENT = "TravelGo/1.0 (Android; github.com/phantatdung233/TravelGo)"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
