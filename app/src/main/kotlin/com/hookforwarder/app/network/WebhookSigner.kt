package com.hookforwarder.app.network

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object WebhookSigner {

  private const val HMAC_ALGORITHM = "HmacSHA256"

  fun currentEpochSeconds(): String = (System.currentTimeMillis() / 1000L).toString()

  fun computeHmacSha256Hex(
    secret: String,
    timestampSec: String,
    rawJsonBody: String,
  ): String {
    val payloadToSign = "$timestampSec.$rawJsonBody"
    val mac = Mac.getInstance(HMAC_ALGORITHM)
    val keySpec = SecretKeySpec(secret.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM)
    mac.init(keySpec)
    val rawHmac = mac.doFinal(payloadToSign.toByteArray(Charsets.UTF_8))
    return rawHmac.joinToString("") { byte -> "%02x".format(byte) }
  }

  fun formatSignatureHeader(hexSignature: String): String = "sha256=$hexSignature"
}
