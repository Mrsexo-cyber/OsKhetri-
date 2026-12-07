package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface Part4NetworkGovernanceDao {
  // --- Universal Shared Barcode Intelligence Network (Offline Cache + Moderation) ---
  @Query("SELECT * FROM shared_barcode_catalog ORDER BY updated_at DESC")
  fun observeSharedCatalog(): Flow<List<SharedBarcodeCatalogEntity>>

  @Query("SELECT * FROM shared_barcode_catalog ORDER BY updated_at DESC")
  suspend fun getSharedCatalogSnapshot(): List<SharedBarcodeCatalogEntity>

  @Query("SELECT * FROM shared_barcode_catalog WHERE barcode = :barcode")
  suspend fun findCatalogByBarcode(barcode: String): List<SharedBarcodeCatalogEntity>

  @Query("SELECT * FROM shared_barcode_catalog WHERE normalized_dedup_key = :dedupKey LIMIT 1")
  suspend fun findCatalogByDedupKey(dedupKey: String): SharedBarcodeCatalogEntity?

  @Query("SELECT * FROM shared_barcode_catalog WHERE id = :id LIMIT 1")
  suspend fun findCatalogEntry(id: String): SharedBarcodeCatalogEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSharedCatalogEntry(entry: SharedBarcodeCatalogEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSharedCatalogBatch(entries: List<SharedBarcodeCatalogEntity>)

  // --- Kirana-to-Kirana Network Directory (Server-Synced) ---
  @Query("SELECT * FROM network_merchant_profiles ORDER BY reputation_score_bps DESC, business_name ASC")
  fun observeNetworkMerchants(): Flow<List<NetworkMerchantProfileEntity>>

  @Query("SELECT * FROM network_merchant_profiles ORDER BY reputation_score_bps DESC")
  suspend fun getNetworkMerchantsSnapshot(): List<NetworkMerchantProfileEntity>

  @Query("SELECT * FROM network_merchant_profiles WHERE id = :id LIMIT 1")
  suspend fun findNetworkMerchant(id: String): NetworkMerchantProfileEntity?

  @Query("SELECT * FROM network_merchant_profiles WHERE shop_id = :shopId LIMIT 1")
  suspend fun findNetworkMerchantByShopId(shopId: String): NetworkMerchantProfileEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNetworkMerchant(profile: NetworkMerchantProfileEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertNetworkMerchants(profiles: List<NetworkMerchantProfileEntity>)

  // --- Shop-to-Shop Stock Exchanges (Dual-Approval Required) ---
  @Query(
    """
    SELECT * FROM network_stock_exchanges
    WHERE requester_shop_id = :shopId OR provider_shop_id = :shopId
    ORDER BY updated_at DESC
    """,
  )
  fun observeExchangesForShop(shopId: String): Flow<List<NetworkStockExchangeEntity>>

  @Query(
    """
    SELECT * FROM network_stock_exchanges
    WHERE requester_shop_id = :shopId OR provider_shop_id = :shopId
    ORDER BY updated_at DESC
    """,
  )
  suspend fun getExchangesSnapshot(shopId: String): List<NetworkStockExchangeEntity>

  @Query("SELECT * FROM network_stock_exchanges WHERE id = :exchangeId LIMIT 1")
  suspend fun findExchange(exchangeId: String): NetworkStockExchangeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertExchange(exchange: NetworkStockExchangeEntity)

  // --- Merchant Messaging ---
  @Query(
    """
    SELECT * FROM network_messages
    WHERE sender_shop_id = :shopId OR recipient_shop_id = :shopId
    ORDER BY created_at DESC
    """,
  )
  fun observeMessagesForShop(shopId: String): Flow<List<NetworkMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNetworkMessage(message: NetworkMessageEntity)

  // --- Group Purchasing & Aggregated Demand ---
  @Query("SELECT * FROM group_purchase_pools ORDER BY updated_at DESC")
  fun observeGroupPools(): Flow<List<GroupPurchasePoolEntity>>

  @Query("SELECT * FROM group_purchase_pools WHERE id = :poolId LIMIT 1")
  suspend fun findGroupPool(poolId: String): GroupPurchasePoolEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGroupPool(pool: GroupPurchasePoolEntity)

  @Query("SELECT * FROM group_purchase_pledges ORDER BY created_at DESC")
  fun observeGroupPledges(): Flow<List<GroupPurchasePledgeEntity>>

  @Query("SELECT * FROM group_purchase_pledges WHERE pool_id = :poolId")
  suspend fun getPledgesForPool(poolId: String): List<GroupPurchasePledgeEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertGroupPledge(pledge: GroupPurchasePledgeEntity)

  // --- Multi-Store Approval Workflows ---
  @Query("SELECT * FROM approval_requests WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeApprovalsForShop(shopId: String): Flow<List<ApprovalRequestEntity>>

  @Query("SELECT * FROM approval_requests WHERE id = :approvalId AND shop_id = :shopId LIMIT 1")
  suspend fun findApproval(shopId: String, approvalId: String): ApprovalRequestEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertApproval(approval: ApprovalRequestEntity)

  // --- Subscription Payments & Refunds ---
  @Query("SELECT * FROM subscription_payments WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observePaymentsForShop(shopId: String): Flow<List<SubscriptionPaymentEntity>>

  @Query("SELECT * FROM subscription_payments WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getPaymentsSnapshot(shopId: String): List<SubscriptionPaymentEntity>

  @Query("SELECT * FROM subscription_payments WHERE order_id = :orderId LIMIT 1")
  suspend fun findPaymentByOrderId(orderId: String): SubscriptionPaymentEntity?

  @Query("SELECT * FROM subscription_payments WHERE webhook_event_id = :eventId LIMIT 1")
  suspend fun findPaymentByWebhookEventId(eventId: String): SubscriptionPaymentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertPayment(payment: SubscriptionPaymentEntity)
}
