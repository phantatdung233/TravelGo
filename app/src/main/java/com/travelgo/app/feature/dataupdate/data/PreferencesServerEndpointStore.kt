package com.travelgo.app.feature.dataupdate.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.travelgo.app.BuildConfig
import com.travelgo.app.core.domain.ServerEndpointStore
import com.travelgo.app.core.model.normalizeServerBaseUrl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.serverEndpointPreferences: DataStore<Preferences> by preferencesDataStore("server_endpoint")

class PreferencesServerEndpointStore(
    private val dataStore: DataStore<Preferences>,
    private val defaultUrl: String = BuildConfig.API_BASE_URL,
    private val allowOverride: Boolean = BuildConfig.DEBUG
) : ServerEndpointStore {

    constructor(context: Context) : this(
        dataStore = context.applicationContext.serverEndpointPreferences
    )

    private val normalizedDefaultUrl: String = defaultUrl.trim().trimEnd('/')

    override fun defaultBaseUrl(): String = normalizedDefaultUrl

    override fun observeBaseUrl(): Flow<String> {
        if (!allowOverride) {
            return flowOf(normalizedDefaultUrl)
        }
        return dataStore.data
            .catch { error ->
                if (error is IOException) {
                    Log.w(TAG, "Không đọc được địa chỉ máy chủ từ DataStore", error)
                    emit(emptyPreferences())
                } else {
                    throw error
                }
            }
            .map { prefs ->
                val override = prefs[KEY_OVERRIDE_BASE_URL]
                override?.let { normalizeServerBaseUrl(it, allowCleartext = true) }
                    ?: normalizedDefaultUrl
            }
    }

    override suspend fun readBaseUrl(): String = observeBaseUrl().first()

    override suspend fun saveOverrideBaseUrl(url: String?) {
        if (!allowOverride) return
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            dataStore.edit { prefs ->
                prefs.remove(KEY_OVERRIDE_BASE_URL)
            }
            return
        }
        val normalized = normalizeServerBaseUrl(trimmed, allowCleartext = true)
            ?: throw IllegalArgumentException(
                "Địa chỉ máy chủ không hợp lệ (cần bắt đầu bằng http:// hoặc https://)"
            )
        dataStore.edit { prefs ->
            prefs[KEY_OVERRIDE_BASE_URL] = normalized
        }
    }

    private companion object {
        const val TAG = "ServerEndpointStore"
        val KEY_OVERRIDE_BASE_URL = stringPreferencesKey("override_base_url")
    }
}
