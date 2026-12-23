package com.example.travelgo.data

import com.example.travelgo.data.remote.walk.RemoteWalkRouteProvider
import com.example.travelgo.domain.WalkErrorKind
import com.example.travelgo.domain.WalkResult
import com.example.travelgo.domain.WalkSource
import com.example.travelgo.domain.encodePolyline6
import com.example.travelgo.domain.model.LatLng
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

class RemoteWalkRouteProviderTest {
    private lateinit var server: MockWebServer
    private val logs = mutableListOf<String>()
    private lateinit var provider: RemoteWalkRouteProvider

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
        provider = RemoteWalkRouteProvider(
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
    fun valid200ResponseReturnsOkWithDecodedGeometryAndMeters() = runBlocking {
        val expectedPoints = listOf(from, LatLng(10.7710, 106.6987), to)
        val encoded = encodePolyline6(expectedPoints)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "trip": {
                        "summary": { "length": 0.254, "time": 194.2 },
                        "legs": [{ "shape": "$encoded" }]
                      }
                    }
                    """.trimIndent()
                )
        )

        val result = provider.route(from, to)
        val request = server.takeRequest()

        assertEquals("POST", request.method)
        assertEquals("/route", request.path)
        assertTrue(request.getHeader("User-Agent")!!.startsWith("TravelGo/"))
        assertTrue(request.body.readUtf8().contains("pedestrian"))

        assertTrue(result is WalkResult.Ok)
        val ok = result as WalkResult.Ok
        assertEquals(WalkSource.Network, ok.source)
        assertEquals(123_456L, ok.retrievedAt)
        assertEquals(254.0, ok.distanceMeters, 1e-6)
        assertEquals(194, ok.durationSeconds)
        assertEquals(expectedPoints.size, ok.geometry.size)
        assertEquals(from.latitude, ok.geometry.first().latitude, 1e-6)
        assertEquals(to.longitude, ok.geometry.last().longitude, 1e-6)
    }

    @Test
    fun emptyShapeArrayAndValhallaNoRouteMapToNoRoute() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"trip":{"summary":{"length":0.2,"time":100},"legs":[{"shape":[]}]}}""")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.NoRoute), provider.route(from, to))

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"trip":{"summary":{"length":0.2,"time":100},"legs":[]}}""")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.NoRoute), provider.route(from, to))

        server.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error_code":442,"error":"No path could be found for input"}""")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.NoRoute), provider.route(from, to))
    }

    @Test
    fun server5xxAnd429MapToServerWithoutRetrying() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("unavailable"))
        assertEquals(WalkResult.Error(WalkErrorKind.Server), provider.route(from, to))
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(429).setBody("rate limited"))
        assertEquals(WalkResult.Error(WalkErrorKind.Server), provider.route(from, to))
        assertEquals(2, server.requestCount)
        assertTrue(logs.any { it.contains("429") })
    }

    @Test
    fun timeoutMapsToTimeoutError() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBodyDelay(1200, TimeUnit.MILLISECONDS)
                .setBody("""{"trip":{"legs":[]}}""")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.Timeout), provider.route(from, to))
    }

    @Test
    fun malformedJsonMapsToServerError() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{not valid json")
        )
        assertEquals(WalkResult.Error(WalkErrorKind.Server), provider.route(from, to))
    }

    @Test
    fun pointsCloserThanOneMeterSkipNetworkRequest() = runBlocking {
        val result = provider.route(from, LatLng(from.latitude + 0.000002, from.longitude))

        assertEquals(0, server.requestCount)
        assertTrue(result is WalkResult.Ok)
        val ok = result as WalkResult.Ok
        assertEquals(0.0, ok.distanceMeters, 1e-9)
        assertEquals(0, ok.durationSeconds)
        assertEquals(1, ok.geometry.size)
        assertEquals(WalkSource.Cache, ok.source)
    }
}
