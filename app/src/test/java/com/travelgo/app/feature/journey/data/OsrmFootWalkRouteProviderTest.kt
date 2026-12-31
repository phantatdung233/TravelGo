package com.travelgo.app.feature.journey.data

import com.travelgo.app.core.model.LatLng
import com.travelgo.app.feature.journey.domain.WalkErrorKind
import com.travelgo.app.feature.journey.domain.WalkResult
import com.travelgo.app.feature.journey.domain.WalkRouteProvider
import com.travelgo.app.feature.journey.domain.WalkSource
import com.travelgo.app.feature.journey.domain.encodePolyline6
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

class OsrmFootWalkRouteProviderTest {
    private lateinit var server: MockWebServer
    private val logs = mutableListOf<String>()
    private lateinit var provider: OsrmFootWalkRouteProvider

    private val from = LatLng(10.7721, 106.6983)
    private val to = LatLng(10.7699, 106.6991)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        logs.clear()
        val client = OkHttpClient.Builder()
            .connectTimeout(1, TimeUnit.SECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .callTimeout(500, TimeUnit.MILLISECONDS)
            .build()
        provider = OsrmFootWalkRouteProvider(
            client = client,
            baseUrl = server.url("/").toString(),
            clock = { 123_456L },
            logger = { logs += it }
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun valid200ResponseReturnsOkWithDecodedPolyline6AndMeters() = runBlocking {
        val expectedPoints = listOf(from, LatLng(10.7710, 106.6987), to)
        val encoded = encodePolyline6(expectedPoints)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "code": "Ok",
                      "routes": [
                        {
                          "geometry": "$encoded",
                          "distance": 241.0,
                          "duration": 192.9
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val result = provider.route(from, to)
        val request = server.takeRequest()

        assertEquals("GET", request.method)
        assertTrue(request.path!!.startsWith("/route/v1/foot/106.698300,10.772100;106.699100,10.769900"))
        assertTrue(request.path!!.contains("geometries=polyline6"))
        assertTrue(request.getHeader("User-Agent")!!.startsWith("TravelGo/"))

        val ok = result as WalkResult.Ok
        assertEquals(WalkSource.Network, ok.source)
        assertEquals(123_456L, ok.retrievedAt)
        assertEquals(241.0, ok.distanceMeters, 1e-6)
        assertEquals(193, ok.durationSeconds)
        assertEquals(expectedPoints.size, ok.geometry.size)
        assertEquals(from.latitude, ok.geometry.first().latitude, 1e-6)
        assertEquals(to.longitude, ok.geometry.last().longitude, 1e-6)
    }

    @Test
    fun noRouteAndRateLimitMapToExpectedErrors() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"code":"NoRoute","routes":[]}""")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.NoRoute), provider.route(from, to))

        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limited"))
        assertEquals(WalkResult.Error(WalkErrorKind.Server), provider.route(from, to))
        assertEquals(2, server.requestCount)
        assertTrue(logs.any { it.contains("429") })
    }

    @Test
    fun fallbackProviderUsesSecondaryOnServiceFailureAndSkipsOnNoRoute() = runBlocking {
        val okRoute = WalkResult.Ok(
            geometry = listOf(from, to),
            distanceMeters = 250.0,
            durationSeconds = 200,
            source = WalkSource.Network,
            retrievedAt = 1L
        )
        var secondaryCalls = 0
        val secondary = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng): WalkResult {
                secondaryCalls++
                return okRoute
            }
        }

        val networkFailPrimary = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng) = WalkResult.Error(WalkErrorKind.Network)
        }
        val fallbackOnNetwork = FallbackWalkRouteProvider(networkFailPrimary, secondary)
        assertEquals(okRoute, fallbackOnNetwork.route(from, to))
        assertEquals(1, secondaryCalls)

        val noRoutePrimary = object : WalkRouteProvider {
            override suspend fun route(from: LatLng, to: LatLng) = WalkResult.Error(WalkErrorKind.NoRoute)
        }
        val fallbackOnNoRoute = FallbackWalkRouteProvider(noRoutePrimary, secondary)
        assertEquals(WalkResult.Error(WalkErrorKind.NoRoute), fallbackOnNoRoute.route(from, to))
        assertEquals(1, secondaryCalls)
    }
}
