package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.vaultDataStore: DataStore<Preferences> by preferencesDataStore(name = "obsidian_vault_prefs")

data class VaultSettingsState(
  val currency: VaultCurrency = VaultCurrency.INR,
  val darkTheme: Boolean = true,
  val savingsTargetPct: Int = 20,
  val wantsLimitPct: Int = 30,
  val emergencyMonths: Int = 6,
  val lastAccountId: Long = 0L,
  val appLockEnabled: Boolean = false,
  val hasPinConfigured: Boolean = false,
  val lastBackupTimestamp: Long = 0L,
  val lastBackupFileName: String = "",
  val lastBackupUri: String = "",
)

class VaultPreferences(private val context: Context) {

  private object Keys {
    val CURRENCY_CODE = stringPreferencesKey("currency_code")
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val SAVINGS_TARGET_PCT = intPreferencesKey("savings_target_pct")
    val WANTS_LIMIT_PCT = intPreferencesKey("wants_limit_pct")
    val EMERGENCY_MONTHS = intPreferencesKey("emergency_months")
    val LAST_ACCOUNT_ID = longPreferencesKey("last_account_id")
    val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val PIN_HASH = stringPreferencesKey("pin_hash")
    val LAST_BACKUP_TS = longPreferencesKey("last_backup_ts")
    val LAST_BACKUP_NAME = stringPreferencesKey("last_backup_name")
    val LAST_BACKUP_URI = stringPreferencesKey("last_backup_uri")
    val NOTIFIED_BUDGET_ALERTS = stringSetPreferencesKey("notified_budget_alerts")
  }

  val settingsFlow: Flow<VaultSettingsState> = context.vaultDataStore.data.map { prefs ->
    VaultSettingsState(
      currency = VaultCurrency.fromCode(prefs[Keys.CURRENCY_CODE]),
      darkTheme = prefs[Keys.DARK_THEME] ?: true,
      savingsTargetPct = prefs[Keys.SAVINGS_TARGET_PCT] ?: 20,
      wantsLimitPct = prefs[Keys.WANTS_LIMIT_PCT] ?: 30,
      emergencyMonths = prefs[Keys.EMERGENCY_MONTHS] ?: 6,
      lastAccountId = prefs[Keys.LAST_ACCOUNT_ID] ?: 0L,
      appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
      hasPinConfigured = !prefs[Keys.PIN_HASH].isNullOrBlank(),
      lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TS] ?: 0L,
      lastBackupFileName = prefs[Keys.LAST_BACKUP_NAME] ?: "",
      lastBackupUri = prefs[Keys.LAST_BACKUP_URI] ?: "",
    )
  }

  suspend fun getCurrentSettings(): VaultSettingsState = settingsFlow.first()

  suspend fun getNotifiedBudgetAlerts(): Set<String> {
    return context.vaultDataStore.data.map { it[Keys.NOTIFIED_BUDGET_ALERTS] ?: emptySet() }.first()
  }

  suspend fun setNotifiedBudgetAlerts(keys: Set<String>) {
    context.vaultDataStore.edit { it[Keys.NOTIFIED_BUDGET_ALERTS] = keys }
  }

  suspend fun setCurrency(currency: VaultCurrency) {
    context.vaultDataStore.edit { it[Keys.CURRENCY_CODE] = currency.code }
  }

  suspend fun setDarkTheme(dark: Boolean) {
    context.vaultDataStore.edit { it[Keys.DARK_THEME] = dark }
  }

  suspend fun setTargets(savingsTargetPct: Int, wantsLimitPct: Int, emergencyMonths: Int) {
    context.vaultDataStore.edit {
      it[Keys.SAVINGS_TARGET_PCT] = savingsTargetPct.coerceIn(0, 100)
      it[Keys.WANTS_LIMIT_PCT] = wantsLimitPct.coerceIn(0, 100)
      it[Keys.EMERGENCY_MONTHS] = emergencyMonths.coerceIn(0, 60)
    }
  }

  suspend fun setLastAccountId(accountId: Long) {
    context.vaultDataStore.edit { it[Keys.LAST_ACCOUNT_ID] = accountId }
  }

  suspend fun setAppLockEnabled(enabled: Boolean) {
    context.vaultDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
  }

  suspend fun savePin(pin: String) {
    val hashed = hashPin(pin)
    context.vaultDataStore.edit {
      it[Keys.PIN_HASH] = hashed
      it[Keys.APP_LOCK_ENABLED] = true
    }
  }

  suspend fun clearPin() {
    context.vaultDataStore.edit { it.remove(Keys.PIN_HASH) }
  }

  fun verifyPinFlow(pin: String): Flow<Boolean> =
    context.vaultDataStore.data.map { prefs ->
      val stored = prefs[Keys.PIN_HASH] ?: return@map false
      stored == hashPin(pin)
    }

  suspend fun recordBackup(timestamp: Long, fileName: String, uriString: String = "") {
    context.vaultDataStore.edit {
      it[Keys.LAST_BACKUP_TS] = timestamp
      it[Keys.LAST_BACKUP_NAME] = fileName
      if (uriString.isNotBlank()) {
        it[Keys.LAST_BACKUP_URI] = uriString
      }
    }
  }

  private fun hashPin(pin: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val bytes = digest.digest(("obsidian_pin_salt_$pin").toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }
}
