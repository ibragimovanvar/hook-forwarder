package com.hookforwarder.app

import android.app.Application
import android.content.Context
import com.hookforwarder.app.data.store.SecureConfigStore
import com.hookforwarder.app.data.store.SettingsStore
import com.hookforwarder.app.network.WebhookClient

class HookForwarderApp : Application() {

  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(applicationContext)
  }

  companion object {
    fun from(context: Context): AppContainer {
      val app = context.applicationContext as HookForwarderApp
      return app.container
    }
  }
}

class AppContainer(context: Context) {
  val secureConfigStore: SecureConfigStore by lazy { SecureConfigStore(context) }
  val settingsStore: SettingsStore by lazy { SettingsStore(context) }
  val webhookClient: WebhookClient by lazy { WebhookClient() }
}
