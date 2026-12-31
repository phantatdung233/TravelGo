package com.travelgo.app.core.domain

import com.travelgo.app.core.model.DataUpdatePersistedState
import com.travelgo.app.core.model.DataUpdateResult

interface DataUpdater {
    suspend fun checkAndApply(manual: Boolean = false): DataUpdateResult
}

interface DataUpdateStateStore {
    suspend fun read(): DataUpdatePersistedState
    suspend fun recordLastChecked(timestampMillis: Long)
    suspend fun saveActiveRemote(
        version: String,
        dirName: String,
        appliedAtEpochMillis: Long,
        packageSha256: String
    )
    suspend fun clearActiveRemote()
}
