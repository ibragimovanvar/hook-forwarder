package com.hookforwarder.app.data.model

import kotlinx.serialization.Serializable

@Serializable
data class IngestPayload(
  val type: String,
  val source: String,
  val title: String,
  val message: String,
  val timestamp: Long,
)

@Serializable
data class ExcludeRegexRule(
  val id: String,
  val pattern: String,
  val enabled: Boolean = true,
)

@Serializable
data class DeliveryLogEntry(
  val id: String,
  val type: String,
  val source: String,
  val timestamp: Long,
  val httpStatusCode: Int? = null,
  val errorMessage: String? = null,
) {
  val isSuccess: Boolean
    get() = httpStatusCode != null && httpStatusCode in 200..299
}

data class InstalledAppInfo(
  val packageName: String,
  val appName: String,
  val isSystemApp: Boolean,
)
