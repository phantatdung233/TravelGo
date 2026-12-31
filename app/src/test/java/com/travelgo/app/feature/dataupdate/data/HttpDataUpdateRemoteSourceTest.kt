package com.travelgo.app.feature.dataupdate.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.baseline.BaselineStorageLayout
import com.travelgo.app.core.baseline.InMemoryDataUpdateStateStore
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.normalizeServerBaseUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HttpDataUpdateRemoteSourceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun testClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    private fun inMemoryEndpointStore(
        initialUrl: String = server.url("/").toString().trimEnd('/')
    ): InMemoryServerEndpointStore = InMemoryServerEndpointStore(initialUrl)

    @Test
    fun fetchesLatestMetadataAndIgnoresExtraCmsFields() = runBlocking {
        val sha = "a".repeat(64)
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "version": "1.0.0",
                      "releasedAt": "2026-12-31T00:00:00+07:00",
                      "sizeBytes": 788146,
                      "sha256": "$sha",
                      "url": "/api/releases/1.0.0/package.zip",
                      "notes": "Initial baseline release",
                      "rollbackFromVersion": null,
                      "counts": {
                        "routes": 118,
                        "directions": 236,
                        "stops": 4279,
                        "stopVisits": 9888
                      }
                    }
                    """.trimIndent()
                )
        )

        val remote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            client = testClient(),
            allowCleartext = true
        )

        val metadata = remote.fetchLatestMetadata()
        val request = server.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/api/releases/latest", request.path)
        assertEquals("application/json", request.getHeader("Accept"))
        assertTrue(request.getHeader("User-Agent")!!.startsWith("TravelGo/"))

        assertEquals("1.0.0", metadata.version)
        assertEquals("2026-12-31T00:00:00+07:00", metadata.releasedAt)
        assertEquals(788146L, metadata.sizeBytes)
        assertEquals(sha, metadata.sha256)
        assertEquals("/api/releases/1.0.0/package.zip", metadata.url)
    }

    @Test
    fun downloadsRelativeAndAbsolutePackageUrls() = runBlocking {
        val payloadA = "zip-bytes-relative".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/zip")
                .setBody(Buffer().write(payloadA))
        )

        val remote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            client = testClient(),
            allowCleartext = true
        )

        val relativeDest = File(tempFolder.root, "nested/relative.zip")
        remote.downloadPackage("/api/releases/1.0.0/package.zip", relativeDest)
        val req1 = server.takeRequest()
        assertEquals("/api/releases/1.0.0/package.zip", req1.path)
        assertArrayEquals(payloadA, relativeDest.readBytes())

        val secondServer = MockWebServer()
        secondServer.start()
        try {
            val payloadB = "zip-bytes-absolute".toByteArray()
            secondServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payloadB))
            )
            val absoluteUrl = secondServer.url("/external/releases/1.0.0.zip").toString()
            val absDest = File(tempFolder.root, "absolute.zip")
            remote.downloadPackage(absoluteUrl, absDest)
            val req2 = secondServer.takeRequest()
            assertEquals("/external/releases/1.0.0.zip", req2.path)
            assertArrayEquals(payloadB, absDest.readBytes())
        } finally {
            secondServer.shutdown()
        }
    }

    @Test
    fun throwsIoExceptionOnNon2xxAndIllegalStateOnMalformedJson() = runBlocking {
        val remote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            client = testClient(),
            allowCleartext = true
        )

        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"NO_ACTIVE_RELEASE"}"""))
        try {
            remote.fetchLatestMetadata()
            fail("Expected HttpStatusException on 404 metadata")
        } catch (error: HttpStatusException) {
            assertEquals(404, error.code)
        }

        server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
        try {
            remote.downloadPackage("/api/releases/1.0.0/package.zip", tempFolder.newFile("fail.zip"))
            fail("Expected HttpStatusException on 500 download")
        } catch (error: HttpStatusException) {
            assertEquals(500, error.code)
        }

        server.enqueue(MockResponse().setResponseCode(200).setBody("{not json"))
        try {
            remote.fetchLatestMetadata()
            fail("Expected IllegalStateException on malformed JSON")
        } catch (_: IllegalStateException) {
            // Expected
        }

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"version":"1.0.0"}"""))
        try {
            remote.fetchLatestMetadata()
            fail("Expected IllegalStateException on missing fields")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun enforcesHttpsInReleaseMode() = runBlocking {
        val releaseRemote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore("http://10.0.2.2:3001"),
            client = testClient(),
            allowCleartext = false
        )

        try {
            releaseRemote.fetchLatestMetadata()
            fail("Expected release mode to reject http:// baseUrl")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        val httpsStore = inMemoryEndpointStore("https://api.travelgo.app")
        val releaseRemoteHttpsBase = HttpDataUpdateRemoteSource(
            endpointStore = httpsStore,
            client = testClient(),
            allowCleartext = false
        )
        try {
            releaseRemoteHttpsBase.downloadPackage(
                "http://insecure.example.com/1.0.0.zip",
                tempFolder.newFile("blocked.zip")
            )
            fail("Expected release mode to reject http:// absolute package URL")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        // Release defaultClient disables HTTPS -> HTTP SSL redirect downgrades.
        val releaseClient = HttpDataUpdateRemoteSource.defaultClient(allowCleartext = false)
        assertTrue(
            "Release client must not follow cross-protocol HTTPS -> HTTP redirects",
            !releaseClient.followSslRedirects
        )
        val debugClient = HttpDataUpdateRemoteSource.defaultClient(allowCleartext = true)
        assertTrue(
            "Debug client may follow cross-protocol redirects for local testing",
            debugClient.followSslRedirects
        )

        // When OkHttp refuses a 302 downgrade redirect, remote source surfaces HttpStatusException(302).
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", "http://downgraded.example.com/baseline-1.0.0.zip")
        )
        val noRedirectClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val redirectGuardRemote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            allowCleartext = true,
            client = noRedirectClient
        )
        try {
            redirectGuardRemote.downloadPackage(
                "/api/releases/1.0.0/package.zip",
                tempFolder.newFile("redirect-blocked.zip")
            )
            fail("Expected unfollowed 302 downgrade redirect to throw HttpStatusException")
        } catch (error: HttpStatusException) {
            assertEquals(302, error.code)
        }
    }

    @Test
    fun switchesTargetServerWhenEndpointOverrideChanges() = runBlocking {
        val secondServer = MockWebServer()
        secondServer.start()
        try {
            val endpointStore = inMemoryEndpointStore(server.url("/").toString().trimEnd('/'))
            val remote = HttpDataUpdateRemoteSource(
                endpointStore = endpointStore,
                client = testClient(),
                allowCleartext = true
            )

            endpointStore.saveOverrideBaseUrl(secondServer.url("/").toString())
            secondServer.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """
                        {
                          "version": "1.2.0",
                          "releasedAt": "2026-12-31T00:00:00+07:00",
                          "sizeBytes": 1234,
                          "sha256": "${"b".repeat(64)}",
                          "url": "/api/releases/1.2.0/package.zip"
                        }
                        """.trimIndent()
                    )
            )

            val metadata = remote.fetchLatestMetadata()
            assertEquals("1.2.0", metadata.version)
            assertEquals(0, server.requestCount)
            assertEquals(1, secondServer.requestCount)
        } finally {
            secondServer.shutdown()
        }
    }

    @Test
    fun preferencesServerEndpointStorePersistsDebugOverrideAndIgnoresInRelease() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dsFile = File(tempFolder.newFolder("ds"), "endpoint.preferences_pb")
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { dsFile }

            val debugStore = PreferencesServerEndpointStore(
                dataStore = dataStore,
                defaultUrl = "http://10.0.2.2:3001/",
                allowOverride = true
            )
            assertEquals("http://10.0.2.2:3001", debugStore.defaultBaseUrl())
            assertEquals("http://10.0.2.2:3001", debugStore.readBaseUrl())

            debugStore.saveOverrideBaseUrl("http://192.168.1.50:3001/")
            assertEquals("http://192.168.1.50:3001", debugStore.readBaseUrl())

            try {
                debugStore.saveOverrideBaseUrl("ftp://invalid")
                fail("Expected invalid scheme to be rejected")
            } catch (_: IllegalArgumentException) {
                // Expected
            }

            // Release store always returns default URL regardless of persisted override
            val releaseStore = PreferencesServerEndpointStore(
                dataStore = dataStore,
                defaultUrl = "https://api.travelgo.app",
                allowOverride = false
            )
            assertEquals("https://api.travelgo.app", releaseStore.readBaseUrl())
            releaseStore.saveOverrideBaseUrl("http://evil.local:3001")
            assertEquals("https://api.travelgo.app", releaseStore.readBaseUrl())

            // Reset debug override
            debugStore.saveOverrideBaseUrl(null)
            assertEquals("http://10.0.2.2:3001", debugStore.readBaseUrl())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun endToEndColdStartSyncOverMockWebServerActivatesReal118RouteSnapshot() = runBlocking {
        val zipFile = tempFolder.newFile("release-1.0.0.zip")
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            for (name in listOf("manifest.json", "stops.json", "directions.json", "routes.json")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(readTestBaselineResource(name))
                zip.closeEntry()
            }
        }
        val zipBytes = zipFile.readBytes()
        val zipSha256 = MessageDigest.getInstance("SHA-256")
            .digest(zipBytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "version": "1.0.0",
                      "releasedAt": "2026-12-31T00:00:00+07:00",
                      "sizeBytes": ${zipBytes.size},
                      "sha256": "$zipSha256",
                      "url": "/api/releases/1.0.0/package.zip"
                    }
                    """.trimIndent()
                )
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/zip")
                .setBody(Buffer().write(zipBytes))
        )

        val layout = BaselineStorageLayout(tempFolder.newFolder("e2e-updates"))
        val stateStore = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(layout, stateStore, fallbackLoader = null, logger = { _, _ -> })
        val remote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            client = testClient(),
            allowCleartext = true
        )
        val updater = BaselineDataUpdater(
            repository = repo,
            remoteSource = remote,
            stateStore = stateStore,
            logger = { _, _ -> }
        )

        val result = updater.checkAndApply(manual = true)
        assertTrue("Expected Updated, got $result", result is DataUpdateResult.Updated)
        assertTrue(repo.hasLocalRelease())
        val data = repo.loadBaseline()
        assertEquals(118, data.routes.size)
        assertEquals(236, data.directions.size)
        assertEquals(4279, data.stops.size)
        val source = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.0", source.version)
        assertEquals(zipSha256, source.packageSha256)
    }

    @Test
    fun abortsAndDeletesPartialFileWhenDownloadExceedsMaxPackageBytes() = runBlocking {
        val oversizedPayload = ByteArray(2048) { 0x42 }
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/zip")
                .setChunkedBody(Buffer().write(oversizedPayload), 512)
        )

        val cappedRemote = HttpDataUpdateRemoteSource(
            endpointStore = inMemoryEndpointStore(),
            client = testClient(),
            allowCleartext = true,
            maxPackageBytes = 1024L
        )
        val destFile = File(tempFolder.root, "oversized.zip")
        try {
            cappedRemote.downloadPackage("/api/releases/1.0.0/package.zip", destFile)
            fail("Expected IOException when stream exceeds maxPackageBytes")
        } catch (_: IOException) {
            // Expected
        }
        assertTrue("Partial oversized file should be deleted", !destFile.exists())
    }
}

internal class InMemoryServerEndpointStore(
    private val defaultUrl: String = "http://10.0.2.2:3001"
) : ServerEndpointStore {
    private val normalizedDefault = defaultUrl.trim().trimEnd('/')
    private val flow = MutableStateFlow(normalizedDefault)

    override fun observeBaseUrl(): Flow<String> = flow

    override suspend fun readBaseUrl(): String = flow.value

    override suspend fun saveOverrideBaseUrl(url: String?) {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            flow.value = normalizedDefault
            return
        }
        val normalized = normalizeServerBaseUrl(trimmed, allowCleartext = true)
            ?: throw IllegalArgumentException(
                "Địa chỉ máy chủ không hợp lệ (cần bắt đầu bằng http:// hoặc https://)"
            )
        flow.value = normalized
    }

    override fun defaultBaseUrl(): String = normalizedDefault
}
