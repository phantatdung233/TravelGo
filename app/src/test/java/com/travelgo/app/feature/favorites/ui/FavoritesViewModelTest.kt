package com.travelgo.app.feature.favorites.ui

import android.app.Application
import android.os.Looper
import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.domain.FavoriteRoutesRepository
import com.travelgo.app.core.domain.FavoritesRepository
import com.travelgo.app.core.model.BaselineData
import com.travelgo.app.core.model.DatasetCounts
import com.travelgo.app.core.model.DatasetManifest
import com.travelgo.app.core.model.FavoritePlace
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.Headway
import com.travelgo.app.core.model.OperatingHours
import com.travelgo.app.core.model.Route
import com.travelgo.app.core.model.WORK_LABEL
import com.travelgo.app.core.model.assignReservedLabel as applyReservedLabel
import com.travelgo.app.core.model.normalizeFavoriteGroup
import com.travelgo.app.core.model.normalizeFavoriteLabel
import com.travelgo.app.core.model.resolveFavoriteName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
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
@Config(sdk = [34], application = Application::class)
class FavoritesViewModelTest {
    private val emptyFavRoutesRepo = object : FavoriteRoutesRepository {
        override fun observeSavedRouteIds(): Flow<Set<Int>> = emptyFlow()
        override suspend fun toggle(routeId: Int): Boolean = false
        override suspend fun isSaved(routeId: Int): Boolean = false
    }

    private val emptyDataRepo = object : DataRepository {
        override suspend fun loadBaseline(): BaselineData = BaselineData(
            manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(), DatasetCounts(0, 0, 0, 0)),
            stops = emptyList(),
            directions = emptyList(),
            routes = emptyList()
        )
    }

    private fun createModel(repo: FavoritesRepository) = FavoritesViewModel(
        repository = repo,
        favoriteRoutesRepository = emptyFavRoutesRepo,
        dataRepository = emptyDataRepo
    )

    @Test
    fun emitsEmptyThenSuccessAndGroupsCorrectly() {
        val repo = FakeFavoritesRepository()
        val model = createModel(repo)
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
        val model = createModel(repo)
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
        val model = createModel(repo)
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

    @Test
    fun observesAndTogglesSavedRoutesFromBaseline() {
        val savedIds = MutableStateFlow(setOf(19, 1))
        val favRoutesRepo = object : FavoriteRoutesRepository {
            override fun observeSavedRouteIds(): Flow<Set<Int>> = savedIds
            override suspend fun toggle(routeId: Int): Boolean {
                val next = if (routeId in savedIds.value) savedIds.value - routeId else savedIds.value + routeId
                savedIds.value = next
                return routeId in next
            }
            override suspend fun isSaved(routeId: Int): Boolean = routeId in savedIds.value
        }
        val dataRepo = object : DataRepository {
            override suspend fun loadBaseline(): BaselineData = BaselineData(
                manifest = DatasetManifest("1.0.0", "2026-11-29", 0, emptyMap(), DatasetCounts(2, 0, 0, 0)),
                stops = emptyList(),
                directions = emptyList(),
                routes = listOf(
                    Route(19, "19", "Bến Thành - ĐH Quốc Gia", "Có trợ giá", "Test", 7000, Headway(10, 15), OperatingHours(300, 1260), "60", "100", "", "", emptyList()),
                    Route(1, "01", "Bến Thành - Chợ Lớn", "Có trợ giá", "Test", 5000, Headway(8, 12), OperatingHours(300, 1230), "35", "120", "", "", emptyList())
                )
            )
        }
        val model = FavoritesViewModel(
            repository = FakeFavoritesRepository(),
            favoriteRoutesRepository = favRoutesRepo,
            dataRepository = dataRepo
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("01", "19"), model.state.value.savedRoutes.map { it.routeNo })

        model.toggleSavedRoute(19)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf("01"), model.state.value.savedRoutes.map { it.routeNo })
    }
}
