package com.example.jizhang.data.datastore

import com.example.jizhang.data.backup.BackupRestore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.jizhang.data.durable.DurableItem
import com.example.jizhang.data.profile.UserProfile
import com.example.jizhang.data.recurring.RecurringBill
import com.example.jizhang.data.sync.LocalSecretCipher
import com.example.jizhang.data.sync.WebDavConfig
import com.example.jizhang.data.sync.WebDavSyncState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

class UserPreferences(private val context: Context) {
    companion object {
        val KEY_CURRENT_LEDGER_ID = longPreferencesKey("current_ledger_id")
        val KEY_LAST_BACKUP_TIME = longPreferencesKey("last_backup_time")
        val KEY_USER_PROFILE_JSON = stringPreferencesKey("user_profile_json")
        val KEY_AUTO_CHECK_UPDATE = booleanPreferencesKey("auto_check_update")
        val KEY_IGNORED_UPDATE_VERSION_CODE = intPreferencesKey("ignored_update_version_code")
        val KEY_LAST_UPDATE_CHECK_TIME = longPreferencesKey("last_update_check_time")
        val KEY_UPDATE_MIRROR_PREFIX = stringPreferencesKey("update_mirror_prefix")
        val KEY_RECURRING_BILLS_JSON = stringPreferencesKey("recurring_bills_json")
        val KEY_DURABLE_ITEMS_JSON = stringPreferencesKey("durable_items_json")
        val KEY_WEBDAV_CONFIG_JSON = stringPreferencesKey("webdav_config_json")
        val KEY_WEBDAV_SYNC_STATE_JSON = stringPreferencesKey("webdav_sync_state_json")
        val KEY_ACCOUNT_MODE_ENABLED = booleanPreferencesKey("account_mode_enabled")
        private val KEY_INCLUDE_ZERO_EXPENSE_MONTHS = booleanPreferencesKey("include_zero_expense_months")
        val KEY_LAST_USED_ACCOUNT_ID = longPreferencesKey("last_used_account_id")

        private val profileJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }

