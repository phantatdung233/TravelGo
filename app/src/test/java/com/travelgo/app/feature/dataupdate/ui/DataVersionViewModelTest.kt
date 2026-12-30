package com.travelgo.app.feature.dataupdate.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdateStateStore
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdatePersistedState
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.feature.dataupdate.data.InMemoryServerEndpointStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DataVersionViewModelTest {
    private val manifest = DatasetManifest(
        version = "1.0.0",
        releasedAt = "2026-11-29",
        sizeBytes = 0,
        files = emptyMap(),
        counts = DatasetCounts(118, 236, 4279, 9888)
    )
    private val sampleRoute = Route(
        id = 1,
        routeNo = "01",
        name = "Test",
        type = "Phổ thông - Có trợ giá",
        operator = "Test",
        fareVnd = 6000,
        headway = Headway(10, 15),
        operatingHours = OperatingHours(300, 1200),
        timeOfTrip = "30",
        totalTrip = "50",
        timetableIn = "",
        timetableOut = "",
        directionIds = emptyList()
    )

    private val noOpUpdater = object : DataUpdater {
        override suspend fun checkAndApply(manual: Boolean): DataUpdateResult =
            DataUpdateResult.Throttled
    }

    private val emptyStateStore = object : DataUpdateStateStore {
        override suspend fun read(): DataUpdatePersistedState = DataUpdatePersistedState()
        override suspend fun recordLastChecked(timestampMillis: Long) = Unit
        override suspend fun saveActiveRemote(
            version: String,
            dirName: String,
            appliedAtEpochMillis: Long,
            packageSha256: String
        ) = Unit
        override suspend fun clearActiveRemote() = Unit
    }

    private fun createModel(
        repository: DataRepository,
        updater: DataUpdater = noOpUpdater,
        stateStore: DataUpdateStateStore = emptyStateStore,
        endpointStore: ServerEndpointStore = InMemoryServerEndpointStore(),
        isDebugBuild: Boolean = true
    ) = DataVersionViewModel(repository, updater, stateStore, endpointStore, isDebugBuild)

    @Test
    fun loadingThenEmpty() {
        val response = CompletableDeferred<BaselineData>()
        val model = createModel(object : DataRepository {
            override suspend fun loadBaseline() = response.await()
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Loading, model.state.value)
        response.complete(BaselineData(manifest, emptyList(), emptyList(), emptyList()))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Empty, model.state.value)
    }

    @Test
    fun errorCanBeRetriedSuccessfully() {
        var failed = true
        val model = createModel(object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (failed) error("Missing file")
                return BaselineData(manifest, emptyList(), emptyList(), listOf(sampleRoute))
            }
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Error, model.state.value)
        failed = false
        model.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Success(manifest), model.state.value)
    }

    @Test
    fun manualCheckHandlesUpdatedUpToDateErrorAndCancel() {
        val updatedManifest = manifest.copy(version = "1.0.1", sizeBytes = 1234L)
        val remoteSource = ActiveDataSource.Remote("1.0.1", 1_765_843_200_000L, "a".repeat(64))
        var nextResult: CompletableDeferred<DataUpdateResult> = CompletableDeferred()
        val model = createModel(
            repository = object : DataRepository {
                override suspend fun loadBaseline() =
                    BaselineData(manifest, emptyList(), emptyList(), listOf(sampleRoute))
            },
            updater = object : DataUpdater {
                override suspend fun checkAndApply(manual: Boolean): DataUpdateResult {
                    assertTrue(manual)
                    return nextResult.await()
                }
            }
        )
        shadowOf(Looper.getMainLooper()).idle()

        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            UpdateCheckStatus.Checking,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )
        assertTrue(model.state.value.toSummary().checking)
        nextResult.complete(DataUpdateResult.UpToDate("1.0.0"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            UpdateCheckStatus.UpToDate,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )
        model.dismissUpdateFeedback()
        assertEquals(
            UpdateCheckStatus.Idle,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )

        nextResult = CompletableDeferred()
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        nextResult.complete(DataUpdateResult.Failed(DataUpdateFailureReason.CHECKSUM_MISMATCH, "mismatch"))
        shadowOf(Looper.getMainLooper()).idle()
        val afterError = model.state.value as DataVersionUiState.Success
        assertEquals("1.0.0", afterError.manifest.version)
        assertEquals(ActiveDataSource.NotSynced, afterError.source)
        assertEquals(UpdateCheckStatus.Error(DataUpdateFailureReason.CHECKSUM_MISMATCH), afterError.updateStatus)
        assertNotNull(afterError.toSummary().errorMessage)

        nextResult = CompletableDeferred()
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        model.cancelUpdateCheck()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            UpdateCheckStatus.Idle,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )

        nextResult = CompletableDeferred()
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        nextResult.complete(DataUpdateResult.Updated(updatedManifest, remoteSource))
        shadowOf(Looper.getMainLooper()).idle()
        val afterUpdate = model.state.value as DataVersionUiState.Success
        assertEquals("1.0.1", afterUpdate.manifest.version)
        assertEquals(remoteSource, afterUpdate.source)
        assertEquals("a".repeat(12), afterUpdate.shortSha256)
        assertEquals(UpdateCheckStatus.Updated("1.0.1"), afterUpdate.updateStatus)

        val summary = afterUpdate.toSummary()
        assertEquals("1.0.1", summary.version)
        assertFalse(summary.checking)
        assertNull(summary.errorMessage)
        assertEquals("118 tuyến, 4.279 trạm", summary.datasetSummary)
    }

    @Test
    fun updatesValidatesAndResetsDebugServerEndpoint() {
        val endpointStore = InMemoryServerEndpointStore("http://10.0.2.2:3001")
        val model = createModel(
            repository = object : DataRepository {
                override suspend fun loadBaseline() =
                    BaselineData(manifest, emptyList(), emptyList(), listOf(sampleRoute))
            },
            endpointStore = endpointStore
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("http://10.0.2.2:3001", model.serverEndpointState.value.currentBaseUrl)

        model.updateServerUrl("not-a-valid-url")
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(model.serverEndpointState.value.errorMessage)
        assertEquals("http://10.0.2.2:3001", model.serverEndpointState.value.currentBaseUrl)

        model.updateServerUrl("http://192.168.1.99:3001/")
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(model.serverEndpointState.value.errorMessage)
        assertEquals("http://192.168.1.99:3001", model.serverEndpointState.value.currentBaseUrl)
        assertNotNull(model.serverEndpointState.value.savedMessage)

        model.resetServerUrl()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("http://10.0.2.2:3001", model.serverEndpointState.value.currentBaseUrl)
    }

    @Test
    fun toSummaryMapsLoadingEmptyAndErrorStates() {
        val loading = DataVersionUiState.Loading.toSummary()
        assertNull(loading.version)
        assertEquals("Chưa đồng bộ", loading.sourceLabel)
        assertEquals("Đang tải dữ liệu nền...", loading.datasetSummary)

        val empty = DataVersionUiState.Empty.toSummary()
        assertNull(empty.version)
        assertEquals("Chưa có dữ liệu nền", empty.datasetSummary)

        val error = DataVersionUiState.Error.toSummary()
        assertNull(error.version)
        assertNotNull(error.errorMessage)
    }

    @Test
    fun refreshAndUpToDateReloadRepositoryAfterBackgroundSync() {
        val v100Manifest = manifest.copy(version = "1.0.0")
        val v101Manifest = manifest.copy(version = "1.0.1")
        val v100Source = ActiveDataSource.Remote("1.0.0", 1_765_843_200_000L, "1".repeat(64))
        val v101Source = ActiveDataSource.Remote("1.0.1", 1_765_929_600_000L, "2".repeat(64))

        var activeManifest = v100Manifest
        var activeSource: ActiveDataSource = v100Source
        val repo = object : DataRepository {
            override suspend fun loadBaseline() =
                BaselineData(activeManifest, emptyList(), emptyList(), listOf(sampleRoute))

            override suspend fun activeSource(): ActiveDataSource = activeSource
        }

        // Case 1: refresh() picks up background update 1.0.0 -> 1.0.1
        val modelForRefresh = createModel(repository = repo)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("1.0.0", (modelForRefresh.state.value as DataVersionUiState.Success).manifest.version)

        activeManifest = v101Manifest
        activeSource = v101Source
        modelForRefresh.refresh()
        shadowOf(Looper.getMainLooper()).idle()
        val afterRefresh = modelForRefresh.state.value as DataVersionUiState.Success
        assertEquals("1.0.1", afterRefresh.manifest.version)
        assertEquals(v101Source, afterRefresh.source)
        assertEquals("2".repeat(12), afterRefresh.shortSha256)

        // Case 2: checkForUpdates() receiving UpToDate("1.0.1") also refreshes stale 1.0.0 UI state
        activeManifest = v100Manifest
        activeSource = v100Source
        val modelForCheck = createModel(
            repository = repo,
            updater = object : DataUpdater {
                override suspend fun checkAndApply(manual: Boolean): DataUpdateResult =
                    DataUpdateResult.UpToDate("1.0.1")
            }
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("1.0.0", (modelForCheck.state.value as DataVersionUiState.Success).manifest.version)

        activeManifest = v101Manifest
        activeSource = v101Source
        modelForCheck.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        val afterCheck = modelForCheck.state.value as DataVersionUiState.Success
        assertEquals("1.0.1", afterCheck.manifest.version)
        assertEquals(v101Source, afterCheck.source)
        assertEquals(UpdateCheckStatus.UpToDate, afterCheck.updateStatus)
    }

    @Test
    fun ignoresServerUrlMutationInReleaseAndHandlesIoExceptionSafely() {
        val repo = object : DataRepository {
            override suspend fun loadBaseline() =
                BaselineData(manifest, emptyList(), emptyList(), listOf(sampleRoute))
        }

        // Release build does not save or emit savedMessage
        val releaseModel = createModel(
            repository = repo,
            endpointStore = InMemoryServerEndpointStore("https://api.travelgo.app"),
            isDebugBuild = false
        )
        shadowOf(Looper.getMainLooper()).idle()
        releaseModel.updateServerUrl("http://192.168.1.99:3001")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("https://api.travelgo.app", releaseModel.serverEndpointState.value.currentBaseUrl)
        assertNull(releaseModel.serverEndpointState.value.savedMessage)

        // Debug build handles IOException from DataStore cleanly
        val failingStore = object : ServerEndpointStore {
            override fun observeBaseUrl(): Flow<String> = flowOf("http://10.0.2.2:3001")
            override suspend fun readBaseUrl(): String = "http://10.0.2.2:3001"
            override suspend fun saveOverrideBaseUrl(url: String?) {
                throw IOException("Disk full")
            }
            override fun defaultBaseUrl(): String = "http://10.0.2.2:3001"
        }
        val debugModel = createModel(
            repository = repo,
            endpointStore = failingStore,
            isDebugBuild = true
        )
        shadowOf(Looper.getMainLooper()).idle()

        debugModel.updateServerUrl("http://192.168.1.50:3001")
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(debugModel.serverEndpointState.value.errorMessage)
        assertNull(debugModel.serverEndpointState.value.savedMessage)

        debugModel.resetServerUrl()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(debugModel.serverEndpointState.value.errorMessage)
        assertNull(debugModel.serverEndpointState.value.savedMessage)
    }
}
