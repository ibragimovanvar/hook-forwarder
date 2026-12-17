package com.hookforwarder.app.data.store

import android.content.Context
import android.content.SharedPreferences
import com.hookforwarder.app.data.model.DeliveryLogEntry
import com.hookforwarder.app.data.model.ExcludeRegexRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.util.UUID

class SettingsStore(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  private val lock = Any()

  private val _logsFlow = MutableStateFlow(loadLogsInternal())
  val logsFlow: StateFlow<List<DeliveryLogEntry>> = _logsFlow.asStateFlow()

  init {
    ensureDefaultExcludeRules()
  }

  fun isForwardingEnabled(): Boolean = prefs.getBoolean(KEY_FORWARDING_ENABLED, true)

  fun setForwardingEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_FORWARDING_ENABLED, enabled).apply()
  }

  fun isBiometricLockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)

  fun setBiometricLockEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
  }

  fun getAllowedApps(): Set<String> =
    prefs.getStringSet(KEY_ALLOWED_APPS, emptySet())?.toSet() ?: emptySet()

  fun setAllowedApps(packages: Set<String>) {
    prefs.edit().putStringSet(KEY_ALLOWED_APPS, packages.toSet()).apply()
  }

  fun toggleAllowedApp(packageName: String): Set<String> = synchronized(lock) {
    val updated = getAllowedApps().toMutableSet()
    if (!updated.add(packageName)) {
      updated.remove(packageName)
    }
    setAllowedApps(updated)
    updated
  }

  fun getAllowedSmsSenders(): List<String> = synchronized(lock) {
    val raw = prefs.getString(KEY_ALLOWED_SMS_SENDERS, null) ?: return emptyList()
    runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
  }

  fun setAllowedSmsSenders(senders: List<String>) = synchronized(lock) {
    val cleaned = senders.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
    prefs.edit().putString(KEY_ALLOWED_SMS_SENDERS, json.encodeToString(cleaned)).apply()
  }

  fun getExcludeRules(): List<ExcludeRegexRule> = synchronized(lock) {
    val raw = prefs.getString(KEY_EXCLUDE_RULES, null) ?: return emptyList()
    runCatching { json.decodeFromString<List<ExcludeRegexRule>>(raw) }.getOrDefault(emptyList())
  }

  fun setExcludeRules(rules: List<ExcludeRegexRule>) = synchronized(lock) {
    prefs.edit().putString(KEY_EXCLUDE_RULES, json.encodeToString(rules)).apply()
  }

  fun getLogs(): List<DeliveryLogEntry> = synchronized(lock) { loadLogsInternal() }

  fun appendLog(entry: DeliveryLogEntry) = synchronized(lock) {
    val current = loadLogsInternal().toMutableList()
    current.add(0, entry)
    val capped = current.take(MAX_LOG_ENTRIES)
    prefs.edit().putString(KEY_DELIVERY_LOGS, json.encodeToString(capped)).apply()
    _logsFlow.value = capped
  }

  fun clearLogs() = synchronized(lock) {
    prefs.edit().remove(KEY_DELIVERY_LOGS).apply()
    _logsFlow.value = emptyList()
  }

  private fun loadLogsInternal(): List<DeliveryLogEntry> {
    val raw = prefs.getString(KEY_DELIVERY_LOGS, null) ?: return emptyList()
    return runCatching { json.decodeFromString<List<DeliveryLogEntry>>(raw) }.getOrDefault(emptyList())
  }

  private fun ensureDefaultExcludeRules() {
    synchronized(lock) {
      if (prefs.getBoolean(KEY_EXCLUDE_INITIALIZED, false)) return
      val defaults =
        listOf(
          ExcludeRegexRule(
            id = UUID.randomUUID().toString(),
            pattern = DEFAULT_OTP_PATTERN,
            enabled = true,
          ),
          ExcludeRegexRule(
            id = UUID.randomUUID().toString(),
            pattern = DEFAULT_PIN_CVV_PATTERN,
            enabled = true,
          ),
        )
      prefs
        .edit()
        .putString(KEY_EXCLUDE_RULES, json.encodeToString(defaults))
        .putBoolean(KEY_EXCLUDE_INITIALIZED, true)
        .apply()
    }
  }

  companion object {
    private const val PREFS_FILE = "hookforwarder_prefs"
    private const val KEY_FORWARDING_ENABLED = "forwarding_enabled"
    private const val KEY_BIOMETRIC_LOCK = "biometric_lock_enabled"
    private const val KEY_ALLOWED_APPS = "allowed_apps"
    private const val KEY_ALLOWED_SMS_SENDERS = "allowed_sms_senders"
    private const val KEY_EXCLUDE_RULES = "exclude_rules"
    private const val KEY_EXCLUDE_INITIALIZED = "exclude_rules_initialized"
    private const val KEY_DELIVERY_LOGS = "delivery_logs"

    const val MAX_LOG_ENTRIES = 30
    const val DEFAULT_OTP_PATTERN = "\\b(otp|parol|password|kod|code|tasdiqlash|verification)\\b"
    const val DEFAULT_PIN_CVV_PATTERN = "\\b(cvv|cvc|pin)\\b"

    val UZ_SMS_PRESETS = listOf("Payme", "Click", "Uzum", "Humo", "Uzcard", "TBC", "+998")
  }
}
