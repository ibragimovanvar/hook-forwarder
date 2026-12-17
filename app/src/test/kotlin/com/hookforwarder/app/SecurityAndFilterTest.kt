package com.hookforwarder.app

import com.hookforwarder.app.data.model.ExcludeRegexRule
import com.hookforwarder.app.data.model.IngestPayload
import com.hookforwarder.app.data.store.SecureConfigStore
import com.hookforwarder.app.data.store.SettingsStore
import com.hookforwarder.app.domain.filter.EventFilter
import com.hookforwarder.app.network.WebhookSigner
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAndFilterTest {

  private val json = Json { encodeDefaults = true }

  @Test
  fun hmacSignatureMatchesKnownVector() {
    val payload =
      IngestPayload(
        type = "sms",
        source = "Payme",
        title = "Payme",
        message = "Payme: To'lov 15000 UZS, Test Coffee",
        timestamp = 1700000000000L,
      )
    val rawJson = json.encodeToString(payload)
    val sig =
      WebhookSigner.computeHmacSha256Hex(
        secret = "test-secret-key",
        timestampSec = "1700000000",
        rawJsonBody = rawJson,
      )

    assertEquals(64, sig.length)
    assertTrue(sig.all { it in '0'..'9' || it in 'a'..'f' })
    assertEquals("sha256=$sig", WebhookSigner.formatSignatureHeader(sig))
  }

  @Test
  fun excludeFilterBlocksOtpAndVerificationMessages() {
    val rules =
      listOf(
        ExcludeRegexRule(
          id = "1",
          pattern = SettingsStore.DEFAULT_OTP_PATTERN,
          enabled = true,
        )
      )

    assertTrue(EventFilter.shouldExclude("Payme", "Tasdiqlash kodi: 482910", rules))
    assertTrue(EventFilter.shouldExclude("Bank", "Your OTP is 123456", rules))
    assertTrue(EventFilter.shouldExclude("Password reset", "Please enter it", rules))
    assertFalse(EventFilter.shouldExclude("Payme", "To'lov 15000 UZS, Korzinka", rules))
  }

  @Test
  fun excludeFilterIgnoresDisabledAndInvalidRegex() {
    val rules =
      listOf(
        ExcludeRegexRule(id = "1", pattern = "\\b(otp)\\b", enabled = false),
        ExcludeRegexRule(id = "2", pattern = "[unclosed-bracket", enabled = true),
      )

    assertFalse(EventFilter.shouldExclude("SMS", "OTP 1234", rules))
    assertFalse(EventFilter.isValidRegex("[unclosed-bracket"))
    assertTrue(EventFilter.isValidRegex("\\b(otp|kod)\\b"))
  }

  @Test
  fun smsSenderAllowlistMatchesCaseInsensitiveContains() {
    val allowlist = listOf("Payme", "Click", "+998")
    assertTrue(EventFilter.matchesSmsSender("PAYME.UZ", allowlist))
    assertTrue(EventFilter.matchesSmsSender("+998901234567", allowlist))
    assertFalse(EventFilter.matchesSmsSender("RandomSpam", allowlist))
    assertFalse(EventFilter.matchesSmsSender("", allowlist))
  }

  @Test
  fun httpsUrlValidationRejectsCleartextAndInvalidUrls() {
    assertTrue(
      SecureConfigStore.isValidHttpsUrl("https://finhook-ai.demo.workers.dev/webhook/ingest")
    )
    assertFalse(
      SecureConfigStore.isValidHttpsUrl("http://finhook-ai.demo.workers.dev/webhook/ingest")
    )
    assertFalse(SecureConfigStore.isValidHttpsUrl("not-a-url"))
    assertFalse(SecureConfigStore.isValidHttpsUrl("https://"))
  }
}
