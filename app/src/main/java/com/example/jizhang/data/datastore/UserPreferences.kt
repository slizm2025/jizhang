package com.example.jizhang.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

class UserPreferences(private val context: Context) {
    companion object {
        val KEY_CURRENT_LEDGER_ID = longPreferencesKey("current_ledger_id")
        val KEY_LAST_BACKUP_TIME = longPreferencesKey("last_backup_time")
    }

    val currentLedgerId: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[KEY_CURRENT_LEDGER_ID]
    }

    val lastBackupTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_BACKUP_TIME] ?: 0L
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
}
