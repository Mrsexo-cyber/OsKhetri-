package com.example.data.repository

import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.local.AuditEventEntity
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.GrowthCommsCashDao
import com.example.data.local.PermissionKey
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import kotlinx.coroutines.flow.Flow

class CustomerGrowthRepository(
  private val growthDao: GrowthCommsCashDao,
  private val tenantDao: TenantOperationsDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeRewardsAndOffers(shopId: String): Flow<List<CustomerRewardOfferEntity>> =
    growthDao.observeCustomerRewards(shopId)

  suspend fun grantOrRedeemLoyaltyPoints(
    actorUserId: String,
    shopId: String,
    customerId: String,
    pointsDelta: Int,
    reason: String,
  ): Result<CustomerRewardOfferEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    require(pointsDelta != 0) { "Points delta must be non-zero." }
    val customer = tenantDao.findCustomer(shopId, customerId)
      ?: throw IllegalArgumentException("Customer not found.")
    val nextPoints = (customer.loyaltyPoints + pointsDelta).coerceAtLeast(0)
    if (pointsDelta < 0 && customer.loyaltyPoints + pointsDelta < 0) {
      throw IllegalArgumentException("Customer only has ${customer.loyaltyPoints} loyalty points available.")
    }
    val now = System.currentTimeMillis()
    tenantDao.upsertCustomer(
      customer.copy(
        loyaltyPoints = nextPoints,
        syncStatus = SyncStatus.PENDING.name,
        updatedAt = now,
      ),
    )
    val record = CustomerRewardOfferEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      customerId = customer.id,
      customerName = customer.name,
      entryKind = if (pointsDelta > 0) "POINTS_EARN" else "POINTS_REDEEM",
      pointsDelta = pointsDelta,
      title = reason.trim().ifEmpty { if (pointsDelta > 0) "Loyalty Bonus" else "Points Redeemed" },
      actorUserId = actorUserId,
      createdAt = now,
    )
    growthDao.upsertCustomerRewardOffer(record)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = if (pointsDelta > 0) "LOYALTY_POINTS_EARNED" else "LOYALTY_POINTS_REDEEMED",
        entityType = "customer",
        entityId = customer.id,
        summary = "${customer.name}: ${if (pointsDelta > 0) "+$pointsDelta" else "$pointsDelta"} pts (${record.title})",
        createdAt = now,
      ),
    )
    record
  }

  suspend fun createCustomerOffer(
    actorUserId: String,
    shopId: String,
    customerId: String,
    title: String,
    offerCode: String,
    discountPercentBps: Int,
    minSpendPaise: Long,
    validDays: Int = 14,
  ): Result<CustomerRewardOfferEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val customer = tenantDao.findCustomer(shopId, customerId)
      ?: throw IllegalArgumentException("Customer not found.")
    require(title.isNotBlank()) { "Offer title is required." }
    val now = System.currentTimeMillis()
    val cleanCode = offerCode.trim().uppercase().ifEmpty {
      "OK${(100..999).random()}"
    }
    val offer = CustomerRewardOfferEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      customerId = customer.id,
      customerName = customer.name,
      entryKind = "OFFER",
      pointsDelta = 0,
      title = title.trim(),
      offerCode = cleanCode,
      discountPercentBps = discountPercentBps.coerceIn(0, 5_000),
      minSpendPaise = minSpendPaise.coerceAtLeast(0L),
      isRedeemed = false,
      expiresAt = now + validDays.coerceAtLeast(1) * 24L * 60L * 60L * 1000L,
      actorUserId = actorUserId,
      createdAt = now,
    )
    growthDao.upsertCustomerRewardOffer(offer)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "CUSTOMER_OFFER_CREATED",
        entityType = "customer",
        entityId = customer.id,
        summary = "Created offer ${offer.offerCode} (${offer.title}) for ${customer.name}",
        createdAt = now,
      ),
    )
    offer
  }

  suspend fun markOfferRedeemed(
    actorUserId: String,
    shopId: String,
    offer: CustomerRewardOfferEntity,
  ): Result<CustomerRewardOfferEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val updated = offer.copy(isRedeemed = true)
    growthDao.upsertCustomerRewardOffer(updated)
    updated
  }
}
