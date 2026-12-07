package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Shared verified product catalog — contains ONLY public catalog attributes.
 * Shop purchase costs, selling prices, margins, stock quantities, and customer ledgers
 * are strictly excluded from this table.
 */
@Entity(
  tableName = "shared_barcode_catalog",
  indices = [
    Index(value = ["barcode"]),
    Index(value = ["status"]),
    Index(value = ["normalized_dedup_key"]),
  ],
)
data class SharedBarcodeCatalogEntity(
  @PrimaryKey val id: String,
  val barcode: String,
  @ColumnInfo(name = "product_name") val productName: String,
  val brand: String,
  val category: String,
  @ColumnInfo(name = "pack_size") val packSize: String,
  @ColumnInfo(name = "variant_label") val variantLabel: String,
  val unit: String = "pcs",
  @ColumnInfo(name = "image_uri") val imageUri: String = "",
  @ColumnInfo(name = "mrp_paise") val mrpPaise: Long,
  @ColumnInfo(name = "regional_names_json") val regionalNamesJson: String = "{}",
  @ColumnInfo(name = "normalized_dedup_key") val normalizedDedupKey: String,
  val status: String = SharedCatalogStatus.PENDING_MODERATION.name,
  @ColumnInfo(name = "catalog_version") val catalogVersion: Int = 1,
  @ColumnInfo(name = "contributed_by_shop_id") val contributedByShopId: String,
  @ColumnInfo(name = "contributed_by_user_id") val contributedByUserId: String,
  @ColumnInfo(name = "verified_by_user_id") val verifiedByUserId: String? = null,
  @ColumnInfo(name = "moderation_notes") val moderationNotes: String = "",
  @ColumnInfo(name = "duplicate_of_id") val duplicateOfId: String? = null,
  @ColumnInfo(name = "cached_offline") val cachedOffline: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * Server-synced directory of opted-in Kirana stores, wholesalers, and distributors.
 * Populated strictly from verified server/backend queries — never fabricated locally.
 */
@Entity(
  tableName = "network_merchant_profiles",
  indices = [
    Index(value = ["shop_code"], unique = true),
    Index(value = ["node_type"]),
    Index(value = ["city"]),
  ],
)
data class NetworkMerchantProfileEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String?,
  @ColumnInfo(name = "shop_code") val shopCode: String,
  @ColumnInfo(name = "business_name") val businessName: String,
  @ColumnInfo(name = "node_type") val nodeType: String = NetworkNodeType.KIRANA.name,
  val city: String,
  val state: String,
  val pincode: String = "",
  @ColumnInfo(name = "distance_km") val distanceKm: Double? = null,
  @ColumnInfo(name = "opt_in_stock_visible") val optInStockVisible: Boolean = false,
  @ColumnInfo(name = "opt_in_stock_summary") val optInStockSummary: String = "",
  @ColumnInfo(name = "delivery_supported") val deliverySupported: Boolean = false,
  @ColumnInfo(name = "reputation_score_bps") val reputationScoreBps: Int = 0,
  @ColumnInfo(name = "verified_tx_count") val verifiedTxCount: Int = 0,
  @ColumnInfo(name = "source_mode") val sourceMode: String = "SERVER_SYNCED",
  @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long,
)

/**
 * Dual-shop approved Kirana-to-Kirana stock exchange transaction.
 * Both requesterApproved and providerApproved must be true before completion.
 */
