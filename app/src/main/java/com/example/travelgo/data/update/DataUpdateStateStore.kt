package com.example.travelgo.data.update

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.io.IOException

private val Context.dataUpdatePreferences: DataStore<Preferences> by preferencesDataStore("data_update")

data class DataUpdatePersistedState(
    val activeVersion: String? = null,
    val activeDirName: String? = null,
    val appliedAtEpochMillis: Long? = null,
    val packageSha256: String? = null,
    val lastCheckedAtEpochMillis: Long? = null
)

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

class PreferencesDataUpdateStateStore(
    private val dataStore: DataStore<Preferences>
) : DataUpdateStateStore {
    constructor(context: Context) : this(context.applicationContext.dataUpdatePreferences)

    override suspend fun read(): DataUpdatePersistedState {
        return try {
            val prefs = dataStore.data.first()
            DataUpdatePersistedState(
                activeVersion = prefs[KEY_ACTIVE_VERSION],
                activeDirName = prefs[KEY_ACTIVE_DIR_NAME],
                appliedAtEpochMillis = prefs[KEY_APPLIED_AT],
                packageSha256 = prefs[KEY_PACKAGE_SHA256],
                lastCheckedAtEpochMillis = prefs[KEY_LAST_CHECKED]
            )
        } catch (error: IOException) {
            Log.w(TAG, "Không đọc được trạng thái cập nhật dữ liệu từ DataStore", error)
            DataUpdatePersistedState()
        }
    }

    override suspend fun recordLastChecked(timestampMillis: Long) {
        try {
            dataStore.edit { prefs ->
                prefs[KEY_LAST_CHECKED] = timestampMillis
            }
        } catch (error: IOException) {
            Log.w(TAG, "Không lưu được mốc thời gian kiểm tra cập nhật", error)
        }
    }

    override suspend fun saveActiveRemote(
        version: String,
        dirName: String,
        appliedAtEpochMillis: Long,
        packageSha256: String
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_VERSION] = version
            prefs[KEY_ACTIVE_DIR_NAME] = dirName
            prefs[KEY_APPLIED_AT] = appliedAtEpochMillis
            prefs[KEY_PACKAGE_SHA256] = packageSha256
        }
    }

    override suspend fun clearActiveRemote() {
        try {
            dataStore.edit { prefs ->
                prefs.remove(KEY_ACTIVE_VERSION)
                prefs.remove(KEY_ACTIVE_DIR_NAME)
                prefs.remove(KEY_APPLIED_AT)
                prefs.remove(KEY_PACKAGE_SHA256)
            }
        } catch (error: IOException) {
            Log.w(TAG, "Không xoá được trạng thái nguồn dữ liệu từ xa", error)
        }
    }

    private companion object {
        const val TAG = "DataUpdater"
        val KEY_ACTIVE_VERSION = stringPreferencesKey("active_version")
        val KEY_ACTIVE_DIR_NAME = stringPreferencesKey("active_dir_name")
        val KEY_APPLIED_AT = longPreferencesKey("applied_at_epoch_millis")
        val KEY_PACKAGE_SHA256 = stringPreferencesKey("package_sha256")
        val KEY_LAST_CHECKED = longPreferencesKey("last_checked_at_epoch_millis")
    }
}
