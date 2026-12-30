package com.travelgo.app.feature.favorites.data

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.TravelGoDatabase
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.WORK_LABEL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class RoomFavoritesRepositoryTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var favoritesRepository: RoomFavoritesRepository
    private lateinit var favoriteRoutesRepository: RoomFavoriteRoutesRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        var placeTime = 1000L
        var routeTime = 100L
        favoritesRepository = RoomFavoritesRepository(database.favoritePlaceDao(), clock = { placeTime++ })
        favoriteRoutesRepository = RoomFavoriteRoutesRepository(database.favoriteRouteDao(), clock = { routeTime++ })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun repositoryNormalizesNameLabelAndAllowsDuplicates() = runBlocking {
        val firstId = favoritesRepository.save(
            name = "   ",
            defaultName = "Quán quen",
            label = "Cà phê",
            group = null,
            lat = 10.77,
            lng = 106.69
        )
        val secondId = favoritesRepository.save(
            name = "Quán quen",
            defaultName = "Quán quen",
            label = "Cà phê",
            group = null,
            lat = 10.78,
            lng = 106.70
        )

        val homeId = favoritesRepository.save(
            name = "Phòng trọ",
            defaultName = "Phòng trọ",
            label = "nhà",
            group = null,
            lat = 10.79,
            lng = 106.71
        )
        val workId = favoritesRepository.save(
            name = "Văn phòng",
            defaultName = "Văn phòng",
            label = "nơi làm việc",
            group = null,
            lat = 10.80,
            lng = 106.72
        )

        val places = favoritesRepository.getAll()
        assertEquals(4, places.size)
        assertEquals("Quán quen", places.first { it.id == firstId }.name)
        assertEquals("Cà phê", places.first { it.id == secondId }.label)
        assertEquals(HOME_LABEL, places.first { it.id == homeId }.label)
        assertEquals(WORK_LABEL, places.first { it.id == workId }.label)
    }

    @Test
    fun insertWithReservedLabelClearsOldHolder() = runBlocking {
        val oldId = favoritesRepository.save("Nhà cũ", "Nhà cũ", HOME_LABEL, null, 10.7, 106.7)
        val newId = favoritesRepository.save("Nhà mới", "Nhà mới", "NHÀ", null, 10.8, 106.8)

        val all = favoritesRepository.getAll()
        assertEquals(2, all.size)
        assertNull(all.first { it.id == oldId }.label)
        assertEquals(HOME_LABEL, all.first { it.id == newId }.label)
    }

    @Test
    fun updateAssignReservedLabelDeleteAndObserveAll() = runBlocking {
        val firstId = favoritesRepository.save("Nhà A", "Nhà A", HOME_LABEL, null, 10.7, 106.7)
        val secondId = favoritesRepository.save("Nhà B", "Nhà B", null, "Nhóm 1", 10.8, 106.8)

        val loaded = favoritesRepository.getById(secondId)!!
        favoritesRepository.update(loaded.copy(name = "Căn hộ B", group = "  Quận 1  "))
        assertEquals("Căn hộ B", favoritesRepository.getById(secondId)?.name)
        assertEquals("Quận 1", favoritesRepository.getById(secondId)?.group)

        favoritesRepository.assignReservedLabel(secondId, "nhà")
        val afterAssign = favoritesRepository.observeAll().first()
        assertNull(afterAssign.first { it.id == firstId }.label)
        assertEquals(HOME_LABEL, afterAssign.first { it.id == secondId }.label)

        favoritesRepository.delete(firstId)
        assertNull(favoritesRepository.getById(firstId))
        assertEquals(1, favoritesRepository.observeAll().first().size)
    }

    @Test
    fun favoriteRoutesToggleAndObserve() = runBlocking {
        assertTrue(favoriteRoutesRepository.observeSavedRouteIds().first().isEmpty())
        assertTrue(favoriteRoutesRepository.toggle(19))
        assertTrue(favoriteRoutesRepository.isSaved(19))
        assertEquals(setOf(19), favoriteRoutesRepository.observeSavedRouteIds().first())

        assertTrue(favoriteRoutesRepository.toggle(1))
        assertEquals(setOf(1, 19), favoriteRoutesRepository.observeSavedRouteIds().first())

        assertFalse(favoriteRoutesRepository.toggle(19))
        assertFalse(favoriteRoutesRepository.isSaved(19))
        assertEquals(setOf(1), favoriteRoutesRepository.observeSavedRouteIds().first())
    }
}
