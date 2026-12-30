package com.travelgo.app.core.domain

import kotlinx.coroutines.flow.Flow

interface ServerEndpointStore {
    fun observeBaseUrl(): Flow<String>
    suspend fun readBaseUrl(): String
    suspend fun saveOverrideBaseUrl(url: String?)
    fun defaultBaseUrl(): String
}
