package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(name = "clouddroid_prefs")

class ThemePreferences(private val context: Context) {
    private val darkModeKey = booleanPreferencesKey("dark_mode_enabled")

    val isDarkTheme: Flow<Boolean> = context.applicationContext.themeDataStore.data
        .map { prefs -> prefs[darkModeKey] ?: true }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.applicationContext.themeDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }
}
