package com.example.travelgo.data

import com.example.travelgo.data.source.BaselineDataRepository
import com.example.travelgo.data.source.BaselineStorageLayout
import com.example.travelgo.data.source.asset.BaselineDataParser
import com.example.travelgo.data.update.BaselineDataUpdater
import com.example.travelgo.data.update.DataUpdateRemoteSource
import com.example.travelgo.domain.AUTO_CHECK_INTERVAL_MILLIS
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataUpdateFailureReason
import com.example.travelgo.domain.DataUpdateResult
import com.example.travelgo.domain.RemoteDatasetMetadata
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

    private val assetsDir = File("src/main/assets/baseline")
    private var nowMillis = 1_765_843_200_000L

    private fun loadEmbedded() = BaselineDataParser.parse { name ->
        File(assetsDir, name).readBytes()
    }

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
        val manifestText = File(assetsDir, "manifest.json").readText()
            .replace("\"version\": \"1.0.0\"", "\"version\": \"$version\"")
        files["manifest.json"] = manifestText.toByteArray(Charsets.UTF_8)
        for (name in listOf("stops.json", "directions.json", "routes.json")) {
            if (name != omitFile) {
                files[name] = if (name == "routes.json" && routesOverride != null) {
                    routesOverride
                } else {
                    File(assetsDir, name).readBytes()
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
            url = "gs://travelgo-test/baseline/baseline-$version.zip"
        )

    private fun createFixture(
        remoteSource: DataUpdateRemoteSource,
        metadataTimeoutMillis: Long = 5_000L,
        store: InMemoryDataUpdateStateStore = InMemoryDataUpdateStateStore(),
        logs: MutableList<String> = mutableListOf()
    ): Triple<BaselineDataRepository, BaselineDataUpdater, InMemoryDataUpdateStateStore> {
        val layout = BaselineStorageLayout(tempFolder.newFolder("updates-${System.nanoTime()}"))
        val repository = BaselineDataRepository(::loadEmbedded, layout, store, logger = { msg, _ -> logs += msg })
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
    fun updatesSuccessfullyWhenRemoteVersionIsNewerAndValid() = runBlocking {
        val zipFile = createValidBundleZip("1.0.1")
        val metadata = metadataFor(zipFile, "1.0.1")
        val (repo, updater, store) = createFixture(
            fakeRemote(
                metadataBlock = { metadata },
                downloadBlock = { _, dest -> zipFile.copyTo(dest, overwrite = true) }
            )
        )

        val result = updater.checkAndApply(manual = true)
        assertTrue(result is DataUpdateResult.Updated)
        val updated = result as DataUpdateResult.Updated
        assertEquals("1.0.1", updated.manifest.version)
        assertEquals("1.0.1", repo.loadBaseline().manifest.version)
        val activeSource = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.1", activeSource.version)
        assertEquals(metadata.sha256, activeSource.packageSha256)
        assertEquals(nowMillis, store.read().lastCheckedAtEpochMillis)
        assertFalse(repo.storageLayout.pendingDir.exists())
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
        assertEquals(ActiveDataSource.Embedded, repo.activeSource())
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
                RemoteDatasetMetadata("1.0.1", "2026-12-16T00:00:00+07:00", 10, "a".repeat(64), "gs://b/x.zip")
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
                RemoteDatasetMetadata(remoteVersion, "2026-12-16T00:00:00+07:00", 10, "a".repeat(64), "gs://b/x.zip")
            }),
            logs = logs
        )

        // First auto check runs -> equal version -> UpToDate
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = false))
        assertEquals(1, fetchCalls)

        // Second auto check within 24h is throttled
        nowMillis += AUTO_CHECK_INTERVAL_MILLIS - 1_000L
        assertEquals(DataUpdateResult.Throttled, updater.checkAndApply(manual = false))
        assertEquals(1, fetchCalls)

        // Manual check bypasses throttle -> older version -> UpToDate
        remoteVersion = "0.9.9"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = true))
        assertEquals(2, fetchCalls)

        // Manual check with malformed semver -> ignored safely as UpToDate and logged
        remoteVersion = "not-semver"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = true))
        assertEquals(3, fetchCalls)
        assertTrue(logs.any { it.contains("not-semver") })

        // After 24h, auto check runs again
        nowMillis += AUTO_CHECK_INTERVAL_MILLIS
        remoteVersion = "1.0.0"
        assertEquals(DataUpdateResult.UpToDate("1.0.0"), updater.checkAndApply(manual = false))
        assertEquals(4, fetchCalls)
    }
}