    val currentLedgerId: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[KEY_CURRENT_LEDGER_ID]
    }.distinctUntilChanged()

    val includeZeroExpenseMonths: Flow<Boolean> = context.dataStore.data.map { it[KEY_INCLUDE_ZERO_EXPENSE_MONTHS] ?: false }

    suspend fun setIncludeZeroExpenseMonths(include: Boolean) {
        context.dataStore.edit { it[KEY_INCLUDE_ZERO_EXPENSE_MONTHS] = include }
    }

    val accountModeEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_ACCOUNT_MODE_ENABLED] ?: false
    }.distinctUntilChanged()

    val lastUsedAccountId: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_USED_ACCOUNT_ID]
    }.distinctUntilChanged()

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

    val autoCheckUpdate: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_AUTO_CHECK_UPDATE] ?: true
    }

    val ignoredUpdateVersionCode: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_IGNORED_UPDATE_VERSION_CODE] ?: 0
    }

    val lastUpdateCheckTime: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[KEY_LAST_UPDATE_CHECK_TIME] ?: 0L
    }

    val updateMirrorPrefix: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_UPDATE_MIRROR_PREFIX] ?: ""
    }

    val recurringBills: Flow<List<RecurringBill>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_RECURRING_BILLS_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { profileJson.decodeFromString<List<RecurringBill>>(raw) }
                .getOrDefault(emptyList())
        }
    }

    val durableItems: Flow<List<DurableItem>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_DURABLE_ITEMS_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { profileJson.decodeFromString<List<DurableItem>>(raw) }
                .getOrDefault(emptyList())
        }
    }

    val webDavConfig: Flow<WebDavConfig> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_WEBDAV_CONFIG_JSON]
        if (raw.isNullOrBlank()) {
            WebDavConfig()
        } else {
            runCatching {
                val decoded = profileJson.decodeFromString<WebDavConfig>(raw)
                decoded.copy(
                    password = LocalSecretCipher.decrypt(decoded.password),
                    encryptPassphrase = LocalSecretCipher.decrypt(decoded.encryptPassphrase)
                )
            }.getOrDefault(WebDavConfig())
        }
    }

    val webDavSyncState: Flow<WebDavSyncState> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_WEBDAV_SYNC_STATE_JSON]
        if (raw.isNullOrBlank()) {
            WebDavSyncState()
        } else {
            runCatching { profileJson.decodeFromString<WebDavSyncState>(raw) }
                .getOrDefault(WebDavSyncState())
        }
    }

    internal data class BackupSettings(val profile: UserProfile, val bills: List<RecurringBill>, val items: List<DurableItem>, val accountMode: Boolean)

    internal suspend fun backupSettings(onInvalid: ((String) -> Unit)? = null): BackupSettings {
        val p = context.dataStore.data.first()
        return BackupSettings(
            decodeSetting(p[KEY_USER_PROFILE_JSON], "个人档案", onInvalid) ?: UserProfile(),
            decodeSetting<List<RecurringBill>>(p[KEY_RECURRING_BILLS_JSON], "周期账单", onInvalid).orEmpty(),
            decodeSetting<List<DurableItem>>(p[KEY_DURABLE_ITEMS_JSON], "耐用品", onInvalid).orEmpty(),
            p[KEY_ACCOUNT_MODE_ENABLED] ?: false
        )
    }

    private inline fun <reified T> decodeSetting(raw: String?, label: String, noinline onInvalid: ((String) -> Unit)?): T? =
        try {
            raw?.let { profileJson.decodeFromString<T>(it) }
        } catch (e: kotlinx.serialization.SerializationException) {
            if (onInvalid == null) throw e
            onInvalid(label)
            null
        }

    suspend fun setCurrentLedgerId(id: Long?): Unit = BackupRestore.withExclusiveAccess {
        context.dataStore.edit { prefs ->
            if (id == null) {
                prefs.remove(KEY_CURRENT_LEDGER_ID)
            } else {
                prefs[KEY_CURRENT_LEDGER_ID] = id
            }
        }
    }

    suspend fun setAccountModeEnabled(enabled: Boolean): Unit = BackupRestore.withExclusiveAccess {
        context.dataStore.edit { prefs ->
            prefs[KEY_ACCOUNT_MODE_ENABLED] = enabled
        }
    }

    suspend fun setLastUsedAccountId(id: Long?): Unit = BackupRestore.withExclusiveAccess {
        context.dataStore.edit { prefs ->
            if (id == null) {
                prefs.remove(KEY_LAST_USED_ACCOUNT_ID)
            } else {
                prefs[KEY_LAST_USED_ACCOUNT_ID] = id
            }
        }
    }

    suspend fun setLastBackupTime(time: Long) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_BACKUP_TIME] = time
        }
    }

    suspend fun saveUserProfile(profile: UserProfile): Unit = BackupRestore.withExclusiveAccess {
        val serialized = profileJson.encodeToString(profile)
        context.dataStore.edit { prefs ->
            prefs[KEY_USER_PROFILE_JSON] = serialized
        }
    }

    suspend fun setAutoCheckUpdate(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_CHECK_UPDATE] = enabled
        }
    }

    suspend fun setIgnoredUpdateVersionCode(versionCode: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_IGNORED_UPDATE_VERSION_CODE] = versionCode
        }
    }

    suspend fun setLastUpdateCheckTime(timeMs: Long) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_UPDATE_CHECK_TIME] = timeMs
        }
    }

    suspend fun setUpdateMirrorPrefix(prefix: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_UPDATE_MIRROR_PREFIX] = prefix.trim()
        }
    }

    suspend fun saveRecurringBills(bills: List<RecurringBill>): Unit = BackupRestore.withExclusiveAccess {
        val serialized = profileJson.encodeToString(bills)
        context.dataStore.edit { prefs ->
            prefs[KEY_RECURRING_BILLS_JSON] = serialized
        }
    }

    suspend fun saveDurableItems(items: List<DurableItem>): Unit = BackupRestore.withExclusiveAccess {
        val serialized = profileJson.encodeToString(items)
        context.dataStore.edit { prefs ->
            prefs[KEY_DURABLE_ITEMS_JSON] = serialized
        }
    }

    suspend fun updateDurableItems(transform: (MutableList<DurableItem>) -> Unit): Unit = BackupRestore.withExclusiveAccess {
        context.dataStore.edit { prefs ->
            val raw = prefs[KEY_DURABLE_ITEMS_JSON]
            val items = if (raw.isNullOrBlank()) {
                mutableListOf()
            } else {
                runCatching { profileJson.decodeFromString<List<DurableItem>>(raw) }
                    .getOrDefault(emptyList())
                    .toMutableList()
            }
            transform(items)
            prefs[KEY_DURABLE_ITEMS_JSON] = profileJson.encodeToString(items.toList())
        }
    }

    suspend fun restoreSettings(
        profile: UserProfile?,
        bills: List<RecurringBill>?,
        items: List<DurableItem>?,
        accountModeEnabled: Boolean? = null,
        validLedgerIds: Set<Long>? = null,
        validAccountIds: Set<Long>? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_USER_PROFILE_JSON] = profileJson.encodeToString(profile ?: UserProfile())
            prefs[KEY_RECURRING_BILLS_JSON] = profileJson.encodeToString(bills ?: emptyList())
            prefs[KEY_DURABLE_ITEMS_JSON] = profileJson.encodeToString(items ?: emptyList())
            prefs[KEY_ACCOUNT_MODE_ENABLED] = accountModeEnabled ?: false
            if (validLedgerIds != null) {
                val currentLedger = prefs[KEY_CURRENT_LEDGER_ID]
                if (currentLedger != null && currentLedger !in validLedgerIds) {
                    prefs.remove(KEY_CURRENT_LEDGER_ID)
                }
            }
            val lastAccount = prefs[KEY_LAST_USED_ACCOUNT_ID]
            if (lastAccount != null && (validAccountIds == null || lastAccount !in validAccountIds)) {
                prefs.remove(KEY_LAST_USED_ACCOUNT_ID)
            }
        }
    }

    suspend fun saveWebDavConfig(config: WebDavConfig) {
        val protectedConfig = config.copy(
            password = LocalSecretCipher.encrypt(config.password),
            encryptPassphrase = LocalSecretCipher.encrypt(config.encryptPassphrase)
        )
        val serialized = profileJson.encodeToString(protectedConfig)
        context.dataStore.edit { prefs ->
            prefs[KEY_WEBDAV_CONFIG_JSON] = serialized
        }
    }

    suspend fun saveWebDavSyncState(state: WebDavSyncState) {
        val serialized = profileJson.encodeToString(state)
        context.dataStore.edit { prefs ->
            prefs[KEY_WEBDAV_SYNC_STATE_JSON] = serialized
        }
    }
}
