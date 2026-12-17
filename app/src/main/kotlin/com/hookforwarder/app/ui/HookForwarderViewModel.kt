package com.hookforwarder.app.ui

import android.Manifest
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.biometric.BiometricManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hookforwarder.app.HookForwarderApp
import com.hookforwarder.app.data.model.DeliveryLogEntry
import com.hookforwarder.app.data.model.ExcludeRegexRule
import com.hookforwarder.app.data.model.IngestPayload
import com.hookforwarder.app.data.model.InstalledAppInfo
import com.hookforwarder.app.data.store.SecureConfigStore
import com.hookforwarder.app.data.store.SettingsStore
import com.hookforwarder.app.domain.filter.EventFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class PermissionStatus(
  val notificationListenerGranted: Boolean = false,
  val receiveSmsGranted: Boolean = false,
  val readSmsGranted: Boolean = false,
  val batteryOptimizationIgnored: Boolean = false,
) {
  val smsGranted: Boolean
    get() = receiveSmsGranted && readSmsGranted
}

sealed interface TestWebhookState {
  data object Idle : TestWebhookState
  data object Sending : TestWebhookState
  data class Result(
    val success: Boolean,
    val httpStatusCode: Int?,
    val message: String,
  ) : TestWebhookState
}

data class MainUiState(
  val forwardingEnabled: Boolean = true,
  val webhookUrl: String = "",
  val webhookUrlError: String? = null,
  val webhookSecret: String = "",
  val configStatusMessage: String? = null,
  val testWebhookState: TestWebhookState = TestWebhookState.Idle,
  val biometricLockEnabled: Boolean = false,
  val biometricAvailable: Boolean = false,
  val isAppUnlocked: Boolean = true,
  val permissions: PermissionStatus = PermissionStatus(),
  val installedApps: List<InstalledAppInfo> = emptyList(),
  val appsLoading: Boolean = false,
  val allowedApps: Set<String> = emptySet(),
  val appSearchQuery: String = "",
  val showSystemApps: Boolean = false,
  val allowedSmsSenders: List<String> = emptyList(),
  val excludeRules: List<ExcludeRegexRule> = emptyList(),
  val logs: List<DeliveryLogEntry> = emptyList(),
)

class HookForwarderViewModel(application: Application) : AndroidViewModel(application) {

  private val container = HookForwarderApp.from(application)
  private val secureStore = container.secureConfigStore
  private val settingsStore = container.settingsStore
  private val webhookClient = container.webhookClient

  private val _uiState = MutableStateFlow(MainUiState())
  val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

  init {
    val biometricEnabled = settingsStore.isBiometricLockEnabled()
    val biometricAvailable = checkBiometricAvailable()
    val initialBiometric = biometricEnabled && biometricAvailable

    _uiState.value =
      MainUiState(
        forwardingEnabled = settingsStore.isForwardingEnabled(),
        webhookUrl = secureStore.getWebhookUrl(),
        webhookSecret = secureStore.getWebhookSecret(),
        biometricLockEnabled = initialBiometric,
        biometricAvailable = biometricAvailable,
        isAppUnlocked = !initialBiometric,
        permissions = readPermissions(),
        allowedApps = settingsStore.getAllowedApps(),
        allowedSmsSenders = settingsStore.getAllowedSmsSenders(),
        excludeRules = settingsStore.getExcludeRules(),
        logs = settingsStore.getLogs(),
      )

    viewModelScope.launch {
      settingsStore.logsFlow.collect { latestLogs ->
        _uiState.update { it.copy(logs = latestLogs) }
      }
    }

    loadInstalledApps()
  }

  fun refreshEnvironmentStatus() {
    _uiState.update {
      it.copy(
        permissions = readPermissions(),
        biometricAvailable = checkBiometricAvailable(),
      )
    }
  }

  fun setForwardingEnabled(enabled: Boolean) {
    settingsStore.setForwardingEnabled(enabled)
    _uiState.update { it.copy(forwardingEnabled = enabled) }
  }

  fun onWebhookUrlChanged(newUrl: String) {
    val trimmed = newUrl.trim()
    val error =
      when {
        trimmed.isEmpty() -> null
        !trimmed.startsWith("https://", ignoreCase = true) -> "Only HTTPS URLs are allowed"
        !SecureConfigStore.isValidHttpsUrl(trimmed) -> "Enter a valid HTTPS webhook URL"
        else -> null
      }
    _uiState.update {
      it.copy(
        webhookUrl = newUrl,
        webhookUrlError = error,
        configStatusMessage = null,
      )
    }
  }

  fun onWebhookSecretChanged(newSecret: String) {
    _uiState.update {
      it.copy(
        webhookSecret = newSecret,
        configStatusMessage = null,
      )
    }
  }

