package com.travelgo.app.feature.dataupdate.data

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.baseline.BaselineDataParser
import com.travelgo.app.core.baseline.BaselineDataRepository
import com.travelgo.app.core.baseline.BaselineStorageLayout
import com.travelgo.app.core.baseline.InMemoryDataUpdateStateStore
import com.travelgo.app.core.model.AUTO_CHECK_INTERVAL_MILLIS
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.RemoteDatasetMetadata
import com.travelgo.app.feature.dataupdate.domain.DataUpdateRemoteSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BaselineDataUpdaterTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private var nowMillis = 1_765_843_200_000L

    private fun loadFixture() = BaselineDataParser.parse(::readTestBaselineResource)

    private fun sha256Of(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes())
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun createValidBundleZip(
        version: String,
        omitFile: String? = null,
        routesOverride: ByteArray? = null,
        extraEntryName: String? = null
    ): File {
        val zipFile = tempFolder.newFile("bundle-$version-${System.nanoTime()}.zip")
        val files = linkedMapOf<String, ByteArray>()
        val manifestText = readTestBaselineResource("manifest.json").decodeToString()
            .replace("\"version\": \"1.0.0\"", "\"version\": \"$version\"")
        files["manifest.json"] = manifestText.toByteArray(Charsets.UTF_8)
        for (name in listOf("stops.json", "directions.json", "routes.json")) {
            if (name != omitFile) {
                files[name] = if (name == "routes.json" && routesOverride != null) {
                    routesOverride
                } else {
                    readTestBaselineResource(name)
                }
            }
        }
        ZipOutputStream(zipFile.outputStream()).use { zip ->
            for ((name, bytes) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            if (extraEntryName != null) {
                zip.putNextEntry(ZipEntry(extraEntryName))
                zip.write("evil".toByteArray())
                zip.closeEntry()
            }
        }
        return zipFile
    }

    private fun metadataFor(zipFile: File, version: String, sha256: String = sha256Of(zipFile)) =
        RemoteDatasetMetadata(
            version = version,
            releasedAt = "2026-12-16T00:00:00+07:00",
            sizeBytes = zipFile.length(),
            sha256 = sha256,
            url = "/api/releases/$version/package.zip"
        )

    private fun createFixture(
        remoteSource: DataUpdateRemoteSource,
        metadataTimeoutMillis: Long = 5_000L,
        store: InMemoryDataUpdateStateStore = InMemoryDataUpdateStateStore(),
        seedInitialLocalRelease: Boolean = true,
        logs: MutableList<String> = mutableListOf()
    ): Triple<BaselineDataRepository, BaselineDataUpdater, InMemoryDataUpdateStateStore> {
        val layout = BaselineStorageLayout(tempFolder.newFolder("updates-${System.nanoTime()}"))
        val repository = BaselineDataRepository(
            storageLayout = layout,
            stateStore = store,
            fallbackLoader = null,
            logger = { msg, _ -> logs += msg }
        )
        if (seedInitialLocalRelease) {
            val staged = tempFolder.newFolder("seed-${System.nanoTime()}")
            for (name in listOf("manifest.json", "stops.json", "directions.json", "routes.json")) {
                File(staged, name).writeBytes(readTestBaselineResource(name))
            }
            runBlocking {
                repository.activateRemote(
                    version = "1.0.0",
                    validatedDir = staged,
                    validatedData = loadFixture(),
                    appliedAtEpochMillis = nowMillis - 100_000L,
                    packageSha256 = "f".repeat(64)
                )
            }
        }
        val updater = BaselineDataUpdater(
            repository = repository,
            remoteSource = remoteSource,
            stateStore = store,
            clockMillis = { nowMillis },
            metadataTimeoutMillis = metadataTimeoutMillis,
            logger = { msg, _ -> logs += msg }
        )
        return Triple(repository, updater, store)
    }

    private fun fakeRemote(
        metadataBlock: suspend () -> RemoteDatasetMetadata,
        downloadBlock: suspend (String, File) -> Unit = { _, _ -> }
    ) = object : DataUpdateRemoteSource {
        override suspend fun fetchLatestMetadata() = metadataBlock()
        override suspend fun downloadPackage(url: String, destinationFile: File) =
            downloadBlock(url, destinationFile)
    }

    @Test
    fun coldStartWithoutLocalReleaseDownloadsAndActivatesDirectly() = runBlocking {
        val zipFile = createValidBundleZip("1.0.0")
        val metadata = metadataFor(zipFile, "1.0.0")
        val (repo, updater, store) = createFixture(
            remoteSource = fakeRemote(
                metadataBlock = { metadata },
                downloadBlock = { _, dest -> zipFile.copyTo(dest, overwrite = true) }
            ),
            seedInitialLocalRelease = false
        )

        assertFalse(repo.hasLocalRelease())
        assertEquals(ActiveDataSource.NotSynced, repo.activeSource())

        val result = updater.checkAndApply(manual = true)
        assertTrue("Expected Updated on cold start, got $result", result is DataUpdateResult.Updated)
        assertTrue(repo.hasLocalRelease())
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        val source = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.0", source.version)
        assertEquals(metadata.sha256, source.packageSha256)
        assertEquals(nowMillis, store.read().lastCheckedAtEpochMillis)
    }

    @Test
    fun coldStartWithBadChecksumOrMalformedSemVerFailsWithoutLocalRelease() = runBlocking {
        val zipFile = createValidBundleZip("1.0.0")
        val (repo1, badShaUpdater, _) = createFixture(
            remoteSource = fakeRemote(
                metadataBlock = { metadataFor(zipFile, "1.0.0", sha256 = "0".repeat(64)) },
                downloadBlock = { _, dest -> zipFile.copyTo(dest, overwrite = true) }
            ),
            seedInitialLocalRelease = false
        )
        assertEquals(
            DataUpdateFailureReason.CHECKSUM_MISMATCH,
            (badShaUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )
        assertFalse(repo1.hasLocalRelease())

        val (repo2, badSemVerUpdater, _) = createFixture(
            remoteSource = fakeRemote(
                metadataBlock = { metadataFor(zipFile, "not-semver") }
            ),
            seedInitialLocalRelease = false
        )
        assertEquals(
            DataUpdateFailureReason.INVALID_METADATA,
            (badSemVerUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )
        assertFalse(repo2.hasLocalRelease())
    }

    @Test
    fun updatesSuccessfullyWhenRemoteVersionIsNewerAndValidIncludingMonotonicRollback() = runBlocking {
        val zip101 = createValidBundleZip("1.0.1")
        val zip102 = createValidBundleZip("1.0.2")
        var currentMetadata = metadataFor(zip101, "1.0.1")
        var currentZip = zip101

        val (repo, updater, store) = createFixture(
            fakeRemote(
                metadataBlock = { currentMetadata },
                downloadBlock = { _, dest -> currentZip.copyTo(dest, overwrite = true) }
            )
        )

        val result = updater.checkAndApply(manual = true)
        assertTrue(result is DataUpdateResult.Updated)
        val updated = result as DataUpdateResult.Updated
        assertEquals("1.0.1", updated.manifest.version)
        assertEquals("1.0.1", repo.loadBaseline().manifest.version)
        val activeSource = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.1", activeSource.version)
        assertEquals(currentMetadata.sha256, activeSource.packageSha256)
        assertEquals(nowMillis, store.read().lastCheckedAtEpochMillis)
        assertFalse(repo.storageLayout.pendingDir.exists())

        // Rollback published as monotonically bumped 1.0.2 adopts smoothly
        nowMillis += 1_000L
        currentMetadata = metadataFor(zip102, "1.0.2")
        currentZip = zip102
        val rollbackResult = updater.checkAndApply(manual = true)
        assertTrue(rollbackResult is DataUpdateResult.Updated)
        assertEquals("1.0.2", repo.loadBaseline().manifest.version)
    }

    @Test
    fun rejectsChecksumMismatchAndKeepsCurrentData() = runBlocking {
        val zipFile = createValidBundleZip("1.0.1")
        val logs = mutableListOf<String>()
        val (repo, updater, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(zipFile, "1.0.1", sha256 = "0".repeat(64)) },
                downloadBlock = { _, dest -> zipFile.copyTo(dest, overwrite = true) }
            ),
            logs = logs
        )

        val result = updater.checkAndApply(manual = true)
        assertEquals(DataUpdateFailureReason.CHECKSUM_MISMATCH, (result as DataUpdateResult.Failed).reason)
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        val active = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.0", active.version)
        assertFalse(repo.storageLayout.pendingDir.exists())
        assertTrue(logs.isNotEmpty())
    }

    @Test
    fun rejectsCorruptZipAndKeepsCurrentData() = runBlocking {
        val garbageZip = tempFolder.newFile("garbage.zip").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
        val (repo, updater, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(garbageZip, "1.0.1") },
                downloadBlock = { _, dest -> garbageZip.copyTo(dest, overwrite = true) }
            )
        )

        val result = updater.checkAndApply(manual = true)
        assertEquals(DataUpdateFailureReason.EXTRACT_FAILED, (result as DataUpdateResult.Failed).reason)
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        assertFalse(repo.storageLayout.pendingDir.exists())
    }

    @Test
    fun rejectsZipSlipEntryAndKeepsCurrentData() = runBlocking {
        val evilZip = createValidBundleZip("1.0.1", extraEntryName = "../escape.txt")
        val (repo, updater, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(evilZip, "1.0.1") },
                downloadBlock = { _, dest -> evilZip.copyTo(dest, overwrite = true) }
            )
        )

        val result = updater.checkAndApply(manual = true)
        assertEquals(DataUpdateFailureReason.EXTRACT_FAILED, (result as DataUpdateResult.Failed).reason)
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        assertFalse(File(repo.storageLayout.pendingDir, "escape.txt").exists())
    }

    @Test
    fun rejectsMissingRequiredFileAndMalformedJson() = runBlocking {
        val missingRoutesZip = createValidBundleZip("1.0.1", omitFile = "routes.json")
        val (repo1, updater1, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(missingRoutesZip, "1.0.1") },
                downloadBlock = { _, dest -> missingRoutesZip.copyTo(dest, overwrite = true) }
            )
        )
        assertEquals(
            DataUpdateFailureReason.VALIDATION_FAILED,
            (updater1.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )
        assertEquals("1.0.0", repo1.loadBaseline().manifest.version)

        val badJsonZip = createValidBundleZip("1.0.1", routesOverride = "{broken json".toByteArray())
        val (repo2, updater2, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(badJsonZip, "1.0.1") },
                downloadBlock = { _, dest -> badJsonZip.copyTo(dest, overwrite = true) }
            )
        )
        assertEquals(
            DataUpdateFailureReason.VALIDATION_FAILED,
            (updater2.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )
        assertEquals("1.0.0", repo2.loadBaseline().manifest.version)
    }

    @Test
    fun handlesNetworkErrorTimeoutAndIoExceptionDuringDownload() = runBlocking {
        val (_, networkUpdater, _) = createFixture(
            fakeRemote(metadataBlock = { throw IOException("No network") })
        )
        assertEquals(
            DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
            (networkUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )

        val (_, timeoutUpdater, _) = createFixture(
            fakeRemote(metadataBlock = {
                delay(500)
                RemoteDatasetMetadata(
                    "1.0.1",
                    "2026-12-16T00:00:00+07:00",
                    10,
                    "a".repeat(64),
                    "/api/releases/1.0.1/package.zip"
                )
            }),
            metadataTimeoutMillis = 50L
        )
        assertEquals(
            DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
            (timeoutUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )

        val zipFile = createValidBundleZip("1.0.1")
        val (repo, diskFullUpdater, _) = createFixture(
            fakeRemote(
                metadataBlock = { metadataFor(zipFile, "1.0.1") },
                downloadBlock = { _, _ -> throw IOException("No space left on device") }
            )
        )
        assertEquals(
            DataUpdateFailureReason.DOWNLOAD_FAILED,
            (diskFullUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed).reason
        )
        assertEquals("1.0.0", repo.loadBaseline().manifest.version)
        assertFalse(repo.storageLayout.pendingDir.exists())
    }

    @Test
    fun ignoresEqualOlderOrMalformedSemVerAndThrottlesAutoCheck() = runBlocking {
        var fetchCalls = 0
        var remoteVersion = "1.0.0"
        val logs = mutableListOf<String>()
        val (_, updater, _) = createFixture(
            fakeRemote(metadataBlock = {
                fetchCalls++
                RemoteDatasetMetadata(
                    remoteVersion,
                    "2026-12-16T00:00:00+07:00",
                    10,
                    "a".repeat(64),
                    "/api/releases/$remoteVersion/package.zip"
                )
            }),
            logs = logs
        )

        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = false))
        assertEquals(1, fetchCalls)

        nowMillis += AUTO_CHECK_INTERVAL_MILLIS - 1_000L
        assertEquals(DataUpdateResult.Throttled, updater.checkAndApply(manual = false))
        assertEquals(1, fetchCalls)

        remoteVersion = "0.9.9"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = true))
        assertEquals(2, fetchCalls)

        remoteVersion = "not-semver"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = true))
        assertEquals(3, fetchCalls)
        assertTrue(logs.any { it.contains("not-semver") })

        nowMillis += AUTO_CHECK_INTERVAL_MILLIS
        remoteVersion = "1.0.0"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = false))
        assertEquals(4, fetchCalls)
    }

    @Test
    fun distinguishesServerHttpErrorsFromNetworkAndDoesNotRecordLastCheckedOnInvalidLocalUrl() = runBlocking {
        val (_, serverErrUpdater, serverErrStore) = createFixture(
            fakeRemote(metadataBlock = { throw HttpStatusException(404, "HTTP 404") })
        )
        val serverErrResult = serverErrUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed
        assertEquals(DataUpdateFailureReason.SERVER_ERROR, serverErrResult.reason)
        assertEquals(
            "Máy chủ chưa có bản phát hành hoặc đang gặp lỗi (HTTP 404)",
            serverErrResult.message
        )
        assertEquals(null, serverErrStore.read().lastCheckedAtEpochMillis)

        val (_, invalidUrlUpdater, invalidUrlStore) = createFixture(
            fakeRemote(metadataBlock = { throw IllegalArgumentException("Chỉ cho phép kết nối HTTPS") })
        )
        val invalidUrlResult = invalidUrlUpdater.checkAndApply(manual = true) as DataUpdateResult.Failed
        assertEquals(DataUpdateFailureReason.INVALID_METADATA, invalidUrlResult.reason)
        assertEquals(null, invalidUrlStore.read().lastCheckedAtEpochMillis)
    }
}
