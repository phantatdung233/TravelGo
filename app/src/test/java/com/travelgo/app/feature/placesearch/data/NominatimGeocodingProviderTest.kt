package com.travelgo.app.feature.placesearch.data

import com.travelgo.app.core.domain.GeocodeRateLimiter
import com.travelgo.app.core.model.GeocodeErrorKind
import com.travelgo.app.core.model.GeocodeResult
import com.travelgo.app.core.model.HCMC_VIEWBOX
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class NominatimGeocodingProviderTest {
    private lateinit var server: MockWebServer
    private val logs = mutableListOf<String>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        logs.clear()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun createProvider(
        rateLimiter: GeocodeRateLimiter = GeocodeRateLimiter(
            minIntervalMillis = 0L,
            clockMillis = { 0L },
            sleeper = {}
        )
    ): NominatimGeocodingProvider {
        val client = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .callTimeout(500, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
        return NominatimGeocodingProvider(
            rateLimiter = rateLimiter,
            client = client,
            baseUrl = server.url("/").toString(),
            logger = { logs += it }
        )
    }

    @Test
    fun valid200ResponseVerifiesParamsHeadersAndOutOfServiceFlag() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {
                        "display_name": "268 Lý Thường Kiệt, Phường 14, Quận 10, TP.HCM",
                        "lat": "10.7721",
                        "lon": "106.6579",
                        "type": "university"
                      },
                      {
                        "display_name": "Hồ Gươm, Quận Hoàn Kiếm, Hà Nội",
                        "lat": "21.0285",
                        "lon": "105.8542",
                        "type": "lake"
                      }
                    ]
                    """.trimIndent()
                )
        )

        val result = createProvider().search("268 ly thuong kiet", null) as GeocodeResult.Ok
        val request = server.takeRequest()
        val url = request.requestUrl!!

        assertEquals("GET", request.method)
        assertEquals("/search", url.encodedPath)
        assertEquals("268 ly thuong kiet", url.queryParameter("q"))
        assertEquals("jsonv2", url.queryParameter("format"))
        assertEquals("5", url.queryParameter("limit"))
        assertEquals("vi", url.queryParameter("accept-language"))
        assertEquals(HCMC_VIEWBOX, url.queryParameter("viewbox"))
        assertEquals("1", url.queryParameter("bounded"))
        assertTrue(request.getHeader("User-Agent")!!.startsWith("TravelGo/"))
        assertEquals("application/json", request.getHeader("Accept"))

        assertFalse(result.fromCache)
        assertEquals(1, result.items.size)
        assertEquals("268 Lý Thường Kiệt", result.items[0].shortName)
        assertEquals("Phường 14, Quận 10, TP.HCM", result.items[0].secondaryAddress)
        assertFalse(result.items[0].outOfServiceArea)
    }

    @Test
    fun allOutOfServiceAreaResultsReturnEmpty() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    [
                      {
                        "display_name": "Hồ Gươm, Quận Hoàn Kiếm, Hà Nội",
                        "lat": "21.0285",
                        "lon": "105.8542",
                        "type": "lake"
                      }
                    ]
                    """.trimIndent()
                )
        )

        assertEquals(GeocodeResult.Empty, createProvider().search("ho guom", null))
    }

    @Test
    fun emptyArrayMapsToGeocodeEmpty() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        assertEquals(GeocodeResult.Empty, createProvider().search("khong co dia chi", null))
    }

    @Test
    fun server5xxAnd429MapToServerErrorWithoutRetry() = runBlocking {
        val provider = createProvider()
        server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
        assertEquals(
            GeocodeResult.Error(GeocodeErrorKind.Server),
            provider.search("cho ben thanh", null)
        )
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limit"))
        assertEquals(
            GeocodeResult.Error(GeocodeErrorKind.Server),
            provider.search("cho ben thanh", null)
        )
        assertEquals(2, server.requestCount)
    }

    @Test
    fun timeoutMapsToTimeoutError() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertEquals(
            GeocodeResult.Error(GeocodeErrorKind.Timeout),
            createProvider().search("cho ben thanh", null)
        )
    }

    @Test
    fun malformedJsonAndInvalidCoordinatesMapToServerError() = runBlocking {
        val provider = createProvider()
        server.enqueue(MockResponse().setResponseCode(200).setBody("{not valid json"))
        assertEquals(
            GeocodeResult.Error(GeocodeErrorKind.Server),
            provider.search("cho ben thanh", null)
        )

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """[{"display_name":"Bad","lat":"not-a-num","lon":"106.7","type":"node"}]"""
            )
        )
        assertEquals(
            GeocodeResult.Error(GeocodeErrorKind.Server),
            provider.search("cho ben thanh", null)
        )
    }

    @Test
    fun rapidBackToBackRequestsWaitAtLeastOneSecond() = runBlocking {
        val arrivalTimesNs = java.util.Collections.synchronizedList(mutableListOf<Long>())
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                arrivalTimesNs += System.nanoTime()
                return MockResponse().setResponseCode(200).setBody("[]")
            }
        }
        val realLimiter = GeocodeRateLimiter(minIntervalMillis = 1_000L)
        val provider = createProvider(rateLimiter = realLimiter)

        provider.search("ben thanh", null)
        provider.search("suoi tien", null)

        assertEquals(2, arrivalTimesNs.size)
        val deltaMs = (arrivalTimesNs[1] - arrivalTimesNs[0]) / 1_000_000L
        assertTrue("Expected >= 950ms on MockWebServer, got ${deltaMs}ms", deltaMs >= 950L)
    }
}
