package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.oskhetriDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "oskhetri_preferences",
)

data class AppPreferencesState(
  val sessionToken: String? = null,
  val language: AppLanguage = AppLanguage.EN,
  val darkTheme: Boolean = false,
  val simulateOffline: Boolean = false,
)

class SessionPreferences(private val context: Context) {
  private object Keys {
    val SESSION_TOKEN = stringPreferencesKey("session_token")
    val LANGUAGE = stringPreferencesKey("app_language")
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val SIMULATE_OFFLINE = booleanPreferencesKey("simulate_offline")
  }

  val preferencesFlow: Flow<AppPreferencesState> = context.oskhetriDataStore.data.map { prefs ->
    val langCode = prefs[Keys.LANGUAGE] ?: AppLanguage.EN.code
    AppPreferencesState(
      sessionToken = prefs[Keys.SESSION_TOKEN],
      language = AppLanguage.entries.firstOrNull { it.code == langCode } ?: AppLanguage.EN,
      darkTheme = prefs[Keys.DARK_THEME] ?: false,
      simulateOffline = prefs[Keys.SIMULATE_OFFLINE] ?: false,
    )
  }

  suspend fun saveSessionToken(token: String?) {
    context.oskhetriDataStore.edit { prefs ->
      if (token == null) prefs.remove(Keys.SESSION_TOKEN) else prefs[Keys.SESSION_TOKEN] = token
    }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.oskhetriDataStore.edit { it[Keys.LANGUAGE] = language.code }
  }

  suspend fun setDarkTheme(enabled: Boolean) {
    context.oskhetriDataStore.edit { it[Keys.DARK_THEME] = enabled }
  }

  suspend fun setSimulateOffline(enabled: Boolean) {
    context.oskhetriDataStore.edit { it[Keys.SIMULATE_OFFLINE] = enabled }
  }
}
