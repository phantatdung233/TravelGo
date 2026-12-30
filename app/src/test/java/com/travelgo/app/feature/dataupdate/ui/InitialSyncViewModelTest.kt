package com.travelgo.app.feature.dataupdate.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.DataUpdater
import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.BaselineNotSyncedException
import com.travelgo.app.core.model.DataUpdateFailureReason
import com.travelgo.app.core.model.DataUpdateResult
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.feature.dataupdate.data.InMemoryServerEndpointStore
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class InitialSyncViewModelTest {

    private val manifest = DatasetManifest(
        version = "1.0.0",
        releasedAt = "2026-12-31T00:00:00+07:00",
        sizeBytes = 788146L,
        files = emptyMap(),
        counts = DatasetCounts(118, 236, 4279, 9888)
    )

    @Test
    fun alreadySyncedDeviceBecomesReadyImmediatelyWithoutNetworkSync() {
        var syncCalls = 0
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData =
                BaselineData(manifest, emptyList(), emptyList(), emptyList())
            override suspend fun hasLocalRelease(): Boolean = true
        }
        val updater = object : DataUpdater {
            override suspend fun checkAndApply(manual: Boolean): DataUpdateResult {
                syncCalls++
                return DataUpdateResult.Throttled
            }
        }

        val vm = InitialSyncViewModel(
            dataRepository = repo,
            dataUpdater = updater,
            serverEndpointStore = InMemoryServerEndpointStore(),
            isDebugBuild = true
        )
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(InitialSyncStatus.Ready, vm.state.value.status)
        assertEquals(0, syncCalls)
    }

    @Test
    fun coldStartSyncsAutomaticallyAndTransitionsToReady() {
        val syncDeferred = CompletableDeferred<DataUpdateResult>()
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = throw BaselineNotSyncedException()
            override suspend fun hasLocalRelease(): Boolean = false
        }
        val updater = object : DataUpdater {
            override suspend fun checkAndApply(manual: Boolean): DataUpdateResult {
                assertTrue(manual)
                return syncDeferred.await()
            }
        }

        val vm = InitialSyncViewModel(
            dataRepository = repo,
            dataUpdater = updater,
            serverEndpointStore = InMemoryServerEndpointStore(),
            isDebugBuild = true
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(InitialSyncStatus.Syncing, vm.state.value.status)

        syncDeferred.complete(
            DataUpdateResult.Updated(
                manifest = manifest,
                source = ActiveDataSource.Remote("1.0.0", 1_765_843_200_000L, "a".repeat(64))
            )
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(InitialSyncStatus.Ready, vm.state.value.status)
    }

    @Test
    fun offlineFailureShowsErrorAndRetryRecoversToReady() {
        var attempt = 0
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = throw BaselineNotSyncedException()
            override suspend fun hasLocalRelease(): Boolean = false
        }
        val updater = object : DataUpdater {
            override suspend fun checkAndApply(manual: Boolean): DataUpdateResult {
                attempt++
                return if (attempt == 1) {
                    DataUpdateResult.Failed(
                        DataUpdateFailureReason.NETWORK_OR_TIMEOUT,
                        "offline"
                    )
                } else {
                    DataUpdateResult.Updated(
                        manifest = manifest,
                        source = ActiveDataSource.Remote("1.0.0", 1_765_843_200_000L, "a".repeat(64))
                    )
                }
            }
        }

        val vm = InitialSyncViewModel(
            dataRepository = repo,
            dataUpdater = updater,
            serverEndpointStore = InMemoryServerEndpointStore(),
            isDebugBuild = true
        )
        shadowOf(Looper.getMainLooper()).idle()

        val failed = vm.state.value.status as InitialSyncStatus.Failed
        assertEquals(DataUpdateFailureReason.NETWORK_OR_TIMEOUT, failed.reason)
        assertTrue(failed.message.contains("kết nối"))

        vm.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(InitialSyncStatus.Ready, vm.state.value.status)
        assertEquals(2, attempt)
    }

    @Test
    fun debugServerUrlOverrideValidatesSavesAndRetriesSync() {
        val endpointStore = InMemoryServerEndpointStore("http://10.0.2.2:3001")
        var attempts = 0
        val repo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = throw BaselineNotSyncedException()
            override suspend fun hasLocalRelease(): Boolean = false
        }
        val updater = object : DataUpdater {
            override suspend fun checkAndApply(manual: Boolean): DataUpdateResult {
                attempts++
                return if (endpointStore.readBaseUrl() == "http://192.168.1.42:3001") {
                    DataUpdateResult.Updated(
                        manifest = manifest,
                        source = ActiveDataSource.Remote("1.0.0", 1_765_843_200_000L, "a".repeat(64))
                    )
                } else {
                    DataUpdateResult.Failed(DataUpdateFailureReason.NETWORK_OR_TIMEOUT, "wrong host")
                }
            }
        }

        val vm = InitialSyncViewModel(
            dataRepository = repo,
            dataUpdater = updater,
            serverEndpointStore = endpointStore,
            isDebugBuild = true
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.state.value.status is InitialSyncStatus.Failed)
        assertEquals(1, attempts)

        // Invalid URL shows error without triggering another sync
        vm.updateServerUrl("bad-url")
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(vm.state.value.serverUrlError)
        assertEquals(1, attempts)

        // Valid LAN URL saves override and retries sync -> Ready
        vm.updateServerUrl("http://192.168.1.42:3001/")
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(vm.state.value.serverUrlError)
        assertEquals("http://192.168.1.42:3001", vm.state.value.serverBaseUrl)
        assertEquals(InitialSyncStatus.Ready, vm.state.value.status)
        assertEquals(2, attempts)
    }
}
