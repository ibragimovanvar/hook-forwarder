package com.hookforwarder.app.network

import com.hookforwarder.app.data.model.IngestPayload
import com.hookforwarder.app.data.store.SecureConfigStore
import kotlinx.serialization.json.Json
import okhttp3.ConnectionSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

data class DeliveryOutcome(
  val success: Boolean,
  val httpStatusCode: Int?,
  val errorMessage: String?,
  val retryable: Boolean,
)

class WebhookClient {

  private val json = Json { encodeDefaults = true }

  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .followRedirects(false)
      .followSslRedirects(false)
      .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
      .build()

  fun send(url: String, secret: String, payload: IngestPayload): DeliveryOutcome {
    val cleanUrl = url.trim()
    val cleanSecret = secret.trim()

    if (!SecureConfigStore.isValidHttpsUrl(cleanUrl)) {
      return DeliveryOutcome(
        success = false,
        httpStatusCode = null,
        errorMessage = "Invalid or non-HTTPS webhook URL",
        retryable = false,
      )
    }

    if (cleanSecret.isEmpty()) {
      return DeliveryOutcome(
        success = false,
        httpStatusCode = null,
        errorMessage = "Webhook secret is not configured",
        retryable = false,
      )
    }

    val rawJsonBody = json.encodeToString(payload)
    val timestampSec = WebhookSigner.currentEpochSeconds()
    val signatureHex = WebhookSigner.computeHmacSha256Hex(cleanSecret, timestampSec, rawJsonBody)
    val signatureHeader = WebhookSigner.formatSignatureHeader(signatureHex)

    val requestBody = rawJsonBody.toRequestBody(JSON_MEDIA_TYPE)
    val request =
      Request.Builder()
        .url(cleanUrl)
        .post(requestBody)
        .header("Content-Type", "application/json")
        .header("X-Timestamp", timestampSec)
        .header("X-Signature", signatureHeader)
        .build()

    return try {
      client.newCall(request).execute().use { response ->
        val code = response.code
        if (response.isSuccessful) {
          DeliveryOutcome(
            success = true,
            httpStatusCode = code,
            errorMessage = null,
            retryable = false,
          )
        } else {
          val retryable = code == 408 || code == 429 || code in 500..599
          DeliveryOutcome(
            success = false,
            httpStatusCode = code,
            errorMessage = "HTTP $code ${response.message}".trim(),
            retryable = retryable,
          )
        }
      }
    } catch (e: IOException) {
      DeliveryOutcome(
        success = false,
        httpStatusCode = null,
        errorMessage = e.message?.take(120) ?: e.javaClass.simpleName,
        retryable = true,
      )
    } catch (e: Exception) {
      DeliveryOutcome(
        success = false,
        httpStatusCode = null,
        errorMessage = e.javaClass.simpleName,
        retryable = false,
      )
    }
  }

  companion object {
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  }
}
