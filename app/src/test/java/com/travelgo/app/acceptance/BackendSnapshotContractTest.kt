package com.travelgo.app.acceptance

import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.baseline.BaselineStorageLayout
import com.travelgo.app.core.baseline.InMemoryDataUpdateStateStore
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.feature.dataupdate.data.BaselineDataUpdater
import com.travelgo.app.feature.dataupdate.data.HttpDataUpdateRemoteSource
import com.travelgo.app.feature.journey.domain.JourneyPlanner
import com.travelgo.app.feature.journey.domain.Leg
import com.travelgo.app.feature.journey.domain.PlanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Cross-system snapshot contract verification between the TravelGo Node/SQLite CMS Backend
 * and the Android HTTP sync pipeline (`HttpDataUpdateRemoteSource` -> `BaselineDataUpdater`
 * -> `BaselineDataRepository` -> `BaselineDataParser`).
 *
 * - [hermeticSnapshotLifecycleMatchesBackendContract] runs 100% offline during `./gradlew check`
 *   using `MockWebServer` serving the exact Backend public HTTP & ZIP contract.
 * - [liveBackendSnapshotSyncAndRollbackContract] runs against a real live `backend/` server when
 *   `-DTRAVELGO_LIVE_BACKEND_URL` and `-DTRAVELGO_LIVE_ADMIN_TOKEN` are supplied.
 */
class BackendSnapshotContractTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val expectedCounts = DatasetCounts(
        routes = 118,
        directions = 236,
        stops = 4279,
        stopVisits = 9888
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun hermeticSnapshotLifecycleMatchesBackendContract() = runBlocking {
        val stopsBytes = readTestBaselineResource("stops.json")
        val directionsBytes = readTestBaselineResource("directions.json")
        val routes100Bytes = readTestBaselineResource("routes.json")
        val routes101Bytes = updateRouteFareJson(routes100Bytes, routeId = 1, newFareVnd = 7500)

        val pkg100 = buildBackendCompatibleRelease(
            version = "1.0.0",
            releasedAt = "2026-12-31T00:00:00+07:00",
            notes = "Initial baseline release",
            rollbackFromVersion = null,
            stopsBytes = stopsBytes,
            directionsBytes = directionsBytes,
            routesBytes = routes100Bytes
        )
        val pkg101 = buildBackendCompatibleRelease(
            version = "1.0.1",
            releasedAt = "2026-12-31T01:00:00+07:00",
            notes = "Update route 01 fare to 7500 VND",
            rollbackFromVersion = null,
            stopsBytes = stopsBytes,
            directionsBytes = directionsBytes,
            routesBytes = routes101Bytes
        )
        // Monotonic SemVer rollback: 1.0.2 reuses 1.0.0 data bytes with updated manifest version.
        val pkg102 = buildBackendCompatibleRelease(
            version = "1.0.2",
            releasedAt = "2026-12-31T02:00:00+07:00",
            notes = "Rollback to 1.0.0",
            rollbackFromVersion = "1.0.0",
            stopsBytes = stopsBytes,
            directionsBytes = directionsBytes,
            routesBytes = routes100Bytes
        )

        val packagesByVersion = mapOf(
            "1.0.0" to pkg100,
            "1.0.1" to pkg101,
            "1.0.2" to pkg102
        )
        val activeRelease = AtomicReference(pkg100)

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                if (path == "/api/releases/latest") {
                    return MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/json")
                        .setBody(activeRelease.get().latestMetadataJson)
                }
                val match = Regex("^/api/releases/([^/]+)/package\\.zip$").matchEntire(path)
                if (match != null) {
                    val pkg = packagesByVersion[match.groupValues[1]]
                    if (pkg != null) {
                        return MockResponse()
                            .setResponseCode(200)
                            .setHeader("Content-Type", "application/zip")
                            .setHeader("ETag", "\"${pkg.zipSha256}\"")
                            .setHeader("Cache-Control", "public, max-age=31536000, immutable")
                            .setBody(Buffer().write(pkg.zipBytes))
                    }
                }
                return MockResponse().setResponseCode(404)
            }
        }
        server.start()

        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val (repo, updater) = createAndroidSyncPipeline(baseUrl)

            assertFalse(repo.hasLocalRelease())

            // 1. Cold start -> 1.0.0
            val sync100 = updater.checkAndApply(manual = true)
            assertTrue("Expected Updated for 1.0.0, got $sync100", sync100 is DataUpdateResult.Updated)
            val data100 = repo.loadBaseline()
            assertEquals("1.0.0", data100.manifest.version)
            assertEquals(expectedCounts, data100.manifest.counts)
            assertEquals(5000, data100.routes.first { it.id == 1 }.fareVnd)
            assertEquals(pkg100.zipSha256, (repo.activeSource() as ActiveDataSource.Remote).packageSha256)

            // 2. Publish 1.0.1 with updated Route 01 fare -> 7500
            activeRelease.set(pkg101)
            val sync101 = updater.checkAndApply(manual = true)
            assertTrue("Expected Updated for 1.0.1, got $sync101", sync101 is DataUpdateResult.Updated)
            val data101 = repo.loadBaseline()
            assertEquals("1.0.1", data101.manifest.version)
            assertEquals(expectedCounts, data101.manifest.counts)
            assertEquals(7500, data101.routes.first { it.id == 1 }.fareVnd)
            assertNotEquals(pkg100.zipSha256, (repo.activeSource() as ActiveDataSource.Remote).packageSha256)

            // 3. Monotonic rollback 1.0.2 -> restores Route 01 fare back to 5000
            activeRelease.set(pkg102)
            val sync102 = updater.checkAndApply(manual = true)
            assertTrue("Expected Updated for rollback 1.0.2, got $sync102", sync102 is DataUpdateResult.Updated)
            val data102 = repo.loadBaseline()
            assertEquals("1.0.2", data102.manifest.version)
            assertEquals(expectedCounts, data102.manifest.counts)
            assertEquals(5000, data102.routes.first { it.id == 1 }.fareVnd)
            assertEquals(pkg102.zipSha256, (repo.activeSource() as ActiveDataSource.Remote).packageSha256)
            assertEquals(DataUpdateResult.UpToDate("1.0.2"), updater.checkAndApply(manual = true))

            assertRoutingWorksOnSyncedDataset(data102)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun liveBackendSnapshotSyncAndRollbackContract() = runBlocking {
        val baseUrl = (
            System.getProperty("TRAVELGO_LIVE_BACKEND_URL")
                ?: System.getenv("TRAVELGO_LIVE_BACKEND_URL")
            )?.trim()?.trimEnd('/').orEmpty()
        val adminToken = (
            System.getProperty("TRAVELGO_LIVE_ADMIN_TOKEN")
                ?: System.getenv("TRAVELGO_LIVE_ADMIN_TOKEN")
            )?.trim().orEmpty()

        assumeTrue(
            "Skipping live backend verification (pass -DTRAVELGO_LIVE_BACKEND_URL and -DTRAVELGO_LIVE_ADMIN_TOKEN)",
            baseUrl.isNotEmpty() && adminToken.isNotEmpty()
        )

        val adminClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()

        val (repo, updater) = createAndroidSyncPipeline(baseUrl)
        assertFalse(repo.hasLocalRelease())

        // 1. Cold start sync of seeded 1.0.0 release generated by live Node/SQLite backend.
        val res100 = updater.checkAndApply(manual = true)
        assertTrue("Expected Updated for live 1.0.0, got $res100", res100 is DataUpdateResult.Updated)
        assertTrue(repo.hasLocalRelease())
        val data100 = repo.loadBaseline()
        assertEquals("1.0.0", data100.manifest.version)
        assertEquals(expectedCounts, data100.manifest.counts)
        assertEquals(118, data100.routes.size)
        assertEquals(236, data100.directions.size)
        assertEquals(4279, data100.stops.size)
        assertEquals(9888, data100.directions.sumOf { it.visits.size })
        val route1Initial = data100.routes.first { it.id == 1 }
        assertEquals("01", route1Initial.routeNo)
        val originalFare = route1Initial.fareVnd
        val updatedFare = originalFare + 2500
        val sha100 = (repo.activeSource() as ActiveDataSource.Remote).packageSha256
        assertTrue("Expected 64-char sha256, got $sha100", sha100 != null && sha100.matches(Regex("^[0-9a-f]{64}$")))

        // 2. Edit Route 01 fare via live Backend Admin API and publish 1.0.1.
        adminClient.newCall(
            Request.Builder()
                .url("$baseUrl/api/admin/routes/1")
                .header("Authorization", "Bearer $adminToken")
                .put("""{"fareVnd":$updatedFare}""".toRequestBody(jsonMediaType))
                .build()
        ).execute().use { resp ->
            val body = resp.body.string()
            assertEquals("PUT /api/admin/routes/1 failed: $body", 200, resp.code)
            assertEquals(updatedFare, json.parseToJsonElement(body).jsonObject.getValue("fareVnd").jsonPrimitive.int)
        }

        adminClient.newCall(
            Request.Builder()
                .url("$baseUrl/api/admin/releases/publish")
                .header("Authorization", "Bearer $adminToken")
                .post("""{"bump":"patch","notes":"Live cross-system fare update"}""".toRequestBody(jsonMediaType))
                .build()
        ).execute().use { resp ->
            val body = resp.body.string()
            assertEquals("POST /api/admin/releases/publish failed: $body", 201, resp.code)
            assertEquals("1.0.1", json.parseToJsonElement(body).jsonObject.getValue("version").jsonPrimitive.content)
        }

        // 3. Android client syncs real 1.0.1 zip from live backend and observes updated fare.
        val res101 = updater.checkAndApply(manual = true)
        assertTrue("Expected Updated for live 1.0.1, got $res101", res101 is DataUpdateResult.Updated)
        val data101 = repo.loadBaseline()
        assertEquals("1.0.1", data101.manifest.version)
        assertEquals(expectedCounts, data101.manifest.counts)
        assertEquals(updatedFare, data101.routes.first { it.id == 1 }.fareVnd)
        val sha101 = (repo.activeSource() as ActiveDataSource.Remote).packageSha256
        assertNotEquals(sha100, sha101)

        // 4. Rollback to 1.0.0 via live Backend Admin API -> produces monotonic 1.0.2.
        adminClient.newCall(
            Request.Builder()
                .url("$baseUrl/api/admin/releases/1.0.0/rollback")
                .header("Authorization", "Bearer $adminToken")
                .post("""{"notes":"Live cross-system rollback verification"}""".toRequestBody(jsonMediaType))
                .build()
        ).execute().use { resp ->
            val body = resp.body.string()
            assertEquals("POST /api/admin/releases/1.0.0/rollback failed: $body", 201, resp.code)
            val parsed = json.parseToJsonElement(body).jsonObject
            assertEquals("1.0.2", parsed.getValue("version").jsonPrimitive.content)
            assertEquals("1.0.0", parsed["rollbackFromVersion"]?.jsonPrimitive?.contentOrNull)
        }

        // 5. Android client monotonically upgrades to 1.0.2 and restores original Route 01 fare.
        val res102 = updater.checkAndApply(manual = true)
        assertTrue("Expected Updated for live rollback 1.0.2, got $res102", res102 is DataUpdateResult.Updated)
        val data102 = repo.loadBaseline()
        assertEquals("1.0.2", data102.manifest.version)
        assertEquals(expectedCounts, data102.manifest.counts)
        assertEquals(originalFare, data102.routes.first { it.id == 1 }.fareVnd)
        val sha102 = (repo.activeSource() as ActiveDataSource.Remote).packageSha256
        assertNotEquals(sha101, sha102)
        assertEquals(DataUpdateResult.UpToDate("1.0.2"), updater.checkAndApply(manual = true))

        assertRoutingWorksOnSyncedDataset(data102)
    }

    private fun createAndroidSyncPipeline(
        baseUrl: String
    ): Pair<BaselineDataRepository, BaselineDataUpdater> {
        val layout = BaselineStorageLayout(tempFolder.newFolder("contract-sync-${System.nanoTime()}"))
        val stateStore = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(
            storageLayout = layout,
            stateStore = stateStore,
            fallbackLoader = null,
            logger = { _, _ -> }
        )
        val endpointStore = object : ServerEndpointStore {
            private val urlFlow = MutableStateFlow(baseUrl)
            override fun observeBaseUrl(): Flow<String> = urlFlow
            override suspend fun readBaseUrl(): String = urlFlow.value
            override suspend fun saveOverrideBaseUrl(url: String?) {
                urlFlow.value = (url ?: baseUrl).trim().trimEnd('/')
            }
            override fun defaultBaseUrl(): String = baseUrl
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val remote = HttpDataUpdateRemoteSource(
            endpointStore = endpointStore,
            client = client,
            allowCleartext = true
        )
        val updater = BaselineDataUpdater(
            repository = repo,
            remoteSource = remote,
            stateStore = stateStore,
            logger = { _, _ -> }
        )
        return repo to updater
    }

    private suspend fun assertRoutingWorksOnSyncedDataset(data: BaselineData) {
        val fixture = loadAcceptanceFixture()
        val acc01 = fixture.cases.first { it.id == "ACC-01" }
        val planner = JourneyPlanner(data, deterministicAcceptanceWalkProvider(fixture.walkModel.distanceFactor))
        val result = planner.plan(acc01.origin.toPlacePoint(), acc01.destination.toPlacePoint())
        assertTrue("Expected Ready plan for ACC-01 on synced dataset, got $result", result is PlanResult.Ready)
        val rides = (result as PlanResult.Ready).plans.flatMap { it.legs.filterIsInstance<Leg.Ride>() }
        assertTrue("Expected Route 01 in ACC-01 plans", rides.any { it.routeId == 1 })
    }

    private data class BuiltRelease(
        val version: String,
        val zipBytes: ByteArray,
        val zipSha256: String,
        val latestMetadataJson: String
    )

    private fun buildBackendCompatibleRelease(
        version: String,
        releasedAt: String,
        notes: String,
        rollbackFromVersion: String?,
        stopsBytes: ByteArray,
        directionsBytes: ByteArray,
        routesBytes: ByteArray
    ): BuiltRelease {
        val stopsSha = sha256Hex(stopsBytes)
        val dirsSha = sha256Hex(directionsBytes)
        val routesSha = sha256Hex(routesBytes)
        val totalJsonSize = stopsBytes.size.toLong() + directionsBytes.size.toLong() + routesBytes.size.toLong()

        val manifestJson = buildJsonObject {
            put("version", version)
            put("releasedAt", releasedAt)
            put("sizeBytes", totalJsonSize)
            put(
                "files",
                buildJsonObject {
                    put("stops.json", buildJsonObject {
                        put("sizeBytes", stopsBytes.size.toLong())
                        put("sha256", stopsSha)
                    })
                    put("directions.json", buildJsonObject {
                        put("sizeBytes", directionsBytes.size.toLong())
                        put("sha256", dirsSha)
                    })
                    put("routes.json", buildJsonObject {
                        put("sizeBytes", routesBytes.size.toLong())
                        put("sha256", routesSha)
                    })
                }
            )
            put(
                "counts",
                buildJsonObject {
                    put("routes", expectedCounts.routes)
                    put("directions", expectedCounts.directions)
                    put("stops", expectedCounts.stops)
                    put("stopVisits", expectedCounts.stopVisits)
                }
            )
        }.toString().toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            for ((name, bytes) in listOf(
                "manifest.json" to manifestJson,
                "stops.json" to stopsBytes,
                "directions.json" to directionsBytes,
                "routes.json" to routesBytes
            )) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        val zipBytes = baos.toByteArray()
        val zipSha256 = sha256Hex(zipBytes)

        val latestMetadataJson = buildJsonObject {
            put("version", version)
            put("releasedAt", releasedAt)
            put("sizeBytes", zipBytes.size.toLong())
            put("sha256", zipSha256)
            put("url", "/api/releases/$version/package.zip")
            put("notes", notes)
            put("rollbackFromVersion", rollbackFromVersion)
            put(
                "counts",
                buildJsonObject {
                    put("routes", expectedCounts.routes)
                    put("directions", expectedCounts.directions)
                    put("stops", expectedCounts.stops)
                    put("stopVisits", expectedCounts.stopVisits)
                }
            )
        }.toString()

        return BuiltRelease(version, zipBytes, zipSha256, latestMetadataJson)
    }

    private fun updateRouteFareJson(
        routesBytes: ByteArray,
        routeId: Int,
        newFareVnd: Int
    ): ByteArray {
        val parsed = json.parseToJsonElement(routesBytes.decodeToString()).jsonArray
        val updated = JsonArray(
            parsed.map { element ->
                val obj = element.jsonObject
                if (obj.getValue("id").jsonPrimitive.int == routeId) {
                    JsonObject(obj.toMutableMap().apply { put("fareVnd", JsonPrimitive(newFareVnd)) })
                } else {
                    obj
                }
            }
        )
        return updated.toString().toByteArray(Charsets.UTF_8)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
