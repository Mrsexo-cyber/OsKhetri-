package com.example.data.repository

import com.example.core.comms.WhatsAppBusinessPlatformAdapter
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.local.AuditEventEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.GrowthCommsCashDao
import com.example.data.local.PermissionKey
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.SaleBillEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.TenantOperationsDao
import com.example.data.local.WhatsAppDeliveryStatus
import com.example.data.local.WhatsAppDispatchChannel
import com.example.data.local.WhatsAppMessageCategory
import com.example.data.local.WhatsAppMessageLogEntity
import com.example.data.local.WhatsAppTemplateEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.math.RoundingMode

data class DraftedWhatsAppMessage(
  val recipientType: String,
  val recipientId: String?,
  val recipientName: String,
  val recipientPhone: String,
  val consentVerified: Boolean,
  val category: WhatsAppMessageCategory,
  val body: String,
  val attachmentLabel: String = "",
)

class WhatsAppCommandRepository(
  private val growthDao: GrowthCommsCashDao,
  private val tenantDao: TenantOperationsDao,
  private val guard: TenantAuthorizationGuard,
  private val platformAdapter: WhatsAppBusinessPlatformAdapter,
) {
  fun observeTemplates(shopId: String): Flow<List<WhatsAppTemplateEntity>> =
    growthDao.observeWhatsAppTemplates(shopId)

  fun observeMessageLogs(shopId: String): Flow<List<WhatsAppMessageLogEntity>> =
    growthDao.observeWhatsAppLogs(shopId)

  suspend fun ensureDefaultTemplates(shopId: String) {
    val existing = growthDao.getWhatsAppTemplatesSnapshot(shopId)
    if (existing.isNotEmpty()) return
    val now = System.currentTimeMillis()
    val defaults = listOf(
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_bill",
        shopId = shopId,
        category = WhatsAppMessageCategory.DIGITAL_BILL.name,
        title = "Digital Bill Receipt",
        bodyTemplate = "Namaste {{customer_name}}, thank you for shopping at {{shop_name}}! Bill {{bill_number}} Total: {{bill_total}}. Items: {{items}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_pdf",
        shopId = shopId,
        category = WhatsAppMessageCategory.PDF_INVOICE.name,
        title = "PDF GST Invoice",
        bodyTemplate = "Namaste {{customer_name}}, attached is your PDF invoice {{bill_number}} ({{bill_total}}) from {{shop_name}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_khata_stmt",
        shopId = shopId,
        category = WhatsAppMessageCategory.KHATA_STATEMENT.name,
        title = "Khata Statement Share",
        bodyTemplate = "Namaste {{customer_name}}, here is your updated Digital Khata statement from {{shop_name}}. Current balance: {{balance}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_pay_rem",
        shopId = shopId,
        category = WhatsAppMessageCategory.PAYMENT_REMINDER.name,
        title = "Polite Payment Reminder",
        bodyTemplate = "Namaste {{customer_name}}, gentle reminder from {{shop_name}}: your Khata balance of {{balance}} is pending. Please pay at your convenience via Cash or UPI {{upi_id}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_pay_ack",
        shopId = shopId,
        category = WhatsAppMessageCategory.PAYMENT_ACKNOWLEDGEMENT.name,
        title = "Payment Acknowledgement",
        bodyTemplate = "Dhanyavaad {{customer_name}}! Received your payment towards Khata at {{shop_name}}. Updated balance: {{balance}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_outstanding",
        shopId = shopId,
        category = WhatsAppMessageCategory.OUTSTANDING_BALANCE.name,
        title = "Outstanding Balance Notice",
        bodyTemplate = "Namaste {{customer_name}}, your current outstanding Khata balance with {{shop_name}} is {{balance}}. Reply if you need an itemized PDF ledger.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_cust_reorder",
        shopId = shopId,
        category = WhatsAppMessageCategory.REORDER_REQUEST.name,
        title = "Monthly Ration Reorder Request",
        bodyTemplate = "Namaste {{customer_name}}, ready for your monthly grocery refill at {{shop_name}}? Reply with your list or confirm {{items}} for quick doorstep packing!",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_repeat",
        shopId = shopId,
        category = WhatsAppMessageCategory.REPEAT_PURCHASE.name,
        title = "Repeat Purchase Reminder",
        bodyTemplate = "Namaste {{customer_name}}, your usual staples ({{items}}) are freshly stocked at {{shop_name}}. Order on WhatsApp for priority pickup!",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_inactive",
        shopId = shopId,
        category = WhatsAppMessageCategory.INACTIVE_FOLLOWUP.name,
        title = "We Miss You Follow-Up",
        bodyTemplate = "Namaste {{customer_name}}, we haven't seen you at {{shop_name}} recently! Use code {{offer_code}} on your next visit for special member savings.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_promo",
        shopId = shopId,
        category = WhatsAppMessageCategory.PROMOTION.name,
        title = "Weekend Ration Combo Offer",
        bodyTemplate = "Special offer at {{shop_name}}! Enjoy fresh arrivals on Atta, Cooking Oil & Pulses. Valid in-store for {{customer_name}}.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_festival",
        shopId = shopId,
        category = WhatsAppMessageCategory.FESTIVAL_GREETING.name,
        title = "Festival Greeting",
        bodyTemplate = "Warm festive wishes to {{customer_name}} and family from {{shop_name}}! Wishing you health, joy, and prosperity.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_product_launch",
        shopId = shopId,
        category = WhatsAppMessageCategory.PRODUCT_ANNOUNCEMENT.name,
        title = "New Product Arrival",
        bodyTemplate = "Fresh stock alert at {{shop_name}}! {{items}} now available at counter prices. Message us to reserve your pack!",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_sup_po",
        shopId = shopId,
        category = WhatsAppMessageCategory.SUPPLIER_PO.name,
        title = "Supplier Purchase Order",
        bodyTemplate = "Namaste {{supplier_name}}, please process Purchase Order {{po_number}} from {{shop_name}} (Est. {{bill_total}}). Items: {{items}}. Kindly confirm dispatch.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_tpl_${shopId}_sup_pay",
        shopId = shopId,
        category = WhatsAppMessageCategory.SUPPLIER_PAYMENT.name,
        title = "Supplier Payment Confirmation",
        bodyTemplate = "Namaste {{supplier_name}}, {{shop_name}} has settled {{bill_total}}. Remaining balance on ledger: {{balance}}. Please confirm receipt.",
        isQuickReply = false,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_qr_${shopId}_ready",
        shopId = shopId,
        category = WhatsAppMessageCategory.QUICK_REPLY.name,
        title = "Order Packed & Ready",
        bodyTemplate = "Namaste {{customer_name}}, your Kirana order from {{shop_name}} is packed and ready for pickup/delivery!",
        isQuickReply = true,
        updatedAt = now,
      ),
      WhatsAppTemplateEntity(
        id = "wa_qr_${shopId}_upi",
        shopId = shopId,
        category = WhatsAppMessageCategory.QUICK_REPLY.name,
        title = "Share UPI ID",
        bodyTemplate = "Namaste {{customer_name}}, please pay to {{shop_name}} UPI ID: {{upi_id}} and share the screenshot.",
        isQuickReply = true,
        updatedAt = now,
      ),
    )
    defaults.forEach { growthDao.upsertWhatsAppTemplate(it) }
  }

  suspend fun saveTemplate(
    actorUserId: String,
    shopId: String,
    category: WhatsAppMessageCategory,
    title: String,
    bodyTemplate: String,
    isQuickReply: Boolean,
    existingId: String? = null,
  ): Result<WhatsAppTemplateEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val cleanTitle = title.trim()
    val cleanBody = bodyTemplate.trim()
    require(cleanTitle.isNotBlank()) { "Template title is required." }
    require(cleanBody.isNotBlank()) { "Template message body cannot be empty." }
    val entity = WhatsAppTemplateEntity(
      id = existingId ?: IdGenerator.newUuid(),
      shopId = shopId,
      category = category.name,
      title = cleanTitle,
      bodyTemplate = cleanBody,
      isQuickReply = isQuickReply,
      updatedAt = System.currentTimeMillis(),
    )
    growthDao.upsertWhatsAppTemplate(entity)
    entity
  }

  suspend fun deleteTemplate(actorUserId: String, shopId: String, templateId: String): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    growthDao.deleteWhatsAppTemplate(shopId, templateId)
  }

  fun renderMessageForCustomer(
    templateBody: String,
    shopName: String,
    upiId: String,
    customer: CustomerEntity,
    latestBill: SaleBillEntity? = null,
    itemsSummary: String = "your regular Kirana items",
    offerCode: String = "KIRANA5",
  ): String {
    return templateBody
      .replace("{{customer_name}}", customer.name)
      .replace("{{shop_name}}", shopName)
      .replace("{{balance}}", formatRupeesAscii(customer.khataBalancePaise))
      .replace("{{upi_id}}", upiId.ifBlank { "at store counter" })
      .replace("{{bill_number}}", latestBill?.billNumber ?: "Recent Bill")
      .replace("{{bill_total}}", latestBill?.let { formatRupeesAscii(it.grandTotalPaise) } ?: "Rs.0.00")
      .replace("{{items}}", itemsSummary)
      .replace("{{offer_code}}", offerCode)
      .replace("{{supplier_name}}", "")
      .replace("{{po_number}}", "")
  }

  fun renderMessageForSupplier(
    templateBody: String,
    shopName: String,
    supplier: SupplierEntity,
    po: PurchaseOrderEntity? = null,
    itemsSummary: String = "assorted grocery stock",
    amountPaise: Long = po?.expectedTotalPaise ?: supplier.outstandingDuePaise,
  ): String {
    return templateBody
      .replace("{{supplier_name}}", supplier.name)
      .replace("{{shop_name}}", shopName)
      .replace("{{po_number}}", po?.poNumber ?: "PO-NEW")
      .replace("{{bill_total}}", formatRupeesAscii(amountPaise))
      .replace("{{balance}}", formatRupeesAscii(supplier.outstandingDuePaise))
      .replace("{{items}}", itemsSummary)
      .replace("{{customer_name}}", supplier.name)
      .replace("{{upi_id}}", "")
      .replace("{{bill_number}}", po?.poNumber ?: "")
      .replace("{{offer_code}}", "")
  }

  /**
   * Prepares & logs a merchant-approved dispatch.
   * Respects customer opt-outs strictly and NEVER reports PROVIDER_CONFIRMED
   * unless the official WhatsApp Business Platform API adapter explicitly confirms delivery.
   */
  suspend fun recordMerchantApprovedDispatch(
    actorUserId: String,
    shopId: String,
    recipientType: String, // "CUSTOMER" or "SUPPLIER"
    recipientId: String?,
    recipientName: String,
    recipientPhone: String,
    consentVerified: Boolean,
    merchantApproved: Boolean,
    category: WhatsAppMessageCategory,
    messageBody: String,
    channel: WhatsAppDispatchChannel,
    attachmentLabel: String = "",
  ): Result<WhatsAppMessageLogEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val now = System.currentTimeMillis()
    val cleanBody = messageBody.trim()
    require(cleanBody.isNotEmpty()) { "Message text cannot be empty." }
    require(merchantApproved) { "Merchant manual approval is required before dispatching any message." }

    if (recipientType == "CUSTOMER" && !consentVerified) {
      val blockedLog = WhatsAppMessageLogEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        recipientType = recipientType,
        recipientId = recipientId,
        recipientName = recipientName,
        recipientPhone = recipientPhone,
        category = category.name,
        messageBody = cleanBody,
        attachmentLabel = attachmentLabel,
        channel = channel.name,
        deliveryStatus = WhatsAppDeliveryStatus.BLOCKED_OPT_OUT.name,
        consentVerified = false,
        merchantApproved = true,
        providerMessageId = null,
        actorUserId = actorUserId,
        createdAt = now,
      )
      growthDao.insertWhatsAppLog(blockedLog)
      throw IllegalStateException("$recipientName has opted out of WhatsApp messages. Dispatch blocked.")
    }

    var finalStatus = WhatsAppDeliveryStatus.HANDED_OFF_UNVERIFIED
    var providerMsgId: String? = null

    if (channel == WhatsAppDispatchChannel.WHATSAPP_BUSINESS_API) {
      val apiResult = platformAdapter.sendTemplateMessage(
        phoneE164 = recipientPhone,
        templateName = category.name.lowercase(),
        renderedBody = cleanBody,
      )
      if (!apiResult.accepted) {
        throw IllegalStateException(apiResult.error ?: "WhatsApp Business API unavailable.")
      }
      finalStatus = apiResult.deliveryStatus
      providerMsgId = apiResult.providerMessageId
    }

    val log = WhatsAppMessageLogEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      recipientType = recipientType,
      recipientId = recipientId,
      recipientName = recipientName,
      recipientPhone = recipientPhone,
      category = category.name,
      messageBody = cleanBody,
      attachmentLabel = attachmentLabel,
      channel = channel.name,
      deliveryStatus = finalStatus.name,
      consentVerified = consentVerified,
      merchantApproved = true,
      providerMessageId = providerMsgId,
      actorUserId = actorUserId,
      createdAt = now,
    )
    growthDao.insertWhatsAppLog(log)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "WHATSAPP_MESSAGE_DISPATCHED",
        entityType = "whatsapp_message",
        entityId = log.id,
        summary = "${category.label} to $recipientName via ${channel.label} (${finalStatus.label})",
        createdAt = now,
      ),
    )
    log
  }

  private fun formatRupeesAscii(paise: Long): String {
    val bd = BigDecimal(paise).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
    return "Rs.${bd.toPlainString()}"
  }
}
