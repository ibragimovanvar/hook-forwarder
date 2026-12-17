package com.hookforwarder.app.data.store

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.SecureRandom

class SecureConfigStore(context: Context) {

  private val prefs: SharedPreferences by lazy {
    val masterKey =
      MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    EncryptedSharedPreferences.create(
      context.applicationContext,
      PREFS_FILE,
      masterKey,
      EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
      EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
  }

  fun getWebhookUrl(): String = prefs.getString(KEY_WEBHOOK_URL, "").orEmpty()

  fun setWebhookUrl(url: String) {
    prefs.edit().putString(KEY_WEBHOOK_URL, url.trim()).apply()
  }

  fun getWebhookSecret(): String = prefs.getString(KEY_WEBHOOK_SECRET, "").orEmpty()

  fun setWebhookSecret(secret: String) {
    prefs.edit().putString(KEY_WEBHOOK_SECRET, secret.trim()).apply()
  }

  companion object {
    private const val PREFS_FILE = "hookforwarder_secure_prefs"
    private const val KEY_WEBHOOK_URL = "webhook_url"
    private const val KEY_WEBHOOK_SECRET = "webhook_secret"

    fun isValidHttpsUrl(rawUrl: String): Boolean {
      val trimmed = rawUrl.trim()
      if (!trimmed.startsWith("https://", ignoreCase = true)) return false
      val parsed = trimmed.toHttpUrlOrNull() ?: return false
      return parsed.isHttps && parsed.host.isNotBlank()
    }

    fun generateRandomSecret(byteLength: Int = 32): String {
      val bytes = ByteArray(byteLength)
      SecureRandom().nextBytes(bytes)
      return bytes.joinToString("") { "%02x".format(it) }
    }
  }
}
