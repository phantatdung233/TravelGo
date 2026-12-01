package com.example.travelgo.ui.more

import android.os.Looper
import com.example.travelgo.domain.DataRepository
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
        val route = Route(1, "01", "Test", "", RouteGroup.REGULAR, "", FareStatus.FareMissing,
            null, OperatingHours.RawText(""), "", "", "", "", emptyList())
        val model = DataVersionViewModel(object : DataRepository {
            override suspend fun loadBaseline(): BaselineData {
                if (failed) error("Missing file")
                return BaselineData(manifest, emptyList(), emptyList(), listOf(route))
            }
        })
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Error, model.state.value)
        failed = false
        model.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(DataVersionUiState.Success(manifest), model.state.value)
    }
}