  fun generateRandomSecret() {
    val generated = SecureConfigStore.generateRandomSecret(32)
    secureStore.setWebhookSecret(generated)
    _uiState.update {
      it.copy(
        webhookSecret = generated,
        configStatusMessage = "Generated & saved new 256-bit secret",
      )
    }
  }

  fun saveWebhookConfig(): Boolean {
    val url = _uiState.value.webhookUrl.trim()
    val secret = _uiState.value.webhookSecret.trim()

    if (!SecureConfigStore.isValidHttpsUrl(url)) {
      _uiState.update {
        it.copy(
          webhookUrlError = "Valid HTTPS URL required (e.g. https://...)",
          configStatusMessage = null,
        )
      }
      return false
    }

    if (secret.isEmpty()) {
      _uiState.update {
        it.copy(configStatusMessage = "Webhook secret cannot be empty")
      }
      return false
    }

    secureStore.setWebhookUrl(url)
    secureStore.setWebhookSecret(secret)
    _uiState.update {
      it.copy(
        webhookUrl = url,
        webhookUrlError = null,
        webhookSecret = secret,
        configStatusMessage = "Encrypted configuration saved",
      )
    }
    return true
  }

  fun sendTestWebhook() {
    val url = _uiState.value.webhookUrl.trim()
    val secret = _uiState.value.webhookSecret.trim()

    if (!SecureConfigStore.isValidHttpsUrl(url)) {
      _uiState.update {
        it.copy(
          webhookUrlError = "Enter a valid HTTPS URL first",
          testWebhookState =
            TestWebhookState.Result(
              success = false,
              httpStatusCode = null,
              message = "Invalid or non-HTTPS webhook URL",
            ),
        )
      }
      return
    }

    if (secret.isEmpty()) {
      _uiState.update {
        it.copy(
          testWebhookState =
            TestWebhookState.Result(
              success = false,
              httpStatusCode = null,
              message = "Enter or generate a webhook secret first",
            ),
        )
      }
      return
    }

    // Persist validated credentials before sending test webhook
    secureStore.setWebhookUrl(url)
    secureStore.setWebhookSecret(secret)

    _uiState.update {
      it.copy(
        webhookUrl = url,
        webhookUrlError = null,
        webhookSecret = secret,
        testWebhookState = TestWebhookState.Sending,
      )
    }

    viewModelScope.launch {
      val payload =
        IngestPayload(
          type = "sms",
          source = "Payme",
          title = "Payme",
          message = "Payme: To'lov 15000 UZS, Test Coffee",
          timestamp = System.currentTimeMillis(),
        )

      val outcome =
        withContext(Dispatchers.IO) {
          webhookClient.send(url = url, secret = secret, payload = payload)
        }

      settingsStore.appendLog(
        DeliveryLogEntry(
          id = UUID.randomUUID().toString(),
          type = "sms",
          source = "Payme (Test)",
          timestamp = System.currentTimeMillis(),
          httpStatusCode = outcome.httpStatusCode,
          errorMessage = outcome.errorMessage,
        )
      )

      val resultState =
        if (outcome.success) {
          TestWebhookState.Result(
            success = true,
            httpStatusCode = outcome.httpStatusCode,
            message = "HTTP ${outcome.httpStatusCode} OK — Delivered to finhook-ai",
          )
        } else {
          val codePart = outcome.httpStatusCode?.let { "HTTP $it: " }.orEmpty()
          TestWebhookState.Result(
            success = false,
            httpStatusCode = outcome.httpStatusCode,
            message = "$codePart${outcome.errorMessage ?: "Delivery failed"}",
          )
        }

      _uiState.update { it.copy(testWebhookState = resultState) }
    }
  }

  fun setBiometricLockEnabled(enabled: Boolean) {
    if (enabled && !checkBiometricAvailable()) {
      _uiState.update { it.copy(biometricAvailable = false, biometricLockEnabled = false) }
      return
    }
    settingsStore.setBiometricLockEnabled(enabled)
    _uiState.update {
      it.copy(
        biometricLockEnabled = enabled,
        isAppUnlocked = true,
      )
    }
  }

  fun markAppUnlocked() {
    _uiState.update { it.copy(isAppUnlocked = true) }
  }

