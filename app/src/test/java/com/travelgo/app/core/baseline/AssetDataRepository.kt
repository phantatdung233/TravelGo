package com.travelgo.app.core.baseline

import com.travelgo.app.core.domain.DataRepository
import com.travelgo.app.core.model.BaselineData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AssetDataRepository(
    private val readAsset: (String) -> ByteArray
) : DataRepository {
    private val mutex = Mutex()
    private var cached: BaselineData? = null

    override suspend fun loadBaseline(): BaselineData = mutex.withLock {
        cached ?: withContext(Dispatchers.IO) {
            BaselineDataParser.parse(readAsset).also { cached = it }
        }
    }
}
