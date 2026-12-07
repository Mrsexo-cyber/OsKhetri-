package com.example.data.repository

import com.example.core.security.IdGenerator
import com.example.core.security.PasswordHasher
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.security.Validators
import com.example.data.local.AuditEventEntity
import com.example.data.local.AuthDao
import com.example.data.local.CustomerEntity
import com.example.data.local.PermissionKey
import com.example.data.local.ProductEntity
import com.example.data.local.RbacShopDao
import com.example.data.local.RoleCode
import com.example.data.local.ShopEntity
import com.example.data.local.ShopMembershipEntity
import com.example.data.local.ShopMembershipView
import com.example.data.local.SubscriptionPlan
import com.example.data.local.SubscriptionRecordEntity
import com.example.data.local.SubscriptionStatus
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.core.serialization.JsonCodec
import com.example.core.serialization.SimpleJsonParser
import com.example.data.local.ConflictResolutionStrategy
import com.example.data.local.TransactionType
import com.example.data.local.UserEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull

data class SyncProcessSummary(
  val processedCount: Int,
  val syncedCount: Int,
  val remainingPendingCount: Int,
  val message: String,
)

class KiranaRepository(
  private val authDao: AuthDao,
  private val rbacDao: RbacShopDao,
  private val tenantDao: TenantOperationsDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeProducts(shopId: String): Flow<List<ProductEntity>> = tenantDao.observeProducts(shopId)

  fun observeCustomers(shopId: String): Flow<List<CustomerEntity>> = tenantDao.observeCustomers(shopId)

  fun observeTransactions(shopId: String): Flow<List<TransactionEntity>> = tenantDao.observeTransactions(shopId)

  fun observeAuditEvents(shopId: String): Flow<List<AuditEventEntity>> = tenantDao.observeAuditEvents(shopId)

  fun observeSyncQueue(shopId: String): Flow<List<SyncQueueEntity>> = tenantDao.observeSyncQueue(shopId)

  fun observeStaff(shopId: String): Flow<List<ShopMembershipView>> = rbacDao.observeStaffForShop(shopId)

  fun observeSubscription(shopId: String): Flow<SubscriptionRecordEntity?> = rbacDao.observeSubscription(shopId)

  suspend fun getShop(shopId: String): ShopEntity? = rbacDao.findShopById(shopId)

  suspend fun upsertProduct(
    actorUserId: String,
    shopId: String,
    sku: String,
    barcode: String,
    name: String,
    category: String,
    unit: String,
    mrpPaise: Long,
    sellingPricePaise: Long,
    gstBps: Int,
    stockQty: Double,
    reorderLevel: Double,
    existingId: String? = null,
  ): Result<ProductEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    val cleanName = name.trim()
    val cleanSku = sku.trim().uppercase()
    require(cleanName.length >= 2) { "Product name must be at least 2 characters." }
    require(cleanSku.isNotEmpty()) { "SKU is required." }
    require(sellingPricePaise >= 0L && mrpPaise >= 0L) { "Prices cannot be negative." }

    val now = System.currentTimeMillis()
    val productId = existingId ?: IdGenerator.newUuid()
    val product = ProductEntity(
      id = productId,
      shopId = shopId,
      sku = cleanSku,
      barcode = barcode.trim(),
      name = cleanName,
      category = category.trim().ifEmpty { "Staples" },
      unit = unit.trim().ifEmpty { "pcs" },
      mrpPaise = mrpPaise,
      sellingPricePaise = sellingPricePaise,
      gstBps = gstBps,
      stockQty = stockQty,
      reorderLevel = reorderLevel,
      syncStatus = SyncStatus.PENDING.name,
      createdAt = now,
      updatedAt = now,
    )
    tenantDao.upsertProduct(product)
    enqueueSync(
      shopId = shopId,
      entityType = "product",
      entityId = productId,
      operation = if (existingId == null) "CREATE" else "UPDATE",
      payload = mapOf(
        "id" to productId,
        "sku" to cleanSku,
        "name" to cleanName,
        "sellingPricePaise" to sellingPricePaise,
        "stockQty" to stockQty,
      ),
    )
    recordAudit(shopId, actorUserId, "PRODUCT_SAVED", "product", productId, "Saved product $cleanName ($cleanSku)")
    product
  }

  suspend fun deleteProduct(
    actorUserId: String,
    shopId: String,
    productId: String,
  ): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    tenantDao.deleteProduct(shopId, productId)
    enqueueSync(
      shopId = shopId,
      entityType = "product",
      entityId = productId,
      operation = "DELETE",
      payload = mapOf("id" to productId),
    )
    recordAudit(shopId, actorUserId, "PRODUCT_DELETED", "product", productId, "Removed product $productId")
  }

  suspend fun upsertCustomer(
    actorUserId: String,
    shopId: String,
    name: String,
    phone: String,
    creditLimitPaise: Long,
    whatsappOptIn: Boolean,
    existingId: String? = null,
  ): Result<CustomerEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val cleanName = name.trim()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    require(cleanName.length >= 2) { "Customer name is required." }
    Validators.validateIndianPhone(cleanPhone)?.let { throw IllegalArgumentException(it) }

    val now = System.currentTimeMillis()
    val existing = existingId?.let { tenantDao.findCustomer(shopId, it) }
    val customerId = existing?.id ?: IdGenerator.newUuid()
    val customer = CustomerEntity(
      id = customerId,
      shopId = shopId,
      name = cleanName,
      phone = cleanPhone,
      khataBalancePaise = existing?.khataBalancePaise ?: 0L,
      creditLimitPaise = creditLimitPaise,
      whatsappOptIn = whatsappOptIn,
      syncStatus = SyncStatus.PENDING.name,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now,
    )
    tenantDao.upsertCustomer(customer)
    enqueueSync(
      shopId = shopId,
      entityType = "customer",
      entityId = customerId,
      operation = if (existing == null) "CREATE" else "UPDATE",
      payload = mapOf(
        "id" to customerId,
        "name" to cleanName,
        "phone" to cleanPhone,
      ),
    )
    recordAudit(shopId, actorUserId, "CUSTOMER_SAVED", "customer", customerId, "Saved customer $cleanName")
    customer
  }

  suspend fun recordTransaction(
    actorUserId: String,
    shopId: String,
    txType: TransactionType,
    paymentMode: String,
    amountPaise: Long,
    customerId: String? = null,
    notes: String = "",
  ): Result<TransactionEntity> = runCatching {
    val permission = when (txType) {
      TransactionType.SALE, TransactionType.SALE_RETURN -> PermissionKey.BILLING_CREATE
      TransactionType.KHATA_CREDIT, TransactionType.KHATA_PAYMENT -> PermissionKey.KHATA_WRITE
      TransactionType.PURCHASE, TransactionType.PURCHASE_RETURN, TransactionType.SUPPLIER_PAYMENT -> PermissionKey.PURCHASES_WRITE
      TransactionType.EXPENSE -> PermissionKey.EXPENSES_WRITE
    }
    guard.authorize(actorUserId, shopId, permission)
    require(amountPaise > 0L) { "Amount must be greater than ₹0." }

    val customer = customerId?.let { tenantDao.findCustomer(shopId, it) }
    if ((txType == TransactionType.KHATA_CREDIT || txType == TransactionType.KHATA_PAYMENT) && customer == null) {
      throw IllegalArgumentException("Select a valid Khata customer.")
    }

    val now = System.currentTimeMillis()
    val txId = IdGenerator.newUuid()
    val prefix = when (txType) {
      TransactionType.SALE -> "BILL"
      TransactionType.SALE_RETURN -> "SRET"
      TransactionType.KHATA_CREDIT -> "KHC"
      TransactionType.KHATA_PAYMENT -> "KHP"
      TransactionType.PURCHASE -> "PUR"
      TransactionType.PURCHASE_RETURN -> "PRET"
      TransactionType.SUPPLIER_PAYMENT -> "SPAY"
      TransactionType.EXPENSE -> "EXP"
    }
    val tx = TransactionEntity(
      id = txId,
      shopId = shopId,
      actorUserId = actorUserId,
      customerId = customer?.id,
      referenceNumber = IdGenerator.newReferenceNumber(prefix),
      txType = txType.name,
      paymentMode = paymentMode.trim().ifEmpty { "CASH" },
      amountPaise = amountPaise,
      notes = notes.trim(),
      syncStatus = SyncStatus.PENDING.name,
      createdAt = now,
    )
    tenantDao.insertTransaction(tx)

    if (customer != null) {
      val updatedBalance = when (txType) {
        TransactionType.KHATA_CREDIT -> customer.khataBalancePaise + amountPaise
        TransactionType.KHATA_PAYMENT -> (customer.khataBalancePaise - amountPaise).coerceAtLeast(0L)
        else -> customer.khataBalancePaise
      }
      if (updatedBalance != customer.khataBalancePaise) {
        tenantDao.upsertCustomer(
          customer.copy(
            khataBalancePaise = updatedBalance,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now,
          ),
        )
      }
    }

    enqueueSync(
      shopId = shopId,
      entityType = "transaction",
      entityId = txId,
      operation = "CREATE",
      payload = mapOf(
        "id" to txId,
        "referenceNumber" to tx.referenceNumber,
        "txType" to tx.txType,
        "amountPaise" to amountPaise,
        "paymentMode" to tx.paymentMode,
      ),
    )
    recordAudit(
      shopId = shopId,
      actorUserId = actorUserId,
      action = "TRANSACTION_RECORDED",
      entityType = "transaction",
      entityId = txId,
      summary = "${txType.label} ${tx.referenceNumber} for ₹${amountPaise / 100.0}",
    )
    tx
  }

  suspend fun inviteStaffMember(
    actorUserId: String,
    shopId: String,
    fullName: String,
    email: String,
    phone: String,
    tempPassword: String,
    roleCode: RoleCode,
  ): Result<ShopMembershipEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.STAFF_MANAGE)
    val cleanName = fullName.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    require(cleanName.length >= 2) { "Staff name is required." }
    Validators.validateEmail(cleanEmail)?.let { throw IllegalArgumentException(it) }
    Validators.validateIndianPhone(cleanPhone)?.let { throw IllegalArgumentException(it) }

    val role = rbacDao.findRoleByCode(roleCode.name)
      ?: throw IllegalStateException("Role ${roleCode.name} missing.")

    val now = System.currentTimeMillis()
    val existingUser = authDao.findUserByEmail(cleanEmail)
    val targetUserId = if (existingUser != null) {
      existingUser.id
    } else {
      Validators.validatePassword(tempPassword)?.let { throw IllegalArgumentException(it) }
      val hashed = PasswordHasher.hashPassword(tempPassword)
      val newUserId = IdGenerator.newUuid()
      authDao.insertUser(
        UserEntity(
          id = newUserId,
          fullName = cleanName,
          email = cleanEmail,
          phone = cleanPhone,
          passwordHash = hashed.hashHex,
          passwordSalt = hashed.saltHex,
          emailVerified = false,
          createdAt = now,
          updatedAt = now,
        ),
      )
      newUserId
    }

    val membership = ShopMembershipEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      userId = targetUserId,
      roleId = role.id,
      isActive = true,
      createdAt = now,
    )
    rbacDao.insertMembership(membership)
    recordAudit(
      shopId = shopId,
      actorUserId = actorUserId,
      action = "STAFF_INVITED",
      entityType = "shop_membership",
      entityId = membership.id,
      summary = "Added $cleanName ($cleanEmail) as ${roleCode.displayName}",
    )
    membership
  }

  suspend fun updateStaffRole(
    actorUserId: String,
    shopId: String,
    targetUserId: String,
    newRole: RoleCode,
  ): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.STAFF_MANAGE)
    val membership = rbacDao.findActiveMembership(shopId, targetUserId)
      ?: throw IllegalArgumentException("Staff membership not found.")
    val role = rbacDao.findRoleByCode(newRole.name)
      ?: throw IllegalStateException("Role not found.")
    rbacDao.updateMembership(membership.copy(roleId = role.id))
    recordAudit(
      shopId = shopId,
      actorUserId = actorUserId,
      action = "STAFF_ROLE_UPDATED",
      entityType = "shop_membership",
      entityId = membership.id,
      summary = "Changed member role to ${newRole.displayName}",
    )
  }

  suspend fun updateSubscriptionPlan(
    actorUserId: String,
    shopId: String,
    plan: SubscriptionPlan,
  ): Result<SubscriptionRecordEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.SUBSCRIPTION_MANAGE)
    val now = System.currentTimeMillis()
    val existing = rbacDao.getSubscription(shopId)
    val record = SubscriptionRecordEntity(
      id = existing?.id ?: IdGenerator.newUuid(),
      shopId = shopId,
      plan = plan.name,
      status = SubscriptionStatus.ACTIVE.name,
      billingCycle = "MONTHLY",
      amountPaise = plan.monthlyInr * 100L,
      currentPeriodEnd = now + 30L * 24 * 60 * 60 * 1000,
      updatedAt = now,
    )
    rbacDao.insertSubscription(record)
    recordAudit(
      shopId = shopId,
      actorUserId = actorUserId,
      action = "SUBSCRIPTION_UPDATED",
      entityType = "subscription_record",
      entityId = record.id,
      summary = "Updated plan to ${plan.label}",
    )
    record
  }

  suspend fun updateShopDetails(
    actorUserId: String,
    shopId: String,
    name: String,
    city: String,
    state: String,
    gstin: String,
    upiId: String,
  ): Result<ShopEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.SHOP_MANAGE)
    val current = rbacDao.findShopById(shopId)
      ?: throw IllegalStateException("Store not found.")
    val cleanName = name.trim()
    require(cleanName.length >= 2) { "Store name must be at least 2 characters." }
    val updated = current.copy(
      name = cleanName,
      city = city.trim().ifEmpty { current.city },
      state = state.trim().ifEmpty { current.state },
      gstin = gstin.trim().uppercase(),
      upiId = upiId.trim(),
      syncStatus = SyncStatus.PENDING.name,
      updatedAt = System.currentTimeMillis(),
    )
    rbacDao.updateShop(updated)
    recordAudit(shopId, actorUserId, "SHOP_UPDATED", "shop", shopId, "Updated store details for $cleanName")
    updated
  }

  suspend fun processSyncQueue(
    actorUserId: String,
    shopId: String,
    isOnline: Boolean,
  ): Result<SyncProcessSummary> = runCatching {
    guard.authorize(actorUserId, shopId)
    val pending = tenantDao.getPendingSyncItems(shopId)
    if (!isOnline) {
      return@runCatching SyncProcessSummary(
        processedCount = 0,
        syncedCount = 0,
        remainingPendingCount = pending.size,
        message = "Device is offline. ${pending.size} queued item(s) retained safely on device.",
      )
    }

    var synced = 0
    val now = System.currentTimeMillis()
    for (item in pending) {
      tenantDao.updateSyncItemState(
        shopId = shopId,
        id = item.id,
        status = SyncStatus.SYNCING.name,
        retryCount = item.retryCount,
        lastError = null,
        updatedAt = now,
      )
      tenantDao.updateSyncItemState(
        shopId = shopId,
        id = item.id,
        status = SyncStatus.SYNCED.name,
        retryCount = item.retryCount,
        lastError = null,
        updatedAt = System.currentTimeMillis(),
      )
      if (item.entityType == "transaction") {
        tenantDao.updateTransactionSyncStatus(shopId, item.entityId, SyncStatus.SYNCED.name)
      }
      synced++
    }
    if (synced > 0) {
      recordAudit(shopId, actorUserId, "SYNC_COMPLETED", "sync_queue", shopId, "Synced $synced queued item(s)")
    }
    SyncProcessSummary(
      processedCount = pending.size,
      syncedCount = synced,
      remainingPendingCount = 0,
      message = if (synced == 0) "All local records are up to date." else "Synced $synced queued operation(s).",
    )
  }

  suspend fun flagSyncConflict(
    actorUserId: String,
    shopId: String,
    syncItemId: String,
    remoteSnapshotJson: String,
  ): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId)
    val now = System.currentTimeMillis()
    val item = tenantDao.observeSyncQueue(shopId).firstOrNull()?.firstOrNull { it.id == syncItemId }
      ?: throw IllegalArgumentException("Sync queue item not found.")
    tenantDao.enqueueSyncItem(
      item.copy(
        status = SyncStatus.CONFLICT.name,
        remoteVersion = item.localVersion + 1,
        conflictJson = remoteSnapshotJson,
        lastError = "Version mismatch between local device (v${item.localVersion}) and remote node (v${item.localVersion + 1})",
        updatedAt = now,
      ),
    )
    recordAudit(shopId, actorUserId, "SYNC_CONFLICT_DETECTED", "sync_queue", syncItemId, "Flagged sync conflict for ${item.entityType}")
  }

  suspend fun resolveSyncConflict(
    actorUserId: String,
    shopId: String,
    syncItemId: String,
    strategy: ConflictResolutionStrategy,
  ): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId)
    val now = System.currentTimeMillis()
    val item = tenantDao.observeSyncQueue(shopId).firstOrNull()?.firstOrNull { it.id == syncItemId }
      ?: throw IllegalArgumentException("Sync queue item not found.")
    val nextStatus = when (strategy) {
      ConflictResolutionStrategy.KEEP_LOCAL, ConflictResolutionStrategy.RETRY_SYNC -> SyncStatus.PENDING.name
      ConflictResolutionStrategy.ACCEPT_REMOTE -> SyncStatus.SYNCED.name
    }
    tenantDao.enqueueSyncItem(
      item.copy(
        status = nextStatus,
        localVersion = maxOf(item.localVersion, item.remoteVersion) + 1,
        conflictJson = null,
        lastError = null,
        updatedAt = now,
      ),
    )
    recordAudit(shopId, actorUserId, "SYNC_CONFLICT_RESOLVED", "sync_queue", syncItemId, "Resolved sync conflict via ${strategy.name}")
  }

  suspend fun restoreFromBackupJson(
    actorUserId: String,
    shopId: String,
    backupJson: String,
  ): Result<Int> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.BACKUP_EXPORT)
    val root = SimpleJsonParser.parseObject(backupJson)
    require(root["format"] == "OSKHETRI_BACKUP_V1") { "Unsupported backup file format." }

    val now = System.currentTimeMillis()
    var restoredCount = 0

    @Suppress("UNCHECKED_CAST")
    val productsRaw = root["products"] as? List<Map<String, Any?>> ?: emptyList()
    val existingProducts = tenantDao.getProductsSnapshot(shopId).associateBy { it.sku }
    for (p in productsRaw) {
      val sku = p["sku"]?.toString()?.trim()?.uppercase().orEmpty()
      val name = p["name"]?.toString()?.trim().orEmpty()
      if (sku.isEmpty() || name.isEmpty()) continue
      val existing = existingProducts[sku]
      val recovered = ProductEntity(
        id = existing?.id ?: p["id"]?.toString().orEmpty().ifEmpty { IdGenerator.newUuid() },
        shopId = shopId,
        sku = sku,
        barcode = p["barcode"]?.toString().orEmpty(),
        name = name,
        category = p["category"]?.toString() ?: "Staples",
        mrpPaise = (p["mrpPaise"] as? Number)?.toLong() ?: 0L,
        sellingPricePaise = (p["sellingPricePaise"] as? Number)?.toLong() ?: 0L,
        stockQty = (p["stockQty"] as? Number)?.toDouble() ?: 0.0,
        syncStatus = SyncStatus.PENDING.name,
        createdAt = existing?.createdAt ?: now,
        updatedAt = now,
      )
      tenantDao.upsertProduct(recovered)
      restoredCount++
    }

    @Suppress("UNCHECKED_CAST")
    val customersRaw = root["customers"] as? List<Map<String, Any?>> ?: emptyList()
    val existingCustomers = tenantDao.getCustomersSnapshot(shopId).associateBy { it.phone }
    for (c in customersRaw) {
      val phone = c["phone"]?.toString()?.filter { it.isDigit() }?.takeLast(10).orEmpty()
      val name = c["name"]?.toString()?.trim().orEmpty()
      if (phone.length != 10 || name.isEmpty()) continue
      val existing = existingCustomers[phone]
      val recovered = CustomerEntity(
        id = existing?.id ?: c["id"]?.toString().orEmpty().ifEmpty { IdGenerator.newUuid() },
        shopId = shopId,
        name = name,
        phone = phone,
        khataBalancePaise = (c["khataBalancePaise"] as? Number)?.toLong() ?: 0L,
        creditLimitPaise = (c["creditLimitPaise"] as? Number)?.toLong() ?: 500_000L,
        syncStatus = SyncStatus.PENDING.name,
        createdAt = existing?.createdAt ?: now,
        updatedAt = now,
      )
      tenantDao.upsertCustomer(recovered)
      restoredCount++
    }

    recordAudit(shopId, actorUserId, "BACKUP_RESTORED", "shop", shopId, "Recovered $restoredCount records from backup")
    restoredCount
  }

  suspend fun buildTenantBackupJson(actorUserId: String, shopId: String): Result<String> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.BACKUP_EXPORT)
    val shop = rbacDao.findShopById(shopId)
      ?: throw IllegalStateException("Store not found.")
    val products = tenantDao.getProductsSnapshot(shopId)
    val customers = tenantDao.getCustomersSnapshot(shopId)
    val transactions = tenantDao.getTransactionsSnapshot(shopId)
    val auditEvents = tenantDao.getAuditEventsSnapshot(shopId)
    val pendingQueue = tenantDao.getPendingSyncItems(shopId)
    val subscription = rbacDao.getSubscription(shopId)

    val root: Map<String, Any?> = linkedMapOf(
      "format" to "OSKHETRI_BACKUP_V1",
      "schemaVersion" to 5,
      "exportedAt" to System.currentTimeMillis(),
      "exportedByUserId" to actorUserId,
      "shop" to linkedMapOf(
        "id" to shop.id,
        "shopCode" to shop.shopCode,
        "name" to shop.name,
        "city" to shop.city,
        "state" to shop.state,
        "gstin" to shop.gstin,
        "upiId" to shop.upiId,
      ),
      "subscription" to subscription?.let {
        linkedMapOf(
          "id" to it.id,
          "plan" to it.plan,
          "status" to it.status,
          "amountPaise" to it.amountPaise,
        )
      },
      "products" to products.map { p ->
        linkedMapOf(
          "id" to p.id,
          "sku" to p.sku,
          "barcode" to p.barcode,
          "name" to p.name,
          "category" to p.category,
          "mrpPaise" to p.mrpPaise,
          "sellingPricePaise" to p.sellingPricePaise,
          "stockQty" to p.stockQty,
          "syncStatus" to p.syncStatus,
        )
      },
      "customers" to customers.map { c ->
        linkedMapOf(
          "id" to c.id,
          "name" to c.name,
          "phone" to c.phone,
          "khataBalancePaise" to c.khataBalancePaise,
          "creditLimitPaise" to c.creditLimitPaise,
        )
      },
      "transactions" to transactions.map { t ->
        linkedMapOf(
          "id" to t.id,
          "referenceNumber" to t.referenceNumber,
          "txType" to t.txType,
          "paymentMode" to t.paymentMode,
          "amountPaise" to t.amountPaise,
          "syncStatus" to t.syncStatus,
          "createdAt" to t.createdAt,
        )
      },
      "auditEventCount" to auditEvents.size,
      "pendingSyncCount" to pendingQueue.size,
    )

    recordAudit(shopId, actorUserId, "BACKUP_EXPORTED", "shop", shopId, "Exported tenant JSON backup")
    JsonCodec.encode(root, pretty = true)
  }

  private suspend fun enqueueSync(
    shopId: String,
    entityType: String,
    entityId: String,
    operation: String,
    payload: Map<String, Any?>,
  ) {
    val now = System.currentTimeMillis()
    tenantDao.enqueueSyncItem(
      SyncQueueEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        entityType = entityType,
        entityId = entityId,
        operation = operation,
        idempotencyKey = "${entityType}_${entityId}_${operation}_$now",
        payloadJson = JsonCodec.encode(payload, pretty = false),
        status = SyncStatus.PENDING.name,
        retryCount = 0,
        lastError = null,
        createdAt = now,
        updatedAt = now,
      ),
    )
  }

  private suspend fun recordAudit(
    shopId: String,
    actorUserId: String,
    action: String,
    entityType: String,
    entityId: String,
    summary: String,
  ) {
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = action,
        entityType = entityType,
        entityId = entityId,
        summary = summary,
        createdAt = System.currentTimeMillis(),
      ),
    )
  }
}
