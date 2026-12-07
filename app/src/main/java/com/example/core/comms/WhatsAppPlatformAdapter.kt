package com.example.core.comms

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.WhatsAppDeliveryStatus
import java.io.File

data class WhatsAppProviderDispatchResult(
  val accepted: Boolean,
  val deliveryStatus: WhatsAppDeliveryStatus,
  val providerMessageId: String? = null,
  val error: String? = null,
)

/**
 * Adapter interface for future official WhatsApp Business Cloud API integration.
 * Initial Android build uses merchant-approved deep links and Android Share Sheet
 * via UnconfiguredWhatsAppBusinessApiAdapter until Cloud API credentials are provisioned.
 */
interface WhatsAppBusinessPlatformAdapter {
  val isProviderConfigured: Boolean

  suspend fun sendTemplateMessage(
    phoneE164: String,
    templateName: String,
    renderedBody: String,
  ): WhatsAppProviderDispatchResult

  suspend fun checkDeliveryStatus(providerMessageId: String): WhatsAppDeliveryStatus
}

class UnconfiguredWhatsAppBusinessApiAdapter : WhatsAppBusinessPlatformAdapter {
  override val isProviderConfigured: Boolean = false

  override suspend fun sendTemplateMessage(
    phoneE164: String,
    templateName: String,
    renderedBody: String,
  ): WhatsAppProviderDispatchResult {
    return WhatsAppProviderDispatchResult(
      accepted = false,
      deliveryStatus = WhatsAppDeliveryStatus.DRAFTED,
      providerMessageId = null,
      error = "Official WhatsApp Business Platform API is not configured. Use merchant-approved WhatsApp deep link or Android Share.",
    )
  }

  override suspend fun checkDeliveryStatus(providerMessageId: String): WhatsAppDeliveryStatus {
    return WhatsAppDeliveryStatus.HANDED_OFF_UNVERIFIED
  }
}

object WhatsAppIntentHelper {
  fun normalizeIndiaE164Digits(rawPhone: String): String {
    val digits = rawPhone.filter { it.isDigit() }
    return when {
      digits.length == 10 -> "91$digits"
      digits.length == 12 && digits.startsWith("91") -> digits
      digits.length > 10 -> "91${digits.takeLast(10)}"
      else -> digits
    }
  }

  fun buildWaMeUri(phone: String, message: String): Uri {
    val normalized = normalizeIndiaE164Digits(phone)
    val encodedText = Uri.encode(message)
    return Uri.parse("https://wa.me/$normalized?text=$encodedText")
  }

  fun buildWhatsAppDeepLinkIntent(phone: String, message: String): Intent {
    return Intent(Intent.ACTION_VIEW, buildWaMeUri(phone, message))
  }

  fun buildShareTextIntent(subject: String, message: String): Intent {
    return Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, subject)
      putExtra(Intent.EXTRA_TEXT, message)
    }
  }

  fun buildSharePdfIntent(
    context: Context,
    pdfFile: File,
    subject: String,
    message: String,
  ): Intent {
    val contentUri = FileProvider.getUriForFile(
      context,
      "${context.packageName}.fileprovider",
      pdfFile,
    )
    return Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_SUBJECT, subject)
      putExtra(Intent.EXTRA_TEXT, message)
      putExtra(Intent.EXTRA_STREAM, contentUri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
  }
}
