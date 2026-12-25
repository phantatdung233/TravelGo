package com.example.travelgo.data

import com.example.travelgo.data.source.BaselineDataRepository
import com.example.travelgo.data.source.BaselineStorageLayout
import com.example.travelgo.data.source.asset.BaselineDataParser
import com.example.travelgo.data.update.DataUpdatePersistedState
import com.example.travelgo.data.update.DataUpdateStateStore
import com.example.travelgo.domain.ActiveDataSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class BaselineDataRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val assetsDir = File("src/main/assets/baseline")

    private fun copyAssetsWithVersion(targetDir: File, version: String): File {
        targetDir.mkdirs()
        for (name in listOf("stops.json", "directions.json", "routes.json")) {
            File(assetsDir, name).copyTo(File(targetDir, name), overwrite = true)
        }
        val manifestText = File(assetsDir, "manifest.json").readText()
            .replace("\"version\": \"1.0.0\"", "\"version\": \"$version\"")
        File(targetDir, "manifest.json").writeText(manifestText)
        return targetDir
    }

    private fun loadEmbedded() = BaselineDataParser.parse { name ->
        File(assetsDir, name).readBytes()
    }

    @Test
    fun cleansOrphanedPendingDirectoryAndUsesEmbeddedWhenNoRemoteActive() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val stalePendingFile = File(layout.pendingDir, "partial.zip").apply {
            parentFile?.mkdirs()
            writeText("partial")
        }
        val store = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(::loadEmbedded, layout, store, logger = { _, _ -> })

        val data = repo.loadBaseline()
        assertEquals("1.0.0", data.manifest.version)
        assertEquals(ActiveDataSource.Embedded, repo.activeSource())
        assertFalse(stalePendingFile.exists())
        assertFalse(layout.pendingDir.exists())
    }

    @Test
    fun prefersActivatedRemoteDirectoryOverEmbeddedAssets() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val releaseDir = layout.releaseDir("1.0.1-1000")
        copyAssetsWithVersion(releaseDir, "1.0.1")
        val store = InMemoryDataUpdateStateStore(
            DataUpdatePersistedState(
                activeVersion = "1.0.1",
                activeDirName = "1.0.1-1000",
                appliedAtEpochMillis = 1_765_843_200_000L,
                packageSha256 = "a".repeat(64)
            )
        )
        val embeddedCalls = AtomicInteger()
        val repo = BaselineDataRepository(
            embeddedLoader = {
                embeddedCalls.incrementAndGet()
                loadEmbedded()
            },
            storageLayout = layout,
            stateStore = store,
            logger = { _, _ -> }
        )

        val data = repo.loadBaseline()
        assertEquals("1.0.1", data.manifest.version)
        assertEquals(0, embeddedCalls.get())
        val source = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.1", source.version)
        assertEquals(1_765_843_200_000L, source.appliedAtEpochMillis)
        assertEquals("a".repeat(64), source.packageSha256)
    }

    @Test
    fun fallsBackToEmbeddedAndClearsStateWhenRemoteDirectoryCorruptedOrMissing() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val brokenDir = layout.releaseDir("1.0.1-broken")
        copyAssetsWithVersion(brokenDir, "1.0.1")
        File(brokenDir, "routes.json").writeText("{corrupt")

        val logs = mutableListOf<String>()
        val store = InMemoryDataUpdateStateStore(
            DataUpdatePersistedState(
                activeVersion = "1.0.1",
                activeDirName = "1.0.1-broken",
                appliedAtEpochMillis = 1000L,
                packageSha256 = "b".repeat(64)
            )
        )
        val repo = BaselineDataRepository(::loadEmbedded, layout, store, logger = { msg, _ -> logs += msg })

        val data = repo.loadBaseline()
        assertEquals("1.0.0", data.manifest.version)
        assertEquals(ActiveDataSource.Embedded, repo.activeSource())
        assertTrue(logs.isNotEmpty())
        assertEquals(null, store.read().activeVersion)
    }

    @Test
    fun loadFromRejectsMissingFileOrChecksumMismatchOrBadJson() {
        val layout = BaselineStorageLayout(tempFolder.newFolder("updates"))
        val repo = BaselineDataRepository(::loadEmbedded, layout, InMemoryDataUpdateStateStore(), logger = { _, _ -> })

        val missingRoutes = tempFolder.newFolder("missing-routes")
        copyAssetsWithVersion(missingRoutes, "1.0.1")
        File(missingRoutes, "routes.json").delete()
        try {
            repo.loadFrom(missingRoutes)
            fail("Expected missing file to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("routes.json"))
        }

        val badChecksum = tempFolder.newFolder("bad-checksum")
        copyAssetsWithVersion(badChecksum, "1.0.1")
        File(badChecksum, "stops.json").appendText(" ")
        try {
            repo.loadFrom(badChecksum)
            fail("Expected checksum mismatch to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("checksum"))
        }

        val badManifestJson = tempFolder.newFolder("bad-manifest")
        copyAssetsWithVersion(badManifestJson, "1.0.1")
        File(badManifestJson, "manifest.json").writeText("{bad")
        try {
            repo.loadFrom(badManifestJson)
            fail("Expected malformed JSON to be rejected")
        } catch (_: kotlinx.serialization.SerializationException) {
            // Expected
        }
    }

    @Test
    fun activateRemoteCopiesFilesPersistsStateAndRemovesOldReleases() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val oldDir = layout.releaseDir("1.0.1-100").apply { mkdirs(); File(this, "stale.txt").writeText("old") }
        val stagedDir = copyAssetsWithVersion(tempFolder.newFolder("staged"), "1.0.2")
        val validated = BaselineDataParser.loadFromDirectory(stagedDir)
        val store = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(::loadEmbedded, layout, store, logger = { _, _ -> })

        val newSource = repo.activateRemote(
            version = "1.0.2",
            validatedDir = stagedDir,
            validatedData = validated,
            appliedAtEpochMillis = 2_000L,
            packageSha256 = "c".repeat(64)
        )

        assertEquals("1.0.2", newSource.version)
        assertEquals("1.0.2", repo.loadBaseline().manifest.version)
        assertEquals(newSource, repo.activeSource())
        assertEquals("1.0.2", store.read().activeVersion)
        assertFalse(oldDir.exists())
        assertTrue(layout.releaseDir("1.0.2-2000").isDirectory)
        val activeManifestVersion = Json.parseToJsonElement(
            File(layout.releaseDir("1.0.2-2000"), "manifest.json").readText()
        ).jsonObject["version"]!!.jsonPrimitive.content
        assertEquals("1.0.2", activeManifestVersion)
    }
}

class InMemoryDataUpdateStateStore(
    initial: DataUpdatePersistedState = DataUpdatePersistedState()
) : DataUpdateStateStore {
    private var state = initial

    override suspend fun read(): DataUpdatePersistedState = state

    override suspend fun recordLastChecked(timestampMillis: Long) {
        state = state.copy(lastCheckedAtEpochMillis = timestampMillis)
    }

    override suspend fun saveActiveRemote(
        version: String,
        dirName: String,
        appliedAtEpochMillis: Long,
        packageSha256: String
    ) {
        state = state.copy(
            activeVersion = version,
            activeDirName = dirName,
            appliedAtEpochMillis = appliedAtEpochMillis,
            packageSha256 = packageSha256
        )
    }

    override suspend fun clearActiveRemote() {
        state = state.copy(
            activeVersion = null,
            activeDirName = null,
            appliedAtEpochMillis = null,
            packageSha256 = null
        )
    }
}
