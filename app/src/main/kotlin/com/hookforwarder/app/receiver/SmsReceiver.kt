package com.hookforwarder.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.hookforwarder.app.HookForwarderApp
import com.hookforwarder.app.data.model.IngestPayload
import com.hookforwarder.app.domain.filter.EventFilter
import com.hookforwarder.app.worker.WorkScheduler

class SmsReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

    val appContext = context.applicationContext
    val container = HookForwarderApp.from(appContext)
    val settings = container.settingsStore
    if (!settings.isForwardingEnabled()) return

    val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if (messages.isNullOrEmpty()) return

    val grouped = linkedMapOf<String, SmsAccumulator>()
    for (sms in messages) {
      val sender =
        (sms.originatingAddress ?: sms.displayOriginatingAddress)?.trim().orEmpty()
      if (sender.isEmpty()) continue
      val bodyPart = sms.messageBody.orEmpty()
      val ts = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
      val acc = grouped.getOrPut(sender) { SmsAccumulator(timestamp = ts) }
      acc.body.append(bodyPart)
    }

    val smsAllowlist = settings.getAllowedSmsSenders()
    val excludeRules = settings.getExcludeRules()

    for ((sender, acc) in grouped) {
      val fullMessage = acc.body.toString().trim()
      if (fullMessage.isEmpty()) continue
      if (!EventFilter.matchesSmsSender(sender, smsAllowlist)) continue
      if (EventFilter.shouldExclude(sender, fullMessage, excludeRules)) continue

      WorkScheduler.enqueueEvent(
        context = appContext,
        payload =
          IngestPayload(
            type = TYPE_SMS,
            source = sender,
            title = sender,
            message = fullMessage,
            timestamp = acc.timestamp,
          ),
      )
    }
  }

  private data class SmsAccumulator(
    val timestamp: Long,
    val body: StringBuilder = StringBuilder(),
  )

  companion object {
    private const val TYPE_SMS = "sms"
  }
}
