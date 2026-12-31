package com.travelgo.app.core.domain

import com.travelgo.app.core.model.ActiveDataSource
import com.travelgo.app.core.model.BaselineData

interface DataRepository {
    suspend fun loadBaseline(): BaselineData
    suspend fun activeSource(): ActiveDataSource = ActiveDataSource.NotSynced
    suspend fun hasLocalRelease(): Boolean = true
}
