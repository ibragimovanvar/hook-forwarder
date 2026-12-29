# HookForwarder

A lightweight, security-hardened Android application written in Kotlin (**Jetpack Compose**, **Material 3**, Min SDK 26 / Target SDK 35) that securely forwards selected app notifications and allowlisted SMS messages to an HTTPS webhook backend (designed for [`finhook-ai`](https://github.com/ibragimovanvar/finhook-ai-backend)).

---

## Features

- **Selective App Notification Forwarding (`NotificationListenerService`)**
  - Intercepts posted notifications and ignores ongoing, foreground-service, group-summary (`FLAG_GROUP_SUMMARY`), and empty-text notifications.
  - Only forwards notifications from packages explicitly selected by the user.
  - Extracts `EXTRA_BIG_TEXT` first with fallback to `EXTRA_TEXT`.
- **Protected SMS Forwarding (`SmsReceiver`)**
  - Declared with `android:permission="android.permission.BROADCAST_SMS"` in `AndroidManifest.xml` so third-party apps cannot spoof SMS intents.
  - Concatenates multi-part SMS segments per sender and filters by a case-insensitive `contains` sender allowlist (with quick-add presets for Uzbekistan: `Payme`, `Click`, `Uzum`, `Humo`, `Uzcard`, `TBC`, `+998`).
- **Sensitive Data Exclusion Filter**
  - Evaluates case-insensitive Exclude Regex rules against event title and body before enqueuing any delivery.
  - Pre-populated with OTP/password/verification defaults (`\b(otp|parol|password|kod|code|tasdiqlash|verification)\b` and `\b(cvv|cvc|pin)\b`) that can be toggled, edited, or extended.
- **Reliable & Signed Webhook Delivery (`OkHttp` + `WorkManager`)**
  - Enqueues `OneTimeWorkRequest` with `NetworkType.CONNECTED` and exponential backoff retries.
  - Enforces **HTTPS only** (`usesCleartextTraffic="false"` + `network_security_config.xml` + URL validation).
  - Signs every request at delivery time with **HMAC-SHA256**.
- **On-Device Security & Privacy**
  - Stores Webhook URL and Webhook Secret in `EncryptedSharedPreferences` backed by Android Keystore (`MasterKey.KeyScheme.AES256_GCM`).
  - Disables Android cloud backup and device transfer (`android:allowBackup="false"`, `android:fullBackupContent="false"`, `data_extraction_rules.xml`).
  - **Metadata-only Logs** (last 30 entries): stores `type`, `source`, `timestamp`, `httpStatusCode`, and `errorMessage` only — raw message bodies and secrets are never persisted or logged.
  - Optional **App Lock** via `BiometricPrompt` (biometrics or device PIN/pattern).
  - Release build hardening with R8 minification (`isMinifyEnabled = true`) and resource shrinking (`isShrinkResources = true`).

---

## Webhook Contract (`POST /webhook/ingest`)

### Payload

```json
{
  "type": "notification",
  "source": "com.example.app",
  "title": "Notification title or SMS sender",
  "message": "Full text content",
  "timestamp": 1700000000000
}
```

### Headers & HMAC Signature

- `Content-Type: application/json; charset=utf-8`
- `X-Timestamp: <unix_epoch_seconds>`
- `X-Signature: sha256=<lowercase_hex_hmac>`

Where `<lowercase_hex_hmac>` is `HMAC_SHA256(webhookSecret, "$X-Timestamp.$rawJsonBody")`.

---

## Project Structure

```text
app/src/main/kotlin/com/hookforwarder/app/
├── HookForwarderApp.kt                  # Application & DI container
├── MainActivity.kt                      # FragmentActivity + 4-tab Material 3 UI + BiometricPrompt
├── data/
│   ├── model/Models.kt                  # Payload, regex rule, log entry, app info models
│   └── store/
│       ├── SecureConfigStore.kt         # EncryptedSharedPreferences (URL & secret)
│       └── SettingsStore.kt             # Non-sensitive preferences & metadata-only log store
├── domain/filter/
│   └── EventFilter.kt                   # SMS sender allowlist & exclude regex matching
├── network/
│   ├── WebhookSigner.kt                 # HMAC-SHA256 signing helper
│   └── WebhookClient.kt                 # TLS-hardened OkHttp client
├── receiver/
│   └── SmsReceiver.kt                   # BROADCAST_SMS-protected SMS BroadcastReceiver
├── service/
│   └── HookNotificationListenerService.kt
├── worker/
│   ├── WorkScheduler.kt                 # WorkManager scheduling + exponential backoff
│   └── WebhookWorker.kt                 # Background signed delivery worker
└── ui/
    ├── HookForwarderViewModel.kt
    ├── components/BiometricLockScreen.kt
    ├── screens/
    │   ├── DashboardScreen.kt           # Status card, webhook config, test button, permissions
    │   ├── AppsScreen.kt                # Searchable installed app selector
    │   ├── SmsFiltersScreen.kt          # SMS sender allowlist & exclude regex rules
    │   └── LogsScreen.kt                # Metadata-only delivery log viewer
    └── theme/                           # Material 3 light/dark theme
```

---

## Build & Test

### Prerequisites
- JDK 17
- Android SDK Platform 35 (`compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`)

### Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest

# Build release APK (R8 minified & resource-shrunk)
./gradlew assembleRelease
```

Debug APK output path:
`app/build/outputs/apk/debug/app-debug.apk`

---

## First-Launch Setup

1. Open **HookForwarder** on your Android device.
2. Enter your HTTPS webhook endpoint (`https://finhook-ai.<subdomain>.workers.dev/webhook/ingest`).
3. Enter or generate a 256-bit **Webhook Secret** (must match `WEBHOOK_SECRET` on your worker) and tap **Save Encrypted**.
4. Grant **Notification Listener Access**, **Receive & Read SMS**, and optionally disable **Battery Optimization** from the Dashboard cards.
5. Tap **Send Test Webhook** to verify end-to-end signed delivery.
6. Select target apps in the **Apps** tab and configure SMS senders / exclude regex filters in **SMS & Filters**.

---

## License

This project is licensed under the [MIT License](LICENSE).
