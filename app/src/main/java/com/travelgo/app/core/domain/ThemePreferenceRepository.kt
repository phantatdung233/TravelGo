package com.travelgo.app.core.domain

import com.travelgo.app.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface ThemePreferenceRepository {
    fun readCachedThemeMode(): ThemeMode = ThemeMode.SYSTEM
    fun observeThemeMode(): Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
}
