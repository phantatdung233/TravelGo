package com.travelgo.app.feature.settings.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.travelgo.app.core.domain.ThemePreferenceRepository
import com.travelgo.app.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.themePreferences: DataStore<Preferences> by preferencesDataStore("app_preferences")

class PreferencesThemeRepository(
    private val dataStore: DataStore<Preferences>,
    private val cacheContext: Context? = null
) : ThemePreferenceRepository {
    constructor(context: Context) : this(context.applicationContext.themePreferences, context.applicationContext)

    override fun readCachedThemeMode(): ThemeMode {
        val raw = cacheContext
            ?.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            ?.getString(KEY_THEME_CACHE, null)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    override fun observeThemeMode(): Flow<ThemeMode> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                Log.w(TAG, "Không đọc được tuỳ chọn giao diện từ DataStore", error)
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            val raw = prefs[KEY_THEME_MODE]
            val mode = ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
            cacheContext
                ?.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
                ?.edit()
                ?.putString(KEY_THEME_CACHE, mode.name)
                ?.apply()
            mode
        }

    override suspend fun setThemeMode(mode: ThemeMode) {
        cacheContext
            ?.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_THEME_CACHE, mode.name)
            ?.apply()
        try {
            dataStore.edit { prefs ->
                prefs[KEY_THEME_MODE] = mode.name
            }
        } catch (error: IOException) {
            Log.w(TAG, "Không lưu được tuỳ chọn giao diện vào DataStore", error)
        }
    }

    private companion object {
        const val TAG = "ThemePreferences"
        const val CACHE_PREFS = "theme_mode_cache"
        const val KEY_THEME_CACHE = "theme_mode"
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
