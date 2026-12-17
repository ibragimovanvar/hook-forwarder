package com.hookforwarder.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hookforwarder.app.HookForwarderApp
import com.hookforwarder.app.data.model.DeliveryLogEntry
import com.hookforwarder.app.data.model.IngestPayload
import java.util.UUID

class WebhookWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val type = inputData.getString(KEY_TYPE)?.takeIf { it.isNotBlank() } ?: return Result.failure()
    val source = inputData.getString(KEY_SOURCE)?.takeIf { it.isNotBlank() } ?: return Result.failure()
    val title = inputData.getString(KEY_TITLE).orEmpty()
    val message = inputData.getString(KEY_MESSAGE)?.takeIf { it.isNotBlank() } ?: return Result.failure()
    val timestamp = inputData.getLong(KEY_TIMESTAMP, System.currentTimeMillis())

    val container = HookForwarderApp.from(applicationContext)
    val url = container.secureConfigStore.getWebhookUrl()
    val secret = container.secureConfigStore.getWebhookSecret()

    val payload =
      IngestPayload(
        type = type,
        source = source,
        title = title,
        message = message,
        timestamp = timestamp,
      )

    val outcome = container.webhookClient.send(url = url, secret = secret, payload = payload)

    if (outcome.success) {
      container.settingsStore.appendLog(
        DeliveryLogEntry(
          id = UUID.randomUUID().toString(),
          type = type,
          source = source,
          timestamp = System.currentTimeMillis(),
          httpStatusCode = outcome.httpStatusCode,
          errorMessage = null,
        )
      )
      return Result.success()
    }

    val willRetry = outcome.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS
    if (!willRetry) {
      container.settingsStore.appendLog(
        DeliveryLogEntry(
          id = UUID.randomUUID().toString(),
          type = type,
          source = source,
          timestamp = System.currentTimeMillis(),
          httpStatusCode = outcome.httpStatusCode,
          errorMessage = outcome.errorMessage,
        )
      )
      return Result.failure()
    }

    return Result.retry()
  }

  companion object {
    const val KEY_TYPE = "type"
    const val KEY_SOURCE = "source"
    const val KEY_TITLE = "title"
    const val KEY_MESSAGE = "message"
    const val KEY_TIMESTAMP = "timestamp"
    private const val MAX_RETRY_ATTEMPTS = 5
  }
}
