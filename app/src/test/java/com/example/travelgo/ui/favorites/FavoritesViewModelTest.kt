package com.example.travelgo.ui.favorites

import android.os.Looper
import com.example.travelgo.domain.FavoritePlace
import com.example.travelgo.domain.FavoritesRepository
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.WORK_LABEL
import com.example.travelgo.domain.assignReservedLabel as applyReservedLabel
import com.example.travelgo.domain.normalizeFavoriteGroup
import com.example.travelgo.domain.normalizeFavoriteLabel
import com.example.travelgo.domain.resolveFavoriteName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class FakeFavoritesRepository(
    initial: List<FavoritePlace> = emptyList(),
    var failObserve: Boolean = false
) : FavoritesRepository {
    private val items = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L

    override fun observeAll(): Flow<List<FavoritePlace>> =
        if (failObserve) flow { error("DB failure") } else items

    override suspend fun getAll(): List<FavoritePlace> = items.value

    override suspend fun getById(id: Long): FavoritePlace? = items.value.firstOrNull { it.id == id }

    override suspend fun save(
        name: String,
        defaultName: String,
        label: String?,
        group: String?,
        lat: Double,
        lng: Double
    ): Long {
        val id = nextId++
        val normalizedLabel = normalizeFavoriteLabel(label)
        val created = FavoritePlace(
            id = id,
            name = resolveFavoriteName(name, defaultName, lat, lng),
            label = null,
            group = normalizeFavoriteGroup(group),
            lat = lat,
            lng = lng,
            createdAt = id
        )
        val appended = items.value + created
        items.value = applyReservedLabel(appended, id, normalizedLabel)
        return id
    }

    override suspend fun update(place: FavoritePlace) {
        val normalized = place.copy(
            label = normalizeFavoriteLabel(place.label),
            group = normalizeFavoriteGroup(place.group)
        )
        val replaced = items.value.map { if (it.id == normalized.id) normalized.copy(label = it.label) else it }
        items.value = applyReservedLabel(replaced, normalized.id, normalized.label)
    }

    override suspend fun assignReservedLabel(placeId: Long, label: String?) {
        items.value = applyReservedLabel(items.value, placeId, label)
    }

    override suspend fun delete(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritesViewModelTest {
    @Test
    fun emitsEmptyThenSuccessAndGroupsCorrectly() {
        val repo = FakeFavoritesRepository()
        val model = FavoritesViewModel(repo)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(FavoritesUiState.Empty, model.state.value.status)

        model.saveFavorite("Công ty", "Công ty", WORK_LABEL, null, 10.8, 106.7)
        model.saveFavorite("Nhà riêng", "Nhà riêng", "nhà", null, 10.7, 106.6)
        shadowOf(Looper.getMainLooper()).idle()

        val status = model.state.value.status as FavoritesUiState.Success
        assertEquals(listOf(HOME_LABEL, WORK_LABEL), status.groups.map { it.title })
    }

    @Test
    fun asksConfirmationBeforeReassigningReservedLabel() {
        val repo = FakeFavoritesRepository(
            listOf(
                FavoritePlace(1, "Nhà cũ", HOME_LABEL, null, 10.7, 106.6, 1),
                FavoritePlace(2, "Căn hộ mới", null, null, 10.8, 106.7, 2)
            )
        )
        val model = FavoritesViewModel(repo)
        shadowOf(Looper.getMainLooper()).idle()

        model.assignLabel(2L, "nhà")
        val conflict = model.state.value.pendingConflict
        assertNotNull(conflict)
        assertEquals(HOME_LABEL, conflict!!.label)
        assertEquals("Nhà cũ", conflict.existingPlaceName)
        assertEquals("Căn hộ mới", conflict.newPlaceName)

        // Huỷ -> giữ nguyên nhãn cũ
        model.dismissPendingConflict()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(model.state.value.pendingConflict)
        assertEquals(HOME_LABEL, model.state.value.places.first { it.id == 1L }.label)

        // Xác nhận -> chuyển nhãn sang bản ghi mới, không tạo bản ghi mới
        model.assignLabel(2L, HOME_LABEL)
        model.confirmPendingConflict()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, model.state.value.places.size)
        assertNull(model.state.value.places.first { it.id == 1L }.label)
        assertEquals(HOME_LABEL, model.state.value.places.first { it.id == 2L }.label)
    }

    @Test
    fun moveToGroupKeepsExistingLabelAndRetryRecoversFromError() {
        val repo = FakeFavoritesRepository(failObserve = true)
        val model = FavoritesViewModel(repo)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(model.state.value.status is FavoritesUiState.Error)

        repo.failObserve = false
        model.retry()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(FavoritesUiState.Empty, model.state.value.status)

        model.saveFavorite("Quán", "Quán", "Cà phê", null, 10.7, 106.7)
        shadowOf(Looper.getMainLooper()).idle()
        val item = model.state.value.places.single()
        model.moveToGroup(item, "Gặp bạn")
        shadowOf(Looper.getMainLooper()).idle()

        val updated = model.state.value.places.single()
        assertEquals("Cà phê", updated.label)
        assertEquals("Gặp bạn", updated.group)
    }
}
