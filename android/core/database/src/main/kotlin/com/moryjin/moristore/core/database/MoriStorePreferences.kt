package com.moryjin.moristore.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.model.StoreSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.moriStoreDataStore: DataStore<Preferences> by preferencesDataStore(name = "mori_store_prefs_v1")

class MoriStorePreferences(context: Context) {
    private val dataStore = context.applicationContext.moriStoreDataStore

    val settings: Flow<StoreSettings> = dataStore.data.map { p ->
        StoreSettings(
            themeMode = runCatching {
                MoriThemeMode.valueOf(p[KEY_THEME] ?: MoriThemeMode.DARK.name)
            }.getOrDefault(MoriThemeMode.DARK),
            autoCheckIntervalHours = (p[KEY_CHECK_HOURS] ?: 12).coerceIn(0, 72),
            wifiOnlyDownloads = p[KEY_WIFI_ONLY] ?: false,
            githubToken = p[KEY_GH_TOKEN].orEmpty(),
        )
    }

    suspend fun update(transform: (StoreSettings) -> StoreSettings) {
        dataStore.edit { p ->
            val current = StoreSettings(
                themeMode = runCatching { MoriThemeMode.valueOf(p[KEY_THEME] ?: MoriThemeMode.DARK.name) }
                    .getOrDefault(MoriThemeMode.DARK),
                autoCheckIntervalHours = p[KEY_CHECK_HOURS] ?: 12,
                wifiOnlyDownloads = p[KEY_WIFI_ONLY] ?: false,
                githubToken = p[KEY_GH_TOKEN].orEmpty(),
            )
            val next = transform(current)
            p[KEY_THEME] = next.themeMode.name
            p[KEY_CHECK_HOURS] = next.autoCheckIntervalHours.coerceIn(0, 72)
            p[KEY_WIFI_ONLY] = next.wifiOnlyDownloads
            p[KEY_GH_TOKEN] = next.githubToken.trim()
        }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_CHECK_HOURS = intPreferencesKey("auto_check_hours")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        private val KEY_GH_TOKEN = stringPreferencesKey("github_pat")
    }
}
