package com.example.data.repository

import com.example.core.network.BackendSyncResult
import com.example.core.network.KiranaNetworkBackendAdapter
import com.example.core.network.NetworkStockQuote
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.local.AuditEventEntity
import com.example.data.local.GroupPoolStatus
import com.example.data.local.GroupPurchasePledgeEntity
import com.example.data.local.GroupPurchasePoolEntity
import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkMessageEntity
import com.example.data.local.NetworkNodeType
import com.example.data.local.NetworkStockExchangeEntity
import com.example.data.local.Part4NetworkGovernanceDao
import com.example.data.local.PermissionKey
import com.example.data.local.ProductEntity
import com.example.data.local.RbacShopDao
import com.example.data.local.ShopEntity
import com.example.data.local.StockExchangeStatus
import com.example.data.local.TenantOperationsDao
import kotlinx.coroutines.flow.Flow

data class AggregatedDemandItem(
  val productName: String,
  val barcode: String,
  val localLowStockGapMilli: Long,
  val activeGroupPoolDemandMilli: Long,
  val totalSuggestedBatchMilli: Long,
)

class KiranaNetworkRepository(
  private val part4Dao: Part4NetworkGovernanceDao,
  private val rbacDao: RbacShopDao,
  private val tenantDao: TenantOperationsDao,
  private val guard: TenantAuthorizationGuard,
  private val backendAdapter: KiranaNetworkBackendAdapter,
) {
  fun observeNetworkMerchants(): Flow<List<NetworkMerchantProfileEntity>> = part4Dao.observeNetworkMerchants()
  fun observeExchangesForShop(shopId: String): Flow<List<NetworkStockExchangeEntity>> = part4Dao.observeExchangesForShop(shopId)
  fun observeMessagesForShop(shopId: String): Flow<List<NetworkMessageEntity>> = part4Dao.observeMessagesForShop(shopId)
  fun observeGroupPools(): Flow<List<GroupPurchasePoolEntity>> = part4Dao.observeGroupPools()
  fun observeGroupPledges(): Flow<List<GroupPurchasePledgeEntity>> = part4Dao.observeGroupPledges()

  fun isBackendConfigured(): Boolean = backendAdapter.isServerConfigured

  suspend fun updateShopNetworkOptIn(
    actorUserId: String,
    shopId: String,
    discoverable: Boolean,
    shareStockAvailability: Boolean,
    serviceRadiusKm: Int,
    deliveryAvailable: Boolean,
    optInStockSummary: String = "",
  ): Result<ShopEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.SHOP_MANAGE)
    val shop = rbacDao.findShopById(shopId) ?: throw IllegalStateException("Store not found.")
    val now = System.currentTimeMillis()
    val updated = shop.copy(
      networkDiscoverable = discoverable,
      shareStockAvailability = shareStockAvailability && discoverable,
      serviceRadiusKm = serviceRadiusKm.coerceIn(1, 50),
      deliveryAvailable = deliveryAvailable,
      updatedAt = now,
    )
    rbacDao.updateShop(updated)
    if (discoverable && backendAdapter.isServerConfigured) {
      val syncRes = backendAdapter.registerOptInStore(updated, optInStockSummary)
      if (syncRes is BackendSyncResult.Success) {
        part4Dao.upsertNetworkMerchant(syncRes.data)
      }
    }
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "NETWORK_OPT_IN_UPDATED",
        entityType = "shop",
        entityId = shopId,
        summary = "Network discoverable=$discoverable, opt-in stock=${updated.shareStockAvailability}",
        createdAt = now,
      ),
    )
    updated
  }

  /**
   * Queries ONLY the server-backed adapter. Never invents fake nearby merchants or availability.
   */
  suspend fun syncDirectoryFromBackend(
    actorUserId: String,
    shopId: String,
    city: String,
    state: String,
    radiusKm: Int,
  ): BackendSyncResult<List<NetworkMerchantProfileEntity>> {
    guard.authorize(actorUserId, shopId)
    return when (val result = backendAdapter.fetchParticipatingNodes(city, state, radiusKm, includeDistributors = true)) {
      is BackendSyncResult.Success -> {
        part4Dao.upsertNetworkMerchants(result.data)
        result
      }
      is BackendSyncResult.BackendNotConfigured -> result
      is BackendSyncResult.Failure -> result
    }
  }

  suspend fun queryLiveOptInAvailability(
    actorUserId: String,
    shopId: String,
    query: String,
    city: String,
  ): BackendSyncResult<List<NetworkStockQuote>> {
    guard.authorize(actorUserId, shopId)
    return backendAdapter.queryOptInStockAvailability(query, city)
  }

  /**
   * Initiates a shop-to-shop stock exchange request.
   * Requires explicit dual-shop approval before settlement; never auto-approves the partner shop.
   */
  suspend fun requestStockExchange(
    actorUserId: String,
    requesterShopId: String,
    providerShopId: String,
    providerShopName: String,
    barcode: String,
    productName: String,
    unit: String,
    qtyMilli: Long,
    agreedUnitCostPaise: Long,
    deliveryMode: String = "SELF_PICKUP",
    deliveryEtaNotes: String = "",
  ): Result<NetworkStockExchangeEntity> = runCatching {
    guard.authorize(actorUserId, requesterShopId, PermissionKey.INVENTORY_WRITE)
    require(requesterShopId != providerShopId) { "Select a partner store different from the requesting store." }
    require(qtyMilli > 0L) { "Exchange quantity must be greater than zero." }
    require(agreedUnitCostPaise >= 0L) { "Unit cost cannot be negative." }
    require(productName.trim().length >= 2) { "Product name is required." }

    val requester = rbacDao.findShopById(requesterShopId) ?: throw IllegalStateException("Requesting store not found.")
    val now = System.currentTimeMillis()
    val exchange = NetworkStockExchangeEntity(
      id = IdGenerator.newUuid(),
      requesterShopId = requesterShopId,
      requesterShopName = requester.name,
      providerShopId = providerShopId,
      providerShopName = providerShopName.trim(),
      barcode = barcode.trim(),
      productName = productName.trim(),
      unit = unit.trim().ifEmpty { "pcs" },
      qtyMilli = qtyMilli,
      agreedUnitCostPaise = agreedUnitCostPaise,
      requesterApproved = true,
      providerApproved = false,
      status = StockExchangeStatus.REQUESTED.name,
      deliveryMode = deliveryMode.trim().ifEmpty { "SELF_PICKUP" },
      deliveryEtaNotes = deliveryEtaNotes.trim(),
      deliveryStatus = "PENDING",
      referenceNumber = IdGenerator.newReferenceNumber("EXC"),
      createdAt = now,
      updatedAt = now,
    )
    part4Dao.upsertExchange(exchange)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = requesterShopId,
        actorUserId = actorUserId,
        action = "STOCK_EXCHANGE_REQUESTED",
        entityType = "network_stock_exchange",
        entityId = exchange.id,
        summary = "Requested ${exchange.productName} from ${exchange.providerShopName} (${exchange.referenceNumber})",
        createdAt = now,
      ),
    )
    exchange
  }

  /**
   * Enforces strict two-party approval:
   * - Only a member of requesterShopId OR providerShopId may approve/reject their side.
   * - Neither shop can flip the other shop's approval flag.
   * - Status reaches BOTH_APPROVED_COMPLETED only when BOTH requesterApproved and providerApproved are true.
   */
  suspend fun respondToStockExchange(
    actorUserId: String,
    actingShopId: String,
    exchangeId: String,
    approve: Boolean,
    deliveryEtaNotes: String = "",
  ): Result<NetworkStockExchangeEntity> = runCatching {
    guard.authorize(actorUserId, actingShopId, PermissionKey.INVENTORY_WRITE)
    val existing = part4Dao.findExchange(exchangeId)
      ?: throw IllegalArgumentException("Stock exchange record not found.")
    if (existing.status == StockExchangeStatus.REJECTED.name || existing.status == StockExchangeStatus.CANCELLED.name) {
      throw IllegalStateException("Closed exchange cannot be modified.")
    }

    val isRequester = actingShopId == existing.requesterShopId
    val isProvider = actingShopId == existing.providerShopId
    if (!isRequester && !isProvider) {
      throw SecurityException("Access denied: acting store is not a party to exchange ${existing.referenceNumber}.")
    }

    val now = System.currentTimeMillis()
    val nextRequesterApproved = if (isRequester) approve else existing.requesterApproved
    val nextProviderApproved = if (isProvider) approve else existing.providerApproved

    val nextStatus = when {
      !approve -> StockExchangeStatus.REJECTED.name
      nextRequesterApproved && nextProviderApproved -> StockExchangeStatus.BOTH_APPROVED_COMPLETED.name
      nextProviderApproved -> StockExchangeStatus.PROVIDER_APPROVED.name
      else -> StockExchangeStatus.REQUESTER_APPROVED.name
    }

    val updated = existing.copy(
      requesterApproved = nextRequesterApproved,
      providerApproved = nextProviderApproved,
      status = nextStatus,
      deliveryEtaNotes = if (deliveryEtaNotes.isNotBlank()) deliveryEtaNotes.trim() else existing.deliveryEtaNotes,
      deliveryStatus = if (nextStatus == StockExchangeStatus.BOTH_APPROVED_COMPLETED.name) "SCHEDULED" else existing.deliveryStatus,
      updatedAt = now,
    )
    part4Dao.upsertExchange(updated)

    if (nextStatus == StockExchangeStatus.BOTH_APPROVED_COMPLETED.name) {
      // Increment verified transaction reputation ONLY from completed two-party exchanges
      listOf(existing.requesterShopId, existing.providerShopId).forEach { sid ->
        part4Dao.findNetworkMerchantByShopId(sid)?.let { prof ->
          val nextTx = prof.verifiedTxCount + 1
          val nextRep = (prof.reputationScoreBps + 50).coerceAtMost(500)
          part4Dao.upsertNetworkMerchant(prof.copy(verifiedTxCount = nextTx, reputationScoreBps = nextRep, lastSyncedAt = now))
        }
      }
    }

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = actingShopId,
        actorUserId = actorUserId,
        action = if (approve) "STOCK_EXCHANGE_APPROVED" else "STOCK_EXCHANGE_REJECTED",
        entityType = "network_stock_exchange",
        entityId = updated.id,
        summary = "${updated.referenceNumber} status -> ${updated.status}",
        createdAt = now,
      ),
    )
    updated
  }

  suspend fun updateExchangeDeliveryStatus(
    actorUserId: String,
    actingShopId: String,
    exchangeId: String,
    deliveryStatus: String,
    etaNotes: String,
  ): Result<NetworkStockExchangeEntity> = runCatching {
    guard.authorize(actorUserId, actingShopId, PermissionKey.INVENTORY_WRITE)
    val existing = part4Dao.findExchange(exchangeId)
      ?: throw IllegalArgumentException("Exchange not found.")
    require(actingShopId == existing.requesterShopId || actingShopId == existing.providerShopId) {
      "Not a participant in exchange ${existing.referenceNumber}."
    }
    require(existing.status == StockExchangeStatus.BOTH_APPROVED_COMPLETED.name) {
      "Delivery coordination requires approval from both participating stores first."
    }
    val updated = existing.copy(
      deliveryStatus = deliveryStatus.trim().uppercase(),
      deliveryEtaNotes = etaNotes.trim().ifEmpty { existing.deliveryEtaNotes },
      updatedAt = System.currentTimeMillis(),
    )
    part4Dao.upsertExchange(updated)
    updated
  }

  suspend fun sendMerchantMessage(
    actorUserId: String,
    senderShopId: String,
    recipientShopId: String,
    recipientName: String,
    body: String,
    exchangeId: String? = null,
  ): Result<NetworkMessageEntity> = runCatching {
    guard.authorize(actorUserId, senderShopId)
    val cleanBody = body.trim()
    require(cleanBody.isNotEmpty()) { "Message cannot be empty." }
    val senderShop = rbacDao.findShopById(senderShopId) ?: throw IllegalStateException("Store not found.")
    val msg = NetworkMessageEntity(
      id = IdGenerator.newUuid(),
      senderShopId = senderShopId,
      senderName = senderShop.name,
      recipientShopId = recipientShopId,
      recipientName = recipientName.trim(),
      exchangeId = exchangeId,
      messageBody = cleanBody,
      createdAt = System.currentTimeMillis(),
    )
    part4Dao.insertNetworkMessage(msg)
    msg
  }

  suspend fun createGroupPurchasePool(
    actorUserId: String,
    shopId: String,
    distributorName: String,
    productName: String,
    barcode: String,
    unit: String,
    targetQtyMilli: Long,
    initialPledgeMilli: Long,
    poolUnitPricePaise: Long,
    city: String,
    durationDays: Int = 5,
  ): Result<GroupPurchasePoolEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    require(productName.trim().length >= 2 && distributorName.trim().length >= 2) {
      "Product and distributor names are required."
    }
    require(targetQtyMilli > 0L && initialPledgeMilli in 1L..targetQtyMilli) {
      "Initial pledge must be positive and within target pool quantity."
    }
    require(poolUnitPricePaise > 0L) { "Pool unit price must be positive." }
    val shop = rbacDao.findShopById(shopId) ?: throw IllegalStateException("Store not found.")
    val now = System.currentTimeMillis()
    val pool = GroupPurchasePoolEntity(
      id = IdGenerator.newUuid(),
      poolCode = IdGenerator.newReferenceNumber("GRP"),
      leadShopId = shopId,
      leadShopName = shop.name,
      distributorName = distributorName.trim(),
      productName = productName.trim(),
      barcode = barcode.trim(),
      unit = unit.trim().ifEmpty { "pcs" },
      targetQtyMilli = targetQtyMilli,
      pledgedQtyMilli = initialPledgeMilli,
      poolUnitPricePaise = poolUnitPricePaise,
      city = city.trim().ifEmpty { shop.city },
      status = GroupPoolStatus.OPEN.name,
      closesAt = now + durationDays.coerceIn(1, 30) * 86_400_000L,
      createdAt = now,
      updatedAt = now,
    )
    part4Dao.upsertGroupPool(pool)
    part4Dao.upsertGroupPledge(
      GroupPurchasePledgeEntity(
        id = IdGenerator.newUuid(),
        poolId = pool.id,
        shopId = shopId,
        shopName = shop.name,
        qtyMilli = initialPledgeMilli,
        approved = true,
        createdAt = now,
      ),
    )
    pool
  }

  suspend fun pledgeToGroupPool(
    actorUserId: String,
    shopId: String,
    poolId: String,
    qtyMilli: Long,
  ): Result<GroupPurchasePoolEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    require(qtyMilli > 0L) { "Pledge quantity must be positive." }
    val pool = part4Dao.findGroupPool(poolId) ?: throw IllegalArgumentException("Group pool not found.")
    require(pool.status == GroupPoolStatus.OPEN.name) { "Pool ${pool.poolCode} is no longer open for pledges." }
    val shop = rbacDao.findShopById(shopId) ?: throw IllegalStateException("Store not found.")
    val now = System.currentTimeMillis()
    part4Dao.upsertGroupPledge(
      GroupPurchasePledgeEntity(
        id = IdGenerator.newUuid(),
        poolId = pool.id,
        shopId = shopId,
        shopName = shop.name,
        qtyMilli = qtyMilli,
        approved = true,
        createdAt = now,
      ),
    )
    val nextTotal = pool.pledgedQtyMilli + qtyMilli
    val nextStatus = if (nextTotal >= pool.targetQtyMilli) GroupPoolStatus.LOCKED_ORDERED.name else GroupPoolStatus.OPEN.name
    val updated = pool.copy(pledgedQtyMilli = nextTotal, status = nextStatus, updatedAt = now)
    part4Dao.upsertGroupPool(updated)
    updated
  }

  fun computeAggregatedDemand(
    localProducts: List<ProductEntity>,
    pools: List<GroupPurchasePoolEntity>,
  ): List<AggregatedDemandItem> {
    val map = linkedMapOf<String, AggregatedDemandItem>()
    for (p in localProducts) {
      if (p.stockQty <= p.reorderLevel) {
        val gapMilli = (((p.reorderLevel * 2.0) - p.stockQty).coerceAtLeast(1.0) * 1000.0).toLong()
        val key = p.barcode.ifBlank { p.name.lowercase() }
        val prev = map[key]
        map[key] = AggregatedDemandItem(
          productName = p.name,
          barcode = p.barcode,
          localLowStockGapMilli = (prev?.localLowStockGapMilli ?: 0L) + gapMilli,
          activeGroupPoolDemandMilli = prev?.activeGroupPoolDemandMilli ?: 0L,
          totalSuggestedBatchMilli = (prev?.localLowStockGapMilli ?: 0L) + gapMilli + (prev?.activeGroupPoolDemandMilli ?: 0L),
        )
      }
    }
    for (pool in pools.filter { it.status == GroupPoolStatus.OPEN.name }) {
      val key = pool.barcode.ifBlank { pool.productName.lowercase() }
      val prev = map[key]
      val localGap = prev?.localLowStockGapMilli ?: 0L
      val poolDemand = (prev?.activeGroupPoolDemandMilli ?: 0L) + pool.pledgedQtyMilli
      map[key] = AggregatedDemandItem(
        productName = prev?.productName ?: pool.productName,
        barcode = pool.barcode,
        localLowStockGapMilli = localGap,
        activeGroupPoolDemandMilli = poolDemand,
        totalSuggestedBatchMilli = localGap + poolDemand,
      )
    }
    return map.values.sortedByDescending { it.totalSuggestedBatchMilli }
  }
}
