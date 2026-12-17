package com.hookforwarder.app.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.workDataOf
import com.hookforwarder.app.data.model.IngestPayload
import java.util.concurrent.TimeUnit

object WorkScheduler {

  fun enqueueEvent(context: Context, payload: IngestPayload) {
    val constraints =
      Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    val inputData =
      workDataOf(
        WebhookWorker.KEY_TYPE to payload.type,
        WebhookWorker.KEY_SOURCE to payload.source,
        WebhookWorker.KEY_TITLE to payload.title,
        WebhookWorker.KEY_MESSAGE to payload.message,
        WebhookWorker.KEY_TIMESTAMP to payload.timestamp,
      )

    val workRequest =
      OneTimeWorkRequestBuilder<WebhookWorker>()
        .setConstraints(constraints)
        .setBackoffCriteria(
          BackoffPolicy.EXPONENTIAL,
          WorkRequest.MIN_BACKOFF_MILLIS,
          TimeUnit.MILLISECONDS,
        )
        .setInputData(inputData)
        .build()

    WorkManager.getInstance(context.applicationContext).enqueue(workRequest)
  }
}
