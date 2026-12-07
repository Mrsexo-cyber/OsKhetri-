package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "whatsapp_templates",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["category"]),
  ],
)
data class WhatsAppTemplateEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val category: String,
  val title: String,
  @ColumnInfo(name = "body_template") val bodyTemplate: String,
  @ColumnInfo(name = "is_quick_reply") val isQuickReply: Boolean = false,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "whatsapp_message_logs",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["recipient_id"]),
    Index(value = ["created_at"]),
  ],
)
data class WhatsAppMessageLogEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "recipient_type") val recipientType: String, // CUSTOMER or SUPPLIER
  @ColumnInfo(name = "recipient_id") val recipientId: String?,
  @ColumnInfo(name = "recipient_name") val recipientName: String,
  @ColumnInfo(name = "recipient_phone") val recipientPhone: String,
  val category: String,
  @ColumnInfo(name = "message_body") val messageBody: String,
  @ColumnInfo(name = "attachment_label") val attachmentLabel: String = "",
  val channel: String,
  @ColumnInfo(name = "delivery_status") val deliveryStatus: String,
  @ColumnInfo(name = "consent_verified") val consentVerified: Boolean,
  @ColumnInfo(name = "merchant_approved") val merchantApproved: Boolean = true,
  @ColumnInfo(name = "provider_message_id") val providerMessageId: String? = null,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "customer_reward_offers",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["customer_id"]),
  ],
)
data class CustomerRewardOfferEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "customer_id") val customerId: String,
  @ColumnInfo(name = "customer_name") val customerName: String,
  @ColumnInfo(name = "entry_kind") val entryKind: String, // POINTS_EARN, POINTS_REDEEM, OFFER
  @ColumnInfo(name = "points_delta") val pointsDelta: Int = 0,
  val title: String,
  @ColumnInfo(name = "offer_code") val offerCode: String = "",
  @ColumnInfo(name = "discount_percent_bps") val discountPercentBps: Int = 0,
  @ColumnInfo(name = "min_spend_paise") val minSpendPaise: Long = 0L,
  @ColumnInfo(name = "is_redeemed") val isRedeemed: Boolean = false,
  @ColumnInfo(name = "expires_at") val expiresAt: Long? = null,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "cash_drawer_sessions",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["shop_id", "business_date"], unique = true),
  ],
)
data class CashDrawerSessionEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "business_date") val businessDate: String,
  @ColumnInfo(name = "opening_cash_paise") val openingCashPaise: Long,
  @ColumnInfo(name = "expected_closing_cash_paise") val expectedClosingCashPaise: Long = 0L,
  @ColumnInfo(name = "counted_closing_cash_paise") val countedClosingCashPaise: Long? = null,
  @ColumnInfo(name = "discrepancy_paise") val discrepancyPaise: Long = 0L,
  val status: String = "OPEN", // OPEN or CLOSED
  val notes: String = "",
  @ColumnInfo(name = "opened_by_user_id") val openedByUserId: String,
  @ColumnInfo(name = "closed_by_user_id") val closedByUserId: String? = null,
  @ColumnInfo(name = "opened_at") val openedAt: Long,
  @ColumnInfo(name = "closed_at") val closedAt: Long? = null,
)

@Entity(
  tableName = "cash_ledger_entries",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["drawer_session_id"]),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class CashLedgerEntryEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "drawer_session_id") val drawerSessionId: String? = null,
  val kind: String, // CashMovementKind.name
  val category: String,
  @ColumnInfo(name = "payment_mode") val paymentMode: String = "CASH",
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "reference_number") val referenceNumber: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  val notes: String = "",
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)
