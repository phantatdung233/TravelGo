package com.travelgo.app.feature.history.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.SearchHistoryRepository
import com.travelgo.app.core.model.PlacePoint
import com.travelgo.app.core.model.SearchHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SearchHistoryViewModelTest {

    private class FakeSearchHistoryRepository(
        initial: List<SearchHistoryEntry> = emptyList(),
        var failObserve: Boolean = false
    ) : SearchHistoryRepository {
        private val items = MutableStateFlow(initial)
        private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

        override fun observeRecent(): Flow<List<SearchHistoryEntry>> =
            if (failObserve) flow { error("history failure") } else items

        override suspend fun record(origin: PlacePoint, destination: PlacePoint) {
            val entry = SearchHistoryEntry(
                id = nextId++,
                originName = origin.name,
                originLat = origin.lat,
                originLng = origin.lng,
                destinationName = destination.name,
                destinationLat = destination.lat,
                destinationLng = destination.lng,
                searchedAtMillis = nextId * 1000L
            )
            items.value = listOf(entry) + items.value
        }

        override suspend fun delete(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }

        override suspend fun clearAll() {
            items.value = emptyList()
        }
    }

    @Test
    fun handlesErrorRetrySuccessDeleteAndClearAll() {
        val sample = SearchHistoryEntry(
            id = 1L,
            originName = "Chợ Bến Thành",
            originLat = 10.772,
            originLng = 106.698,
            destinationName = "Suối Tiên",
            destinationLat = 10.866,
            destinationLng = 106.803,
            searchedAtMillis = 1_767_000_000_000L
        )
        val repo = FakeSearchHistoryRepository(initial = listOf(sample), failObserve = true)
        val model = SearchHistoryViewModel(repo)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model.state.value is SearchHistoryUiState.Error)

        repo.failObserve = false
        model.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchHistoryUiState.Success(listOf(sample)), model.state.value)

        model.delete(1L)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchHistoryUiState.Empty, model.state.value)

        val repo2 = FakeSearchHistoryRepository(initial = listOf(sample))
        val model2 = SearchHistoryViewModel(repo2)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model2.state.value is SearchHistoryUiState.Success)
        model2.clearAll()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(SearchHistoryUiState.Empty, model2.state.value)
    }
}
