package com.hookforwarder.app.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.hookforwarder.app.data.store.SecureConfigStore
import com.hookforwarder.app.ui.MainUiState
import com.hookforwarder.app.ui.TestWebhookState

@Composable
fun DashboardScreen(
  state: MainUiState,
  onForwardingToggle: (Boolean) -> Unit,
  onWebhookUrlChange: (String) -> Unit,
  onWebhookSecretChange: (String) -> Unit,
  onGenerateSecret: () -> Unit,
  onSaveConfig: () -> Boolean,
  onSendTestWebhook: () -> Unit,
  onBiometricToggle: (Boolean) -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onRequestSmsPermissions: () -> Unit,
  onRequestBatteryOptimization: () -> Unit,
  onShowSnackbar: (String) -> Unit,
) {
  val context = LocalContext.current
  var secretVisible by rememberSaveable { mutableStateOf(false) }
  val urlFocusRequester = remember { FocusRequester() }

  LaunchedEffect(state.testWebhookState) {
    val result = state.testWebhookState as? TestWebhookState.Result ?: return@LaunchedEffect
    onShowSnackbar(result.message)
  }

  val hasValidUrl = SecureConfigStore.isValidHttpsUrl(state.webhookUrl)
  val hasSecret = state.webhookSecret.isNotBlank()
  val hasNotificationAccess = state.permissions.notificationListenerGranted
  val hasSmsAccess = state.permissions.smsGranted

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      SetupAndProtectionStatusCard(
        forwardingEnabled = state.forwardingEnabled,
        hasValidUrl = hasValidUrl,
        hasSecret = hasSecret,
        hasNotificationAccess = hasNotificationAccess,
        hasSmsAccess = hasSmsAccess,
        appCount = state.allowedApps.size,
        smsCount = state.allowedSmsSenders.size,
        onToggleForwarding = { enabled ->
          onForwardingToggle(enabled)
          onShowSnackbar(if (enabled) "Forwarding enabled" else "Forwarding paused")
        },
        onFocusWebhookUrl = { urlFocusRequester.requestFocus() },
        onGenerateSecret = {
          onGenerateSecret()
          onShowSnackbar("Generated & saved new 256-bit secret")
        },
        onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
        onRequestSmsPermissions = onRequestSmsPermissions,
      )
    }

    item {
      WebhookConfigCard(
        url = state.webhookUrl,
        urlError = state.webhookUrlError,
        secret = state.webhookSecret,
        secretVisible = secretVisible,
        configStatusMessage = state.configStatusMessage,
        testWebhookState = state.testWebhookState,
        urlFocusRequester = urlFocusRequester,
        onToggleSecretVisibility = { secretVisible = !secretVisible },
        onUrlChange = onWebhookUrlChange,
        onSecretChange = onWebhookSecretChange,
        onGenerateSecret = {
          onGenerateSecret()
          onShowSnackbar("Generated & saved new 256-bit secret")
        },
        onCopySecret = {
          if (state.webhookSecret.isNotBlank()) {
            copySensitiveToClipboard(context, state.webhookSecret)
            onShowSnackbar("Secret copied to clipboard")
          }
        },
        onSaveConfig = {
          if (onSaveConfig()) {
            onShowSnackbar("Encrypted webhook configuration saved")
          } else {
            onShowSnackbar("Check HTTPS URL and secret before saving")
          }
        },
        onSendTestWebhook = onSendTestWebhook,
      )
    }

    item {
      SecuritySettingsCard(
        biometricEnabled = state.biometricLockEnabled,
        biometricAvailable = state.biometricAvailable,
        onBiometricToggle = { enabled ->
          onBiometricToggle(enabled)
          onShowSnackbar(if (enabled) "App Lock enabled" else "App Lock disabled")
        },
      )
    }

    item {
      Text(
        text = "Permissions & Background Reliability",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
      )
    }

    item {
      PermissionCard(
        icon = Icons.Default.NotificationsActive,
        title = "Notification Listener Access",
        description = "Required to intercept notifications from selected banking & payment apps.",
        granted = state.permissions.notificationListenerGranted,
        actionLabel = if (state.permissions.notificationListenerGranted) "Manage" else "Grant Access",
        onClick = onOpenNotificationListenerSettings,
      )
    }

    item {
      PermissionCard(
        icon = Icons.Default.Sms,
        title = "Receive & Read SMS",
        description = "Required to intercept incoming SMS from allowlisted financial senders.",
        granted = state.permissions.smsGranted,
        actionLabel = if (state.permissions.smsGranted) "Granted" else "Allow SMS",
        onClick = onRequestSmsPermissions,
      )
    }

    item {
      PermissionCard(
        icon = Icons.Default.BatteryChargingFull,
        title = "Ignore Battery Optimizations",
        description = "Prevents Android from throttling background WorkManager webhook delivery.",
        granted = state.permissions.batteryOptimizationIgnored,
        actionLabel = if (state.permissions.batteryOptimizationIgnored) "Unrestricted" else "Disable Optimization",
        onClick = onRequestBatteryOptimization,
      )
    }
  }
}

