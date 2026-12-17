package com.hookforwarder.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hookforwarder.app.ui.HookForwarderViewModel
import com.hookforwarder.app.ui.components.BiometricLockScreen
import com.hookforwarder.app.ui.screens.AppsScreen
import com.hookforwarder.app.ui.screens.DashboardScreen
import com.hookforwarder.app.ui.screens.LogsScreen
import com.hookforwarder.app.ui.screens.SmsFiltersScreen
import com.hookforwarder.app.ui.theme.HookForwarderTheme
import kotlinx.coroutines.launch

private enum class AppTab(val label: String, val icon: ImageVector) {
  DASHBOARD("Dashboard", Icons.Default.Dashboard),
  APPS("Apps", Icons.Default.Apps),
  SMS_FILTERS("SMS & Filters", Icons.Default.FilterAlt),
  LOGS("Logs", Icons.Default.History),
}

class MainActivity : FragmentActivity() {

  private val viewModel: HookForwarderViewModel by viewModels()
  private var biometricErrorState by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      HookForwarderTheme {
        val state by viewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(state.biometricLockEnabled, state.isAppUnlocked) {
          if (state.biometricLockEnabled && !state.isAppUnlocked) {
            launchBiometricPrompt()
          }
        }

        if (state.biometricLockEnabled && !state.isAppUnlocked) {
          BiometricLockScreen(
            authError = biometricErrorState,
            onUnlockClick = { launchBiometricPrompt() },
          )
        } else {
          MainAppScaffold(
            viewModel = viewModel,
            onOpenNotificationSettings = {
              startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            onRequestBatteryOptimization = {
              requestIgnoreBatteryOptimizations()
            },
            onOpenAppSettings = {
              val intent =
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                  data = Uri.fromParts("package", packageName, null)
                }
              startActivity(intent)
            },
          )
        }
      }
    }
  }

  private fun launchBiometricPrompt() {
    biometricErrorState = null
    val executor = ContextCompat.getMainExecutor(this)
    val prompt =
      BiometricPrompt(
        this,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            biometricErrorState = null
            viewModel.markAppUnlocked()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            biometricErrorState = errString.toString()
          }

          override fun onAuthenticationFailed() {
            biometricErrorState = "Authentication did not match. Try again."
          }
        },
      )

    val promptInfo =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock HookForwarder")
        .setSubtitle("Verify your identity to access webhook configuration")
        .setAllowedAuthenticators(
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        .build()

    prompt.authenticate(promptInfo)
  }

  @SuppressLint("BatteryLife")
  private fun requestIgnoreBatteryOptimizations() {
    val powerManager = getSystemService(PowerManager::class.java)
    if (powerManager != null && !powerManager.isIgnoringBatteryOptimizations(packageName)) {
      val intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
          data = Uri.parse("package:$packageName")
        }
      runCatching { startActivity(intent) }.onFailure {
        startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
      }
    } else {
      startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppScaffold(
  viewModel: HookForwarderViewModel,
  onOpenNotificationSettings: () -> Unit,
  onRequestBatteryOptimization: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var selectedTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current

  val smsPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
      viewModel.refreshEnvironmentStatus()
      val granted = results.values.all { it }
      if (!granted) {
        scope.launch {
          snackbarHostState.showSnackbar("Grant SMS permissions in App Settings if prompt was dismissed.")
        }
        onOpenAppSettings()
      }
    }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshEnvironmentStatus()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("HookForwarder") },
      )
    },
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    bottomBar = {
      NavigationBar {
        AppTab.entries.forEach { tab ->
          NavigationBarItem(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            icon = { Icon(tab.icon, contentDescription = tab.label) },
            label = { Text(tab.label) },
          )
        }
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      when (selectedTab) {
        AppTab.DASHBOARD ->
          DashboardScreen(
            state = state,
            onForwardingToggle = viewModel::setForwardingEnabled,
            onWebhookUrlChange = viewModel::onWebhookUrlChanged,
            onWebhookSecretChange = viewModel::onWebhookSecretChanged,
            onGenerateSecret = viewModel::generateRandomSecret,
            onSaveConfig = { viewModel.saveWebhookConfig() },
            onSendTestWebhook = viewModel::sendTestWebhook,
            onBiometricToggle = viewModel::setBiometricLockEnabled,
            onOpenNotificationListenerSettings = onOpenNotificationSettings,
            onRequestSmsPermissions = {
              smsPermissionLauncher.launch(
                arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)
              )
            },
            onRequestBatteryOptimization = onRequestBatteryOptimization,
            onShowSnackbar = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
          )

        AppTab.APPS ->
          AppsScreen(
            state = state,
            onSearchQueryChange = viewModel::onAppSearchQueryChanged,
            onShowSystemAppsToggle = viewModel::setShowSystemApps,
            onToggleApp = viewModel::toggleAllowedApp,
          )

        AppTab.SMS_FILTERS ->
          SmsFiltersScreen(
            state = state,
            onAddSmsSender = viewModel::addSmsSender,
            onRemoveSmsSender = viewModel::removeSmsSender,
            onToggleSmsPreset = viewModel::toggleSmsPreset,
            onAddAllUzPresets = viewModel::addAllUzPresets,
            onAddExcludeRule = viewModel::addExcludeRule,
            onUpdateExcludeRule = viewModel::updateExcludeRule,
            onToggleExcludeRule = viewModel::toggleExcludeRule,
            onRemoveExcludeRule = viewModel::removeExcludeRule,
          )

        AppTab.LOGS ->
          LogsScreen(
            state = state,
            onClearLogs = viewModel::clearLogs,
          )
      }
    }
  }
}
