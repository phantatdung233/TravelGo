package com.example.travelgo.domain

import com.example.travelgo.domain.model.BaselineData

interface DataRepository {
    suspend fun loadBaseline(): BaselineData
    suspend fun activeSource(): ActiveDataSource = ActiveDataSource.Embedded
}