private data class MissingSetupItem(
  val label: String,
  val actionLabel: String,
  val onAction: () -> Unit,
)

@Composable
private fun SetupAndProtectionStatusCard(
  forwardingEnabled: Boolean,
  hasValidUrl: Boolean,
  hasSecret: Boolean,
  hasNotificationAccess: Boolean,
  hasSmsAccess: Boolean,
  appCount: Int,
  smsCount: Int,
  onToggleForwarding: (Boolean) -> Unit,
  onFocusWebhookUrl: () -> Unit,
  onGenerateSecret: () -> Unit,
  onOpenNotificationListenerSettings: () -> Unit,
  onRequestSmsPermissions: () -> Unit,
) {
  val isDark = isSystemInDarkTheme()

  val missingItems = buildList {
    if (!hasValidUrl) {
      add(MissingSetupItem("Webhook HTTPS URL missing", "Enter URL", onFocusWebhookUrl))
    }
    if (!hasSecret) {
      add(MissingSetupItem("Webhook Secret missing", "Generate", onGenerateSecret))
    }
    if (!hasNotificationAccess) {
      add(MissingSetupItem("Notification Access not granted", "Enable", onOpenNotificationListenerSettings))
    }
    if (!hasSmsAccess) {
      add(MissingSetupItem("SMS Permission not granted", "Allow", onRequestSmsPermissions))
    }
  }

  val isActiveAndProtecting = forwardingEnabled && missingItems.isEmpty()

  val containerColor: Color
  val contentColor: Color
  val accentColor: Color
  val statusIcon: ImageVector
  val statusTitle: String
  val statusSubtitle: String

  when {
    !forwardingEnabled -> {
      containerColor = MaterialTheme.colorScheme.surfaceVariant
      contentColor = MaterialTheme.colorScheme.onSurfaceVariant
      accentColor = MaterialTheme.colorScheme.onSurfaceVariant
      statusIcon = Icons.Default.PauseCircle
      statusTitle = "Forwarding Paused"
      statusSubtitle = "Master switch is off. $appCount app(s) • $smsCount SMS sender(s) configured."
    }
    isActiveAndProtecting -> {
      containerColor = if (isDark) Color(0xFF0E2F23) else Color(0xFFD9F7E6)
      contentColor = if (isDark) Color(0xFFD1FAE5) else Color(0xFF064E3B)
      accentColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669)
      statusIcon = Icons.Default.Shield
      statusTitle = "Active & Protecting"
      statusSubtitle = "Signed HTTPS forwarding ready • $appCount app(s) • $smsCount SMS sender(s)"
    }
    else -> {
      containerColor = if (isDark) Color(0xFF332307) else Color(0xFFFEF3C7)
      contentColor = if (isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
      accentColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
      statusIcon = Icons.Default.Warning
      statusTitle = "Setup Needed"
      statusSubtitle = "Complete ${missingItems.size} remaining step(s) to start forwarding."
    }
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = statusIcon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(28.dp),
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = statusTitle,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = statusSubtitle,
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        Switch(checked = forwardingEnabled, onCheckedChange = onToggleForwarding)
      }

      if (forwardingEnabled && missingItems.isNotEmpty()) {
        HorizontalDivider(color = contentColor.copy(alpha = 0.16f))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          missingItems.forEach { item ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "• ${item.label}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              FilledTonalButton(
                onClick = item.onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp),
              ) {
                Text(
                  text = item.actionLabel,
                  style = MaterialTheme.typography.labelMedium,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WebhookConfigCard(
  url: String,
  urlError: String?,
  secret: String,
  secretVisible: Boolean,
  configStatusMessage: String?,
  testWebhookState: TestWebhookState,
  urlFocusRequester: FocusRequester,
  onToggleSecretVisibility: () -> Unit,
  onUrlChange: (String) -> Unit,
  onSecretChange: (String) -> Unit,
  onGenerateSecret: () -> Unit,
  onCopySecret: () -> Unit,
  onSaveConfig: () -> Unit,
  onSendTestWebhook: () -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "finhook-ai Webhook (HTTPS Only)",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )

      OutlinedTextField(
        value = url,
        onValueChange = onUrlChange,
        label = { Text("Webhook HTTPS URL") },
        placeholder = { Text("https://finhook-ai.<subdomain>.workers.dev/webhook/ingest") },
        isError = urlError != null,
        supportingText = urlError?.let { msg -> { Text(msg) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth().focusRequester(urlFocusRequester),
      )

      OutlinedTextField(
        value = secret,
        onValueChange = onSecretChange,
        label = { Text("Webhook Secret (HMAC-SHA256)") },
        placeholder = { Text("Shared secret matching WEBHOOK_SECRET") },
        singleLine = true,
        visualTransformation =
          if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
        trailingIcon = {
          Row {
            IconButton(onClick = onToggleSecretVisibility) {
              Icon(
                imageVector =
                  if (secretVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = if (secretVisible) "Hide secret" else "Show secret",
              )
            }
            IconButton(onClick = onCopySecret, enabled = secret.isNotBlank()) {
              Icon(Icons.Default.ContentCopy, contentDescription = "Copy secret")
            }
          }
        },
        modifier = Modifier.fillMaxWidth(),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onGenerateSecret,
          modifier = Modifier.weight(1f),
        ) {
          Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Generate Secret")
        }

        FilledTonalButton(
          onClick = onSaveConfig,
          modifier = Modifier.weight(1f),
        ) {
          Text("Save Encrypted")
        }
      }

      if (configStatusMessage != null) {
        Text(
          text = configStatusMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      Button(
        onClick = onSendTestWebhook,
        enabled = testWebhookState !is TestWebhookState.Sending,
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (testWebhookState is TestWebhookState.Sending) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Sending Signed Test...")
        } else {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("Send Test Webhook")
        }
      }

      if (testWebhookState is TestWebhookState.Result) {
        val bg =
          if (testWebhookState.success) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.errorContainer
        val fg =
          if (testWebhookState.success) MaterialTheme.colorScheme.onPrimaryContainer
          else MaterialTheme.colorScheme.onErrorContainer
        Surface(
          color = bg,
          contentColor = fg,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (testWebhookState.success) Icons.Default.CheckCircle else Icons.Default.Error,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = testWebhookState.message,
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SecuritySettingsCard(
  biometricEnabled: Boolean,
  biometricAvailable: Boolean,
  onBiometricToggle: (Boolean) -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.Fingerprint,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
          Text(
            text = "App Lock (Biometrics / PIN)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              if (biometricAvailable) "Require device authentication when opening HookForwarder."
              else "Set up a screen lock or fingerprint in Android Settings to enable.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Switch(
        checked = biometricEnabled,
        onCheckedChange = onBiometricToggle,
        enabled = biometricAvailable,
      )
    }
  }
}

@Composable
private fun PermissionCard(
  icon: ImageVector,
  title: String,
  description: String,
  granted: Boolean,
  actionLabel: String,
  onClick: () -> Unit,
) {
  Card(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Surface(
          color =
            if (granted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer,
          contentColor =
            if (granted) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onErrorContainer,
          shape = MaterialTheme.shapes.extraSmall,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (granted) "Granted" else "Missing",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        if (granted) {
          OutlinedButton(onClick = onClick) { Text(actionLabel) }
        } else {
          FilledTonalButton(onClick = onClick) { Text(actionLabel) }
        }
      }
    }
  }
}

private fun copySensitiveToClipboard(context: Context, secret: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip = ClipData.newPlainText("HookForwarder Secret", secret)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    clip.description.extras =
      PersistableBundle().apply {
        putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
      }
  }
  clipboard.setPrimaryClip(clip)
}