  fun loadInstalledApps() {
    _uiState.update { it.copy(appsLoading = true) }
    viewModelScope.launch {
      val apps =
        withContext(Dispatchers.IO) {
          val pm = getApplication<Application>().packageManager
          val selfPkg = getApplication<Application>().packageName
          val allowed = settingsStore.getAllowedApps()
          pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != selfPkg }
            .map { appInfo ->
              val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
              val label =
                runCatching { pm.getApplicationLabel(appInfo).toString() }
                  .getOrDefault(appInfo.packageName)
                  .ifBlank { appInfo.packageName }
              InstalledAppInfo(
                packageName = appInfo.packageName,
                appName = label,
                isSystemApp = isSystem,
              )
            }
            .sortedWith(
              compareByDescending<InstalledAppInfo> { it.packageName in allowed }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
            )
            .toList()
        }
      _uiState.update { it.copy(installedApps = apps, appsLoading = false) }
    }
  }

  fun onAppSearchQueryChanged(query: String) {
    _uiState.update { it.copy(appSearchQuery = query) }
  }

  fun setShowSystemApps(show: Boolean) {
    _uiState.update { it.copy(showSystemApps = show) }
  }

  fun toggleAllowedApp(packageName: String) {
    val updated = settingsStore.toggleAllowedApp(packageName)
    _uiState.update { it.copy(allowedApps = updated) }
  }

  fun addSmsSender(sender: String) {
    val trimmed = sender.trim()
    if (trimmed.isEmpty()) return
    val current = _uiState.value.allowedSmsSenders
    if (current.any { it.equals(trimmed, ignoreCase = true) }) return
    val updated = current + trimmed
    settingsStore.setAllowedSmsSenders(updated)
    _uiState.update { it.copy(allowedSmsSenders = updated) }
  }

  fun removeSmsSender(sender: String) {
    val updated = _uiState.value.allowedSmsSenders.filterNot { it.equals(sender, ignoreCase = true) }
    settingsStore.setAllowedSmsSenders(updated)
    _uiState.update { it.copy(allowedSmsSenders = updated) }
  }

  fun toggleSmsPreset(preset: String) {
    val current = _uiState.value.allowedSmsSenders
    if (current.any { it.equals(preset, ignoreCase = true) }) {
      removeSmsSender(preset)
    } else {
      addSmsSender(preset)
    }
  }

  fun addAllUzPresets() {
    val updated = (_uiState.value.allowedSmsSenders + SettingsStore.UZ_SMS_PRESETS)
      .distinctBy { it.lowercase() }
    settingsStore.setAllowedSmsSenders(updated)
    _uiState.update { it.copy(allowedSmsSenders = updated) }
  }

  fun addExcludeRule(pattern: String): Boolean {
    val trimmed = pattern.trim()
    if (!EventFilter.isValidRegex(trimmed)) return false
    val updated =
      _uiState.value.excludeRules +
        ExcludeRegexRule(
          id = UUID.randomUUID().toString(),
          pattern = trimmed,
          enabled = true,
        )
    settingsStore.setExcludeRules(updated)
    _uiState.update { it.copy(excludeRules = updated) }
    return true
  }

  fun updateExcludeRule(id: String, newPattern: String): Boolean {
    val trimmed = newPattern.trim()
    if (!EventFilter.isValidRegex(trimmed)) return false
    val updated =
      _uiState.value.excludeRules.map { rule ->
        if (rule.id == id) rule.copy(pattern = trimmed) else rule
      }
    settingsStore.setExcludeRules(updated)
    _uiState.update { it.copy(excludeRules = updated) }
    return true
  }

  fun toggleExcludeRule(id: String) {
    val updated =
      _uiState.value.excludeRules.map { rule ->
        if (rule.id == id) rule.copy(enabled = !rule.enabled) else rule
      }
    settingsStore.setExcludeRules(updated)
    _uiState.update { it.copy(excludeRules = updated) }
  }

  fun removeExcludeRule(id: String) {
    val updated = _uiState.value.excludeRules.filterNot { it.id == id }
    settingsStore.setExcludeRules(updated)
    _uiState.update { it.copy(excludeRules = updated) }
  }

  fun clearLogs() {
    settingsStore.clearLogs()
  }

  private fun readPermissions(): PermissionStatus {
    val ctx = getApplication<Application>()
    val enabledListeners = NotificationManagerCompat.getEnabledListenerPackages(ctx)
    val notifGranted = ctx.packageName in enabledListeners
    val receiveSms =
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECEIVE_SMS) ==
        PackageManager.PERMISSION_GRANTED
    val readSms =
      ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    val powerManager = ctx.getSystemService(PowerManager::class.java)
    val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false

    return PermissionStatus(
      notificationListenerGranted = notifGranted,
      receiveSmsGranted = receiveSms,
      readSmsGranted = readSms,
      batteryOptimizationIgnored = ignoringBattery,
    )
  }

  private fun checkBiometricAvailable(): Boolean {
    val manager = BiometricManager.from(getApplication())
    val status =
      manager.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
          BiometricManager.Authenticators.BIOMETRIC_WEAK or
          BiometricManager.Authenticators.DEVICE_CREDENTIAL
      )
    return status == BiometricManager.BIOMETRIC_SUCCESS
  }
}
