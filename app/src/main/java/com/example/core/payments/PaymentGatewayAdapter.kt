package com.example.core.payments

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object SubscriptionPricing {
  const val TRIAL_DAYS: Long = 30L
  const val ANNUAL_VALIDITY_DAYS: Long = 365L
  const val ANNUAL_AMOUNT_PAISE: Long = 29_900L // ₹299.00 flat annual, no auto-pay, no premium tiers
  const val CURRENCY_INR: String = "INR"
  val REMINDER_MILESTONE_DAYS = listOf(23, 27, 29, 30)
}

data class PaymentOrderInitResult(
  val accepted: Boolean,
  val providerName: String,
  val orderId: String,
  val amountPaise: Long,
  val currency: String,
  val upiIntentUri: String? = null,
  val checkoutUrl: String? = null,
  val error: String? = null,
)

data class ServerPaymentConfirmation(
  val verified: Boolean,
  val orderId: String,
  val paymentId: String?,
  val capturedAmountPaise: Long,
  val currency: String,
  val paymentMethod: String,
  val failureReason: String? = null,
)

data class GatewayRefundResult(
  val success: Boolean,
  val refundId: String?,
  val refundedPaise: Long,
  val error: String? = null,
)

/**
 * Cryptographic HMAC-SHA256 webhook signature verifier (constant-time equality).
 * Rejects empty, malformed, or tampered payloads so screenshots or client-forged JSON
 * can never activate a subscription.
 */
object SignedWebhookVerifier {
  fun computeHmacSha256Hex(payload: String, secret: String): String {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
  }

  fun verifySignature(payload: String, providedSignatureHex: String, secret: String): Boolean {
    if (payload.isBlank() || providedSignatureHex.isBlank() || secret.isBlank()) return false
    val expected = computeHmacSha256Hex(payload, secret).toByteArray(Charsets.UTF_8)
    val actual = providedSignatureHex.trim().lowercase().toByteArray(Charsets.UTF_8)
    return expected.size == actual.size && MessageDigest.isEqual(expected, actual)
  }
}

/**
 * Adapter interface for authorized Indian payment providers (e.g., Razorpay / Cashfree / PayU).
 * Enforces UPI/checkout initiation, signed webhook verification, server-side confirmation, and refunds.
 */
interface AuthorizedPaymentGatewayAdapter {
  val providerName: String
  val isLiveConfigured: Boolean

  suspend fun createAnnualOrder(
    shopId: String,
    shopName: String,
    receiptRef: String,
    preferredMethod: String,
  ): PaymentOrderInitResult

  fun verifyWebhookSignature(rawWebhookBody: String, signatureHeader: String): Boolean

  suspend fun confirmPaymentOnServer(
    orderId: String,
    paymentId: String,
  ): ServerPaymentConfirmation

  suspend fun issueRefund(
    paymentId: String,
    amountPaise: Long,
    reason: String,
  ): GatewayRefundResult
}

/**
 * Safe default adapter when payment provider secrets are not yet provisioned.
 * Explicitly reports unconfigured provider state rather than granting unverified activations.
 */
class UnconfiguredPaymentGatewayAdapter(
  override val providerName: String = "RAZORPAY_ADAPTER_UNCONFIGURED",
) : AuthorizedPaymentGatewayAdapter {
  override val isLiveConfigured: Boolean = false

  override suspend fun createAnnualOrder(
    shopId: String,
    shopName: String,
    receiptRef: String,
    preferredMethod: String,
  ): PaymentOrderInitResult {
    return PaymentOrderInitResult(
      accepted = false,
      providerName = providerName,
      orderId = "",
      amountPaise = SubscriptionPricing.ANNUAL_AMOUNT_PAISE,
      currency = SubscriptionPricing.CURRENCY_INR,
      error = "Authorized payment provider keys are not configured. Configure server PG credentials to initiate ₹299 checkout.",
    )
  }

  override fun verifyWebhookSignature(rawWebhookBody: String, signatureHeader: String): Boolean = false

  override suspend fun confirmPaymentOnServer(
    orderId: String,
    paymentId: String,
  ): ServerPaymentConfirmation {
    return ServerPaymentConfirmation(
      verified = false,
      orderId = orderId,
      paymentId = paymentId,
      capturedAmountPaise = 0L,
      currency = SubscriptionPricing.CURRENCY_INR,
      paymentMethod = "UNKNOWN",
      failureReason = "Payment gateway backend is not configured.",
    )
  }

  override suspend fun issueRefund(
    paymentId: String,
    amountPaise: Long,
    reason: String,
  ): GatewayRefundResult {
    return GatewayRefundResult(
      success = false,
      refundId = null,
      refundedPaise = 0L,
      error = "Payment gateway backend is not configured for live refunds.",
    )
  }
}
