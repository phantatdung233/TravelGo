package com.travelgo.app.core.database

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.travelgo.app.core.database.dao.FavoritePlaceDao
import com.travelgo.app.core.database.entity.FavoritePlaceEntity
import com.travelgo.app.core.database.entity.toDomain
import com.travelgo.app.core.model.HOME_LABEL
import com.travelgo.app.core.model.LEGACY_WORK_LABEL
import com.travelgo.app.core.model.WORK_LABEL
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
@Config(sdk = [34], application = Application::class)
class FavoritePlaceDaoTest {
    private lateinit var database: TravelGoDatabase
    private lateinit var dao: FavoritePlaceDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, TravelGoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.favoritePlaceDao()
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
    fun insertWithReservedLabelClearsOldHolderAndNormalizesLegacyWorkLabel() = runBlocking {
        val oldHomeId = dao.insertWithReservedLabel(
            FavoritePlaceEntity(0, "Nhà cũ", HOME_LABEL, null, 10.7, 106.7, 1L)
        )
        val newHomeId = dao.insertWithReservedLabel(
            FavoritePlaceEntity(0, "Nhà mới", "NHÀ", null, 10.8, 106.8, 2L)
        )
        val legacyWorkId = dao.insert(
            FavoritePlaceEntity(0, "Công ty cũ", LEGACY_WORK_LABEL, null, 10.75, 106.68, 3L)
        )
        assertEquals(WORK_LABEL, dao.getById(legacyWorkId)!!.toDomain().label)

        val newWorkId = dao.insertWithReservedLabel(
            FavoritePlaceEntity(0, "Công ty mới", "nơi làm việc", null, 10.76, 106.69, 4L)
        )

        val all = dao.getAll()
        assertEquals(4, all.size)
        assertNull(all.first { it.id == oldHomeId }.label)
        assertEquals(HOME_LABEL, all.first { it.id == newHomeId }.label)
        assertNull(all.first { it.id == legacyWorkId }.label)
        assertEquals(WORK_LABEL, all.first { it.id == newWorkId }.label)
    }
}
