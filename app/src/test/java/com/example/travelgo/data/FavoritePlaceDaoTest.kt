package com.example.travelgo.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.travelgo.data.local.TravelGoDatabase
import com.example.travelgo.data.local.favorites.FavoritePlaceDao
import com.example.travelgo.data.local.favorites.FavoritePlaceEntity
import com.example.travelgo.data.local.favorites.RoomFavoritesRepository
import com.example.travelgo.domain.HOME_LABEL
import com.example.travelgo.domain.WORK_LABEL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FavoritePlaceDaoTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: FavoritePlaceDao
    private lateinit var repository: RoomFavoritesRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.favoritePlaceDao()
        var time = 1000L
        repository = RoomFavoritesRepository(dao, clock = { time++ })
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertUpdateDeleteAndObserveWork() = runBlocking {
        val id = dao.insertWithReservedLabel(
            FavoritePlaceEntity(
                name = "Bến Thành",
                label = "nhà",
                group = null,
                lat = 10.7721,
                lng = 106.6983,
                createdAt = 100L
            )
        )

        val inserted = dao.getById(id)!!
        assertEquals(HOME_LABEL, inserted.label)
        assertEquals(1, dao.observeAll().first().size)

        dao.updateWithReservedLabel(inserted.copy(name = "Chợ Bến Thành", group = "Quận 1"))
        val updated = dao.getById(id)!!
        assertEquals("Chợ Bến Thành", updated.name)
        assertEquals("Quận 1", updated.group)

        dao.deleteById(id)
        assertNull(dao.getById(id))
        assertEquals(0, dao.observeAll().first().size)
    }

    @Test
    fun assignReservedLabelTransfersInTransactionWithoutDuplicates() = runBlocking {
        val firstId = dao.insertWithReservedLabel(
            FavoritePlaceEntity(0, "Nhà A", HOME_LABEL, null, 10.7, 106.7, 1L)
        )
        val secondId = dao.insertWithReservedLabel(
            FavoritePlaceEntity(0, "Nhà B", null, null, 10.8, 106.8, 2L)
        )

        dao.assignReservedLabel(secondId, "nhà")

        val all = dao.getAll()
        assertEquals(2, all.size)
        assertNull(all.first { it.id == firstId }.label)
        assertEquals(HOME_LABEL, all.first { it.id == secondId }.label)
    }

    @Test
    fun repositoryNormalizesNameLabelAndAllowsDuplicates() = runBlocking {
        val firstId = repository.save(
            name = "   ",
            defaultName = "Quán quen",
            label = "Cà phê",
            group = null,
            lat = 10.77,
            lng = 106.69
        )
        val secondId = repository.save(
            name = "Quán quen",
            defaultName = "Quán quen",
            label = "Cà phê",
            group = null,
            lat = 10.78,
            lng = 106.70
        )

        val homeId = repository.save(
            name = "Phòng trọ",
            defaultName = "Phòng trọ",
            label = "nhà",
            group = null,
            lat = 10.79,
            lng = 106.71
        )
        val workId = repository.save(
            name = "Văn phòng",
            defaultName = "Văn phòng",
            label = "nơi làm việc",
            group = null,
            lat = 10.80,
            lng = 106.72
        )

        val places = repository.getAll()
        assertEquals(4, places.size)
        assertEquals("Quán quen", places.first { it.id == firstId }.name)
        assertEquals("Cà phê", places.first { it.id == secondId }.label)
        assertEquals(HOME_LABEL, places.first { it.id == homeId }.label)
        assertEquals(WORK_LABEL, places.first { it.id == workId }.label)
    }

    @Test
    fun insertWithReservedLabelClearsOldHolder() = runBlocking {
        val oldId = repository.save("Nhà cũ", "Nhà cũ", HOME_LABEL, null, 10.7, 106.7)
        val newId = repository.save("Nhà mới", "Nhà mới", "NHÀ", null, 10.8, 106.8)

        val all = repository.getAll()
        assertEquals(2, all.size)
        assertNull(all.first { it.id == oldId }.label)
        assertEquals(HOME_LABEL, all.first { it.id == newId }.label)
    }
}
