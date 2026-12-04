package com.example.jizhang.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.jizhang.data.profile.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

class UserPreferences(private val context: Context) {
    companion object {
        val KEY_CURRENT_LEDGER_ID = longPreferencesKey("current_ledger_id")
        val KEY_LAST_BACKUP_TIME = longPreferencesKey("last_backup_time")
        val KEY_USER_PROFILE_JSON = stringPreferencesKey("user_profile_json")

        private val profileJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    val currentLedgerId: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[KEY_CURRENT_LEDGER_ID]
    }

    val lastBackupTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_BACKUP_TIME] ?: 0L
    }

    val userProfile: Flow<UserProfile> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_USER_PROFILE_JSON]
        if (raw.isNullOrBlank()) {
            UserProfile()
        } else {
            runCatching { profileJson.decodeFromString<UserProfile>(raw) }
                .getOrDefault(UserProfile())
        }
    }

    suspend fun setCurrentLedgerId(id: Long?) {
        context.dataStore.edit { prefs ->
            if (id == null) {
                prefs.remove(KEY_CURRENT_LEDGER_ID)
            } else {
                prefs[KEY_CURRENT_LEDGER_ID] = id
            }
        }
    }

    suspend fun setLastBackupTime(time: Long) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_BACKUP_TIME] = time
        }
    }

    suspend fun saveUserProfile(profile: UserProfile) {
        val serialized = profileJson.encodeToString(profile)
        context.dataStore.edit { prefs ->
            prefs[KEY_USER_PROFILE_JSON] = serialized
        }
    }
}
