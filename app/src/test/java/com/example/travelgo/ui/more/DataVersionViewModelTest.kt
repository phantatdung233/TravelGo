package com.example.travelgo.ui.more

import android.os.Looper
import com.example.travelgo.domain.ActiveDataSource
import com.example.travelgo.domain.DataRepository
import com.example.travelgo.domain.DataUpdateFailureReason
import com.example.travelgo.domain.DataUpdateResult
import com.example.travelgo.domain.DataUpdater
import com.example.travelgo.domain.model.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataVersionViewModelTest {
    private val manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(),
        DatasetCounts(0, 0, 0, 0))
    private val sampleRoute = Route(1, "01", "Test", "Phổ thông - Có trợ giá", "Test", 6000,
        Headway(10, 15), OperatingHours(300, 1200), "30", "50", "", "", emptyList())

    @Test
    fun loadingThenEmpty() {
        val response = CompletableDeferred<BaselineData>()
        val model = DataVersionViewModel(object : DataRepository {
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
        val model = DataVersionViewModel(object : DataRepository {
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
        val model = DataVersionViewModel(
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

        // UpToDate
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            UpdateCheckStatus.Checking,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )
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

        // Error keeps previous manifest & source
        nextResult = CompletableDeferred()
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        nextResult.complete(DataUpdateResult.Failed(DataUpdateFailureReason.CHECKSUM_MISMATCH, "mismatch"))
        shadowOf(Looper.getMainLooper()).idle()
        val afterError = model.state.value as DataVersionUiState.Success
        assertEquals("1.0.0", afterError.manifest.version)
        assertEquals(ActiveDataSource.Embedded, afterError.source)
        assertEquals(UpdateCheckStatus.Error(DataUpdateFailureReason.CHECKSUM_MISMATCH), afterError.updateStatus)

        // Cancel returns to Idle
        nextResult = CompletableDeferred()
        model.checkForUpdates()
        shadowOf(Looper.getMainLooper()).idle()
        model.cancelUpdateCheck()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(
            UpdateCheckStatus.Idle,
            (model.state.value as DataVersionUiState.Success).updateStatus
        )

        // Updated swaps manifest, source, and shortSha256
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
    }
}
