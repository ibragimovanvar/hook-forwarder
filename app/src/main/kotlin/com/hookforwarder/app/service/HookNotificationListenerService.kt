package com.hookforwarder.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hookforwarder.app.HookForwarderApp
import com.hookforwarder.app.data.model.IngestPayload
import com.hookforwarder.app.domain.filter.EventFilter
import com.hookforwarder.app.worker.WorkScheduler

class HookNotificationListenerService : NotificationListenerService() {

  private val recentLock = Any()
  private val recentKeys = ArrayDeque<String>(MAX_RECENT_CACHE)

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    val pkg = sbn.packageName ?: return
    if (pkg == applicationContext.packageName) return

    val notification = sbn.notification ?: return
    val flags = notification.flags

    if (sbn.isOngoing) return
    if ((flags and Notification.FLAG_ONGOING_EVENT) != 0) return
    if ((flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return
    if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

    val container = HookForwarderApp.from(applicationContext)
    val settings = container.settingsStore
    if (!settings.isForwardingEnabled()) return
    if (pkg !in settings.getAllowedApps()) return

    val extras = notification.extras ?: return
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
    val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    val text = bigText.ifEmpty { normalText }
    if (text.isBlank()) return

    val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    val appName = resolveAppName(pkg)
    val title = rawTitle.ifEmpty { appName }
    val timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

    val dedupKey = "${sbn.key}|$timestamp|${text.hashCode()}"
    if (isDuplicateAndRecord(dedupKey)) return

    if (EventFilter.shouldExclude(title, text, settings.getExcludeRules())) {
      return
    }

    WorkScheduler.enqueueEvent(
      context = applicationContext,
      payload =
        IngestPayload(
          type = TYPE_NOTIFICATION,
          source = pkg,
          title = title,
          message = text,
          timestamp = timestamp,
        ),
    )
  }

  private fun resolveAppName(pkg: String): String =
    try {
      val appInfo = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(appInfo).toString().ifBlank { pkg }
    } catch (_: Exception) {
      pkg
    }

  private fun isDuplicateAndRecord(key: String): Boolean = synchronized(recentLock) {
    if (recentKeys.contains(key)) return true
    if (recentKeys.size >= MAX_RECENT_CACHE) {
      recentKeys.removeFirst()
    }
    recentKeys.addLast(key)
    false
  }

  companion object {
    private const val TYPE_NOTIFICATION = "notification"
    private const val MAX_RECENT_CACHE = 32
  }
}