@Entity(
  tableName = "network_stock_exchanges",
  indices = [
    Index(value = ["requester_shop_id"]),
    Index(value = ["provider_shop_id"]),
    Index(value = ["reference_number"], unique = true),
  ],
)
data class NetworkStockExchangeEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "requester_shop_id") val requesterShopId: String,
  @ColumnInfo(name = "requester_shop_name") val requesterShopName: String,
  @ColumnInfo(name = "provider_shop_id") val providerShopId: String,
  @ColumnInfo(name = "provider_shop_name") val providerShopName: String,
  val barcode: String = "",
  @ColumnInfo(name = "product_name") val productName: String,
  val unit: String = "pcs",
  @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
  @ColumnInfo(name = "agreed_unit_cost_paise") val agreedUnitCostPaise: Long,
  @ColumnInfo(name = "requester_approved") val requesterApproved: Boolean = true,
  @ColumnInfo(name = "provider_approved") val providerApproved: Boolean = false,
  val status: String = StockExchangeStatus.REQUESTED.name,
  @ColumnInfo(name = "delivery_mode") val deliveryMode: String = "SELF_PICKUP",
  @ColumnInfo(name = "delivery_eta_notes") val deliveryEtaNotes: String = "",
  @ColumnInfo(name = "delivery_status") val deliveryStatus: String = "PENDING",
  @ColumnInfo(name = "reference_number") val referenceNumber: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "network_messages",
  indices = [
    Index(value = ["sender_shop_id"]),
    Index(value = ["recipient_shop_id"]),
    Index(value = ["created_at"]),
  ],
)
data class NetworkMessageEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "sender_shop_id") val senderShopId: String,
  @ColumnInfo(name = "sender_name") val senderName: String,
  @ColumnInfo(name = "recipient_shop_id") val recipientShopId: String,
  @ColumnInfo(name = "recipient_name") val recipientName: String,
  @ColumnInfo(name = "exchange_id") val exchangeId: String? = null,
  @ColumnInfo(name = "message_body") val messageBody: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "group_purchase_pools",
  indices = [
    Index(value = ["pool_code"], unique = true),
    Index(value = ["city"]),
    Index(value = ["status"]),
  ],
)
data class GroupPurchasePoolEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "pool_code") val poolCode: String,
  @ColumnInfo(name = "lead_shop_id") val leadShopId: String,
  @ColumnInfo(name = "lead_shop_name") val leadShopName: String,
  @ColumnInfo(name = "distributor_name") val distributorName: String,
  @ColumnInfo(name = "product_name") val productName: String,
  val barcode: String = "",
  val unit: String = "pcs",
  @ColumnInfo(name = "target_qty_milli") val targetQtyMilli: Long,
  @ColumnInfo(name = "pledged_qty_milli") val pledgedQtyMilli: Long,
  @ColumnInfo(name = "pool_unit_price_paise") val poolUnitPricePaise: Long,
  val city: String,
  val status: String = GroupPoolStatus.OPEN.name,
  @ColumnInfo(name = "closes_at") val closesAt: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "group_purchase_pledges",
  indices = [
    Index(value = ["pool_id"]),
    Index(value = ["shop_id"]),
  ],
)
data class GroupPurchasePledgeEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "pool_id") val poolId: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "shop_name") val shopName: String,
  @ColumnInfo(name = "qty_milli") val qtyMilli: Long,
  val approved: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "approval_requests",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["status"]),
  ],
)
data class ApprovalRequestEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "requested_by_user_id") val requestedByUserId: String,
  @ColumnInfo(name = "requested_by_name") val requestedByName: String,
  @ColumnInfo(name = "action_type") val actionType: String,
  @ColumnInfo(name = "entity_id") val entityId: String? = null,
  val summary: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long = 0L,
  val status: String = ApprovalStatus.PENDING.name,
  @ColumnInfo(name = "reviewed_by_user_id") val reviewedByUserId: String? = null,
  @ColumnInfo(name = "review_notes") val reviewNotes: String = "",
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "reviewed_at") val reviewedAt: Long? = null,
)

@Entity(
  tableName = "subscription_payments",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["order_id"], unique = true),
    Index(value = ["webhook_event_id"]),
  ],
)
data class SubscriptionPaymentEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "order_id") val orderId: String,
  @ColumnInfo(name = "payment_id") val paymentId: String? = null,
  @ColumnInfo(name = "provider_name") val providerName: String,
  @ColumnInfo(name = "payment_method") val paymentMethod: String = "UPI",
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  val currency: String = "INR",
  val status: String = SubscriptionPaymentStatus.CREATED.name,
  @ColumnInfo(name = "receipt_number") val receiptNumber: String = "",
  @ColumnInfo(name = "webhook_signature_verified") val webhookSignatureVerified: Boolean = false,
  @ColumnInfo(name = "webhook_event_id") val webhookEventId: String? = null,
  @ColumnInfo(name = "refund_id") val refundId: String? = null,
  @ColumnInfo(name = "refund_amount_paise") val refundAmountPaise: Long = 0L,
  @ColumnInfo(name = "refund_reason") val refundReason: String = "",
  val reconciled: Boolean = false,
  @ColumnInfo(name = "failure_reason") val failureReason: String = "",
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
