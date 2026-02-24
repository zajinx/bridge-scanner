package com.bridge.scanner.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {

    companion object {
        private val KEY_SERVER_IP = stringPreferencesKey("server_ip")
        private val KEY_SERVER_PORT = intPreferencesKey("server_port")
        private val KEY_SUFFIX = stringPreferencesKey("suffix")
        private val KEY_VIBRATE = booleanPreferencesKey("vibrate")
        private val KEY_CAPTURE_PHOTO = booleanPreferencesKey("capture_photo_on_scan")
    }

    val serverIp: Flow<String> = context.dataStore.data.map { it[KEY_SERVER_IP] ?: "" }
    val serverPort: Flow<Int> = context.dataStore.data.map { it[KEY_SERVER_PORT] ?: 7778 }
    val suffix: Flow<String> = context.dataStore.data.map { it[KEY_SUFFIX] ?: "enter" }
    val vibrateOnScan: Flow<Boolean> = context.dataStore.data.map { it[KEY_VIBRATE] ?: true }
    val capturePhotoOnScan: Flow<Boolean> = context.dataStore.data.map { it[KEY_CAPTURE_PHOTO] ?: false }

    suspend fun setServerIp(ip: String) {
        context.dataStore.edit { it[KEY_SERVER_IP] = ip }
    }

    suspend fun setServerPort(port: Int) {
        context.dataStore.edit { it[KEY_SERVER_PORT] = port }
    }

    suspend fun setSuffix(suffix: String) {
        context.dataStore.edit { it[KEY_SUFFIX] = suffix }
    }

    suspend fun setVibrateOnScan(vibrate: Boolean) {
        context.dataStore.edit { it[KEY_VIBRATE] = vibrate }
    }

    suspend fun setCapturePhotoOnScan(capture: Boolean) {
        context.dataStore.edit { it[KEY_CAPTURE_PHOTO] = capture }
    }
}
