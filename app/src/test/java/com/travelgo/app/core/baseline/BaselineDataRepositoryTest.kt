package com.travelgo.app.core.baseline

import com.travelgo.app.acceptance.readTestBaselineResource
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineNotSyncedException
import com.travelgo.app.core.model.DataUpdatePersistedState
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

    private fun copyFixtureWithVersion(targetDir: File, version: String): File {
        targetDir.mkdirs()
        for (name in listOf("stops.json", "directions.json", "routes.json")) {
            File(targetDir, name).writeBytes(readTestBaselineResource(name))
        }
        val manifestText = readTestBaselineResource("manifest.json").decodeToString()
            .replace("\"version\": \"1.0.0\"", "\"version\": \"$version\"")
        File(targetDir, "manifest.json").writeText(manifestText)
        return targetDir
    }

    private fun loadFixture() = BaselineDataParser.parse(::readTestBaselineResource)

    @Test
    fun reportsNotSyncedThrowsOnLoadAndCleansOrphanedPendingWhenNoLocalRelease() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val stalePendingFile = File(layout.pendingDir, "partial.zip").apply {
            parentFile?.mkdirs()
            writeText("partial")
        }
        val store = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(layout, store, fallbackLoader = null, logger = { _, _ -> })

        assertFalse(repo.hasLocalRelease())
        assertEquals(ActiveDataSource.NotSynced, repo.activeSource())
        assertFalse(stalePendingFile.exists())
        assertFalse(layout.pendingDir.exists())

        try {
            repo.loadBaseline()
            fail("Expected BaselineNotSyncedException when no local release is present")
        } catch (_: BaselineNotSyncedException) {
            // Expected in production mode without fallback
        }
    }

    @Test
    fun prefersActivatedRemoteDirectoryOverFallbackLoader() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val releaseDir = layout.releaseDir("1.0.1-1000")
        copyFixtureWithVersion(releaseDir, "1.0.1")
        val store = InMemoryDataUpdateStateStore(
            DataUpdatePersistedState(
                activeVersion = "1.0.1",
                activeDirName = "1.0.1-1000",
                appliedAtEpochMillis = 1_765_843_200_000L,
                packageSha256 = "a".repeat(64)
            )
        )
        val fallbackCalls = AtomicInteger()
        val repo = BaselineDataRepository(
            storageLayout = layout,
            stateStore = store,
            fallbackLoader = {
                fallbackCalls.incrementAndGet()
                loadFixture()
            },
            logger = { _, _ -> }
        )

        assertTrue(repo.hasLocalRelease())
        val data = repo.loadBaseline()
        assertEquals("1.0.1", data.manifest.version)
        assertEquals(0, fallbackCalls.get())
        val source = repo.activeSource() as ActiveDataSource.Remote
        assertEquals("1.0.1", source.version)
        assertEquals(1_765_843_200_000L, source.appliedAtEpochMillis)
        assertEquals("a".repeat(64), source.packageSha256)
    }

    @Test
    fun clearsStateAndThrowsNotSyncedWhenRemoteDirectoryCorruptedOrMissing() = runBlocking {
        val root = tempFolder.newFolder("updates")
        val layout = BaselineStorageLayout(root)
        val brokenDir = layout.releaseDir("1.0.1-broken")
        copyFixtureWithVersion(brokenDir, "1.0.1")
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
        val repo = BaselineDataRepository(
            storageLayout = layout,
            stateStore = store,
            fallbackLoader = null,
            logger = { msg, _ -> logs += msg }
        )

        assertFalse(repo.hasLocalRelease())
        assertEquals(ActiveDataSource.NotSynced, repo.activeSource())
        assertTrue(logs.isNotEmpty())
        assertEquals(null, store.read().activeVersion)

        try {
            repo.loadBaseline()
            fail("Expected BaselineNotSyncedException after corrupted remote state was cleared")
        } catch (_: BaselineNotSyncedException) {
            // Expected
        }
    }

    @Test
    fun loadFromRejectsMissingFileOrChecksumMismatchOrBadJson() {
        val layout = BaselineStorageLayout(tempFolder.newFolder("updates"))
        val repo = BaselineDataRepository(layout, InMemoryDataUpdateStateStore(), fallbackLoader = null, logger = { _, _ -> })

        val missingRoutes = tempFolder.newFolder("missing-routes")
        copyFixtureWithVersion(missingRoutes, "1.0.1")
        File(missingRoutes, "routes.json").delete()
        try {
            repo.loadFrom(missingRoutes)
            fail("Expected missing file to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("routes.json"))
        }

        val badChecksum = tempFolder.newFolder("bad-checksum")
        copyFixtureWithVersion(badChecksum, "1.0.1")
        File(badChecksum, "stops.json").appendText(" ")
        try {
            repo.loadFrom(badChecksum)
            fail("Expected checksum mismatch to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("checksum"))
        }

        val badManifestJson = tempFolder.newFolder("bad-manifest")
        copyFixtureWithVersion(badManifestJson, "1.0.1")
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
        val stagedDir = copyFixtureWithVersion(tempFolder.newFolder("staged"), "1.0.2")
        val validated = BaselineDataParser.loadFromDirectory(stagedDir)
        val store = InMemoryDataUpdateStateStore()
        val repo = BaselineDataRepository(layout, store, fallbackLoader = null, logger = { _, _ -> })

        assertFalse(repo.hasLocalRelease())

        val newSource = repo.activateRemote(
            version = "1.0.2",
            validatedDir = stagedDir,
            validatedData = validated,
            appliedAtEpochMillis = 2_000L,
            packageSha256 = "c".repeat(64)
        )

        assertTrue(repo.hasLocalRelease())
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
