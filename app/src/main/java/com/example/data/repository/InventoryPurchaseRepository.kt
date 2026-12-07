package com.example.data.repository

import com.example.core.money.KiranaMoney
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.security.Validators
import com.example.core.serialization.JsonCodec
import com.example.data.local.AuditEventEntity
import com.example.data.local.CatalogInventoryDao
import com.example.data.local.PermissionKey
import com.example.data.local.ProductEntity
import com.example.data.local.ProductVariantEntity
import com.example.data.local.PurchaseInvoiceEntity
import com.example.data.local.PurchaseInvoiceItemEntity
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.PurchaseOrderItemEntity
import com.example.data.local.PurchaseOrderStatus
import com.example.data.local.PurchaseSupplierDao
import com.example.data.local.RbacShopDao
import com.example.data.local.StockBatchEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementType
import com.example.data.local.StockTransferEntity
import com.example.data.local.SupplierDeliveryStatus
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import kotlinx.coroutines.flow.Flow

data class InventoryInsightsSummary(
  val costValuationPaise: Long,
  val retailValuationPaise: Long,
  val lowStockProducts: List<ProductEntity>,
  val deadStockProducts: List<ProductEntity>,
  val fastMovingProducts: List<ProductEntity>,
  val slowMovingProducts: List<ProductEntity>,
  val expiredBatches: List<StockBatchEntity>,
  val expiringSoonBatches: List<StockBatchEntity>,
  val reorderSuggestions: List<ReorderSuggestion>,
)

data class ReorderSuggestion(
  val product: ProductEntity,
  val suggestedQtyMilli: Long,
  val estimatedCostPaise: Long,
)

data class PurchaseLineInput(
  val productId: String,
  val productName: String,
  val unit: String,
  val qtyMilli: Long,
  val unitCostPaise: Long,
  val gstBps: Int = 500,
  val batchNumber: String = "",
  val expiryDateMillis: Long? = null,
)

class InventoryPurchaseRepository(
  private val tenantDao: TenantOperationsDao,
  private val rbacDao: RbacShopDao,
  private val catalogDao: CatalogInventoryDao,
  private val purchaseDao: PurchaseSupplierDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeVariants(shopId: String): Flow<List<ProductVariantEntity>> = catalogDao.observeVariants(shopId)
  fun observeBatches(shopId: String): Flow<List<StockBatchEntity>> = catalogDao.observeBatches(shopId)
  fun observeMovements(shopId: String): Flow<List<StockMovementEntity>> = catalogDao.observeMovements(shopId)
  fun observeTransfers(shopId: String): Flow<List<StockTransferEntity>> = catalogDao.observeTransfers(shopId)

  fun observeSuppliers(shopId: String): Flow<List<SupplierEntity>> = purchaseDao.observeSuppliers(shopId)
  fun observePurchaseOrders(shopId: String): Flow<List<PurchaseOrderEntity>> = purchaseDao.observePurchaseOrders(shopId)
  fun observeAllPurchaseOrderItems(shopId: String): Flow<List<PurchaseOrderItemEntity>> = purchaseDao.observeAllPurchaseOrderItems(shopId)
  suspend fun getPurchaseOrderItems(shopId: String, poId: String): List<PurchaseOrderItemEntity> = purchaseDao.getPurchaseOrderItems(shopId, poId)
  fun observePurchaseInvoices(shopId: String): Flow<List<PurchaseInvoiceEntity>> = purchaseDao.observePurchaseInvoices(shopId)
  fun observeAllPurchaseInvoiceItems(shopId: String): Flow<List<PurchaseInvoiceItemEntity>> = purchaseDao.observeAllPurchaseInvoiceItems(shopId)
  fun observeSupplierPayments(shopId: String): Flow<List<SupplierPaymentEntity>> = purchaseDao.observeSupplierPayments(shopId)

  suspend fun saveProductRich(
    actorUserId: String,
    shopId: String,
    sku: String,
    barcode: String,
    name: String,
    category: String,
    brand: String,
    packSize: String,
    unit: String,
    purchaseCostPaise: Long,
    mrpPaise: Long,
    sellingPricePaise: Long,
    gstBps: Int,
    hsnCode: String,
    isTaxInclusive: Boolean,
    imageUri: String,
    isQuickShortcut: Boolean,
    stockQtyMilli: Long,
    reorderLevelMilli: Long,
    batchNumber: String = "",
    expiryDateMillis: Long? = null,
    existingId: String? = null,
  ): Result<ProductEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    val cleanName = name.trim()
    val cleanSku = sku.trim().uppercase()
    require(cleanName.length >= 2) { "Product name must be at least 2 characters." }
    require(cleanSku.isNotEmpty()) { "SKU is required." }
    require(sellingPricePaise >= 0L && mrpPaise >= 0L && purchaseCostPaise >= 0L) {
      "Prices and purchase cost cannot be negative."
    }

    val now = System.currentTimeMillis()
    val existing = existingId?.let { catalogDao.findProduct(shopId, it) }
    val productId = existing?.id ?: IdGenerator.newUuid()
    val product = ProductEntity(
      id = productId,
      shopId = shopId,
      sku = cleanSku,
      barcode = barcode.trim(),
      name = cleanName,
      category = category.trim().ifEmpty { "Staples" },
      brand = brand.trim(),
      packSize = packSize.trim(),
      unit = unit.trim().ifEmpty { "pcs" },
      purchaseCostPaise = purchaseCostPaise,
      mrpPaise = mrpPaise,
      sellingPricePaise = sellingPricePaise,
      gstBps = gstBps.coerceIn(0, 5_000),
      hsnCode = hsnCode.trim(),
      isTaxInclusive = isTaxInclusive,
      imageUri = imageUri.trim(),
      isQuickShortcut = isQuickShortcut,
      stockQty = KiranaMoney.milliToDouble(stockQtyMilli),
      reorderLevel = KiranaMoney.milliToDouble(reorderLevelMilli),
      soldUnitsMilli = existing?.soldUnitsMilli ?: 0L,
      lastSoldAt = existing?.lastSoldAt,
      syncStatus = SyncStatus.PENDING.name,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now,
    )
    tenantDao.upsertProduct(product)

    if (existing == null && stockQtyMilli > 0L) {
      val batchId = IdGenerator.newUuid()
      catalogDao.upsertBatch(
        StockBatchEntity(
          id = batchId,
          shopId = shopId,
          productId = productId,
          batchNumber = batchNumber.trim().ifEmpty { "OPEN-${now % 10000}" },
          expiryDateMillis = expiryDateMillis,
          purchaseCostPaise = purchaseCostPaise,
          qtyInitialMilli = stockQtyMilli,
          qtyRemainingMilli = stockQtyMilli,
          receivedAt = now,
        ),
      )
      catalogDao.insertMovement(
        StockMovementEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          productId = productId,
          productName = cleanName,
          batchId = batchId,
          movementType = StockMovementType.OPENING.name,
          deltaMilli = stockQtyMilli,
          balanceAfterMilli = stockQtyMilli,
          referenceType = "product",
          referenceId = productId,
          reason = "Opening stock for $cleanName",
          actorUserId = actorUserId,
          createdAt = now,
        ),
      )
    }

    enqueueOpsSync(shopId, "product", productId, if (existing == null) "CREATE" else "UPDATE", mapOf("id" to productId, "sku" to cleanSku, "name" to cleanName))
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "PRODUCT_SAVED",
        entityType = "product",
        entityId = productId,
        summary = "Saved $cleanName ($cleanSku) cost ₹${purchaseCostPaise / 100.0}, sell ₹${sellingPricePaise / 100.0}",
        createdAt = now,
      ),
    )
    product
  }

  suspend fun saveVariant(
    actorUserId: String,
    shopId: String,
    productId: String,
    variantName: String,
    packSize: String,
    skuSuffix: String,
    barcode: String,
    purchaseCostPaise: Long,
    mrpPaise: Long,
    sellingPricePaise: Long,
    stockMilli: Long,
    isDefault: Boolean = false,
  ): Result<ProductVariantEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    require(variantName.isNotBlank()) { "Variant name is required." }
    val now = System.currentTimeMillis()
    val variant = ProductVariantEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      productId = productId,
      variantName = variantName.trim(),
      packSize = packSize.trim(),
      skuSuffix = skuSuffix.trim().uppercase().ifEmpty { packSize.trim().uppercase() },
      barcode = barcode.trim(),
      purchaseCostPaise = purchaseCostPaise.coerceAtLeast(0L),
      mrpPaise = mrpPaise.coerceAtLeast(0L),
      sellingPricePaise = sellingPricePaise.coerceAtLeast(0L),
      stockMilli = stockMilli.coerceAtLeast(0L),
      isDefault = isDefault,
      createdAt = now,
      updatedAt = now,
    )
    catalogDao.upsertVariant(variant)
    variant
  }

  suspend fun adjustStock(
    actorUserId: String,
    shopId: String,
    productId: String,
    movementType: StockMovementType,
    qtyMilli: Long,
    reason: String,
    batchNumber: String = "",
    expiryDateMillis: Long? = null,
  ): Result<ProductEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.INVENTORY_WRITE)
    require(qtyMilli > 0L) { "Adjustment quantity must be positive." }
    val product = catalogDao.findProduct(shopId, productId)
      ?: throw IllegalArgumentException("Product not found.")

    val deltaMilli = if (movementType.isInbound) qtyMilli else -qtyMilli
    val currentMilli = KiranaMoney.doubleToMilli(product.stockQty)
    val nextMilli = (currentMilli + deltaMilli).coerceAtLeast(0L)
    val now = System.currentTimeMillis()

    val updated = product.copy(
      stockQty = KiranaMoney.milliToDouble(nextMilli),
      syncStatus = SyncStatus.PENDING.name,
      updatedAt = now,
    )
    tenantDao.upsertProduct(updated)

    var batchId: String? = null
    if (movementType.isInbound) {
      batchId = IdGenerator.newUuid()
      catalogDao.upsertBatch(
        StockBatchEntity(
          id = batchId,
          shopId = shopId,
          productId = product.id,
          batchNumber = batchNumber.trim().ifEmpty { "ADJ-${now % 10000}" },
          expiryDateMillis = expiryDateMillis,
          purchaseCostPaise = product.purchaseCostPaise,
          qtyInitialMilli = qtyMilli,
          qtyRemainingMilli = qtyMilli,
          receivedAt = now,
        ),
      )
    } else {
      var remainingToDeduct = qtyMilli
      val batches = catalogDao.getAvailableBatches(shopId, product.id)
      for (b in batches) {
        if (remainingToDeduct <= 0L) break
        val take = minOf(remainingToDeduct, b.qtyRemainingMilli)
        if (batchId == null) batchId = b.id
        catalogDao.upsertBatch(b.copy(qtyRemainingMilli = b.qtyRemainingMilli - take))
        remainingToDeduct -= take
      }
    }

    catalogDao.insertMovement(
      StockMovementEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        productId = product.id,
        productName = product.name,
        batchId = batchId,
        movementType = movementType.name,
        deltaMilli = deltaMilli,
        balanceAfterMilli = nextMilli,
        referenceType = "stock_adjustment",
        referenceId = IdGenerator.newUuid(),
        reason = reason.trim().ifEmpty { movementType.label },
        actorUserId = actorUserId,
        createdAt = now,
      ),
    )

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "STOCK_${movementType.name}",
        entityType = "product",
        entityId = product.id,
        summary = "${movementType.label} on ${product.name}: ${KiranaMoney.formatMilli(qtyMilli, product.unit)} (${reason.ifBlank { "Audit" }})",
        createdAt = now,
      ),
    )

    updated
  }

  suspend fun transferStockBetweenStores(
    actorUserId: String,
    fromShopId: String,
    toShopId: String,
    productId: String,
    qtyMilli: Long,
    notes: String = "",
  ): Result<StockTransferEntity> = runCatching {
    require(fromShopId != toShopId) { "Source and destination store must be different." }
    guard.authorize(actorUserId, fromShopId, PermissionKey.INVENTORY_WRITE)
    guard.authorize(actorUserId, toShopId, PermissionKey.INVENTORY_WRITE)
    require(qtyMilli > 0L) { "Transfer quantity must be positive." }

    val fromShop = rbacDao.findShopById(fromShopId) ?: throw IllegalStateException("Source store not found.")
    val toShop = rbacDao.findShopById(toShopId) ?: throw IllegalStateException("Destination store not found.")
    val srcProd = catalogDao.findProduct(fromShopId, productId)
      ?: throw IllegalArgumentException("Source product not found.")

    val srcMilli = KiranaMoney.doubleToMilli(srcProd.stockQty)
    require(srcMilli >= qtyMilli) { "Insufficient stock in ${fromShop.name} to transfer." }

    val now = System.currentTimeMillis()
    val ref = IdGenerator.newReferenceNumber("XFER")
    val srcAfterMilli = srcMilli - qtyMilli
    tenantDao.upsertProduct(
      srcProd.copy(stockQty = KiranaMoney.milliToDouble(srcAfterMilli), syncStatus = SyncStatus.PENDING.name, updatedAt = now),
    )
    catalogDao.insertMovement(
      StockMovementEntity(
        id = IdGenerator.newUuid(),
        shopId = fromShopId,
        productId = srcProd.id,
        productName = srcProd.name,
        movementType = StockMovementType.TRANSFER_OUT.name,
        deltaMilli = -qtyMilli,
        balanceAfterMilli = srcAfterMilli,
        referenceType = "stock_transfer",
        referenceId = ref,
        reason = "Transferred to ${toShop.name} ($ref)",
        actorUserId = actorUserId,
        createdAt = now,
      ),
    )

    val existingDst = catalogDao.findProductBySku(toShopId, srcProd.sku)
    val dstProd = if (existingDst != null) {
      val dstAfterMilli = KiranaMoney.doubleToMilli(existingDst.stockQty) + qtyMilli
      val next = existingDst.copy(
        stockQty = KiranaMoney.milliToDouble(dstAfterMilli),
        syncStatus = SyncStatus.PENDING.name,
        updatedAt = now,
      )
      tenantDao.upsertProduct(next)
      next
    } else {
      val newDst = srcProd.copy(
        id = IdGenerator.newUuid(),
        shopId = toShopId,
        stockQty = KiranaMoney.milliToDouble(qtyMilli),
        soldUnitsMilli = 0L,
        lastSoldAt = null,
        syncStatus = SyncStatus.PENDING.name,
        createdAt = now,
        updatedAt = now,
      )
      tenantDao.upsertProduct(newDst)
      newDst
    }

    catalogDao.insertMovement(
      StockMovementEntity(
        id = IdGenerator.newUuid(),
        shopId = toShopId,
        productId = dstProd.id,
        productName = dstProd.name,
        movementType = StockMovementType.TRANSFER_IN.name,
        deltaMilli = qtyMilli,
        balanceAfterMilli = KiranaMoney.doubleToMilli(dstProd.stockQty),
        referenceType = "stock_transfer",
        referenceId = ref,
        reason = "Received from ${fromShop.name} ($ref)",
        actorUserId = actorUserId,
        createdAt = now,
      ),
    )

    val transfer = StockTransferEntity(
      id = IdGenerator.newUuid(),
      fromShopId = fromShopId,
      fromShopName = fromShop.name,
      toShopId = toShopId,
      toShopName = toShop.name,
      productId = srcProd.id,
      productName = srcProd.name,
      qtyMilli = qtyMilli,
      unitCostPaise = srcProd.purchaseCostPaise,
      referenceNumber = ref,
      notes = notes.trim(),
      actorUserId = actorUserId,
      createdAt = now,
    )
    catalogDao.insertTransfer(transfer)

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = fromShopId,
        actorUserId = actorUserId,
        action = "STOCK_TRANSFER_COMPLETED",
        entityType = "stock_transfer",
        entityId = transfer.id,
        summary = "Transferred ${KiranaMoney.formatMilli(qtyMilli, srcProd.unit)} of ${srcProd.name} to ${toShop.name}",
        createdAt = now,
      ),
    )
    transfer
  }

  fun computeInventoryInsights(
    products: List<ProductEntity>,
    batches: List<StockBatchEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ): InventoryInsightsSummary {
    val thirtyDaysMs = 30L * 24 * 60 * 60 * 1000
    var costVal = 0L
    var retailVal = 0L

    for (p in products) {
      val qtyMilli = KiranaMoney.doubleToMilli(p.stockQty)
      costVal += KiranaMoney.lineGrossPaise(p.purchaseCostPaise, qtyMilli)
      retailVal += KiranaMoney.lineGrossPaise(p.sellingPricePaise, qtyMilli)
    }

    val lowStock = products.filter { it.stockQty <= it.reorderLevel }
    val deadStock = products.filter {
      it.stockQty > 0.0 && (it.soldUnitsMilli == 0L || (it.lastSoldAt != null && nowMillis - it.lastSoldAt > thirtyDaysMs))
    }
    val sortedByVelocity = products.sortedByDescending { it.soldUnitsMilli }
    val fastMoving = sortedByVelocity.filter { it.soldUnitsMilli > 0L }.take(10)
    val slowMoving = products.filter { it.stockQty > 0.0 }.sortedBy { it.soldUnitsMilli }.take(10)

    val expired = batches.filter { it.qtyRemainingMilli > 0L && it.expiryDateMillis != null && it.expiryDateMillis < nowMillis }
    val expiringSoon = batches.filter {
      it.qtyRemainingMilli > 0L &&
        it.expiryDateMillis != null &&
        it.expiryDateMillis >= nowMillis &&
        it.expiryDateMillis - nowMillis <= thirtyDaysMs
    }

    val suggestions = lowStock.map { prod ->
      val currentMilli = KiranaMoney.doubleToMilli(prod.stockQty)
      val reorderMilli = KiranaMoney.doubleToMilli(prod.reorderLevel).coerceAtLeast(1000L)
      val targetMilli = maxOf(reorderMilli * 2L, prod.soldUnitsMilli)
      val suggestedQty = (targetMilli - currentMilli).coerceAtLeast(reorderMilli)
      ReorderSuggestion(
        product = prod,
        suggestedQtyMilli = suggestedQty,
        estimatedCostPaise = KiranaMoney.lineGrossPaise(prod.purchaseCostPaise, suggestedQty),
      )
    }

    return InventoryInsightsSummary(
      costValuationPaise = costVal,
      retailValuationPaise = retailVal,
      lowStockProducts = lowStock,
      deadStockProducts = deadStock,
      fastMovingProducts = fastMoving,
      slowMovingProducts = slowMoving,
      expiredBatches = expired,
      expiringSoonBatches = expiringSoon,
      reorderSuggestions = suggestions,
    )
  }

  suspend fun upsertSupplier(
    actorUserId: String,
    shopId: String,
    name: String,
    phone: String,
    gstin: String,
    city: String,
    paymentTermsDays: Int,
    notes: String = "",
    existingId: String? = null,
  ): Result<SupplierEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    val cleanName = name.trim()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    require(cleanName.length >= 2) { "Supplier name is required." }
    Validators.validateIndianPhone(cleanPhone)?.let { throw IllegalArgumentException(it) }

    val now = System.currentTimeMillis()
    val existing = existingId?.let { purchaseDao.findSupplier(shopId, it) }
    val supplier = SupplierEntity(
      id = existing?.id ?: IdGenerator.newUuid(),
      shopId = shopId,
      name = cleanName,
      phone = cleanPhone,
      gstin = gstin.trim().uppercase(),
      city = city.trim(),
      paymentTermsDays = paymentTermsDays.coerceIn(0, 180),
      outstandingDuePaise = existing?.outstandingDuePaise ?: 0L,
      notes = notes.trim(),
      syncStatus = SyncStatus.PENDING.name,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now,
    )
    purchaseDao.upsertSupplier(supplier)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "SUPPLIER_SAVED",
        entityType = "supplier",
        entityId = supplier.id,
        summary = "Saved supplier $cleanName ($cleanPhone)",
        createdAt = now,
      ),
    )
    supplier
  }

  suspend fun createPurchaseOrder(
    actorUserId: String,
    shopId: String,
    supplierId: String,
    lines: List<PurchaseLineInput>,
    notes: String = "",
  ): Result<PurchaseOrderEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    val supplier = purchaseDao.findSupplier(shopId, supplierId)
      ?: throw IllegalArgumentException("Select a valid supplier.")
    require(lines.isNotEmpty()) { "Add at least one item to the Purchase Order." }

    val now = System.currentTimeMillis()
    val poId = IdGenerator.newUuid()
    val poNumber = IdGenerator.newReferenceNumber("PO")
    val expectedTotal = lines.sumOf { line ->
      val sub = KiranaMoney.lineGrossPaise(line.unitCostPaise, line.qtyMilli)
      KiranaMoney.calculateLine(line.unitCostPaise, line.qtyMilli, line.gstBps, 0L, com.example.core.money.TaxMode.EXCLUSIVE).totalPaise
        .coerceAtLeast(sub)
    }

    val po = PurchaseOrderEntity(
      id = poId,
      shopId = shopId,
      supplierId = supplier.id,
      supplierName = supplier.name,
      poNumber = poNumber,
      status = PurchaseOrderStatus.ORDERED.name,
      expectedTotalPaise = expectedTotal,
      notes = notes.trim(),
      actorUserId = actorUserId,
      createdAt = now,
      updatedAt = now,
    )
    val poItems = lines.map { line ->
      PurchaseOrderItemEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        poId = poId,
        productId = line.productId,
        productName = line.productName,
        unit = line.unit,
        orderedQtyMilli = line.qtyMilli,
        receivedQtyMilli = 0L,
        unitCostPaise = line.unitCostPaise,
        gstBps = line.gstBps,
      )
    }
    purchaseDao.upsertPurchaseOrder(po)
    purchaseDao.insertPurchaseOrderItems(poItems)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "PURCHASE_ORDER_CREATED",
        entityType = "purchase_order",
        entityId = poId,
        summary = "Created $poNumber for ${supplier.name} (₹${expectedTotal / 100.0})",
        createdAt = now,
      ),
    )
    po
  }

  suspend fun updatePurchaseOrderDeliveryStatus(
    actorUserId: String,
    shopId: String,
    poId: String,
    deliveryStatus: SupplierDeliveryStatus,
    expectedDeliveryMillis: Long? = null,
    notes: String = "",
  ): Result<PurchaseOrderEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    val po = purchaseDao.findPurchaseOrder(shopId, poId)
      ?: throw IllegalArgumentException("Purchase Order not found.")
    val now = System.currentTimeMillis()
    val updated = po.copy(
      deliveryStatus = deliveryStatus.name,
      expectedDeliveryMillis = expectedDeliveryMillis ?: po.expectedDeliveryMillis,
      deliveredAt = if (deliveryStatus == SupplierDeliveryStatus.DELIVERED) now else po.deliveredAt,
      notes = if (notes.isNotBlank()) notes.trim() else po.notes,
      updatedAt = now,
    )
    purchaseDao.upsertPurchaseOrder(updated)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "PO_DELIVERY_UPDATED",
        entityType = "purchase_order",
        entityId = po.id,
        summary = "${po.poNumber} delivery marked ${deliveryStatus.label}",
        createdAt = now,
      ),
    )
    updated
  }

  suspend fun recordPurchaseInvoiceOrReturn(
    actorUserId: String,
    shopId: String,
    supplierId: String,
    invoiceNumber: String,
    lines: List<PurchaseLineInput>,
    paidPaise: Long,
    paymentMode: String,
    isReturn: Boolean = false,
    poId: String? = null,
    dueDateMillis: Long? = null,
    notes: String = "",
    idempotencyKey: String = IdGenerator.newUuid(),
  ): Result<PurchaseInvoiceEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    purchaseDao.findPurchaseInvoiceByIdempotencyKey(shopId, idempotencyKey)?.let { existing ->
      return@runCatching existing
    }
    val supplier = purchaseDao.findSupplier(shopId, supplierId)
      ?: throw IllegalArgumentException("Select a valid supplier.")
    require(lines.isNotEmpty()) { "Add at least one item to the invoice." }

    val now = System.currentTimeMillis()
    val invoiceId = IdGenerator.newUuid()
    var subtotal = 0L
    var gstTotal = 0L
    val invoiceItems = mutableListOf<PurchaseInvoiceItemEntity>()

    for (line in lines) {
      val calc = KiranaMoney.calculateLine(
        unitPricePaise = line.unitCostPaise,
        qtyMilli = line.qtyMilli,
        gstBps = line.gstBps,
        discountPaise = 0L,
        taxMode = com.example.core.money.TaxMode.EXCLUSIVE,
      )
      subtotal += calc.taxablePaise
      gstTotal += calc.gstPaise
      invoiceItems += PurchaseInvoiceItemEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        invoiceId = invoiceId,
        productId = line.productId,
        productName = line.productName,
        batchNumber = line.batchNumber.trim().ifEmpty { "B-${now % 10000}" },
        expiryDateMillis = line.expiryDateMillis,
        qtyMilli = line.qtyMilli,
        unitCostPaise = line.unitCostPaise,
        gstBps = line.gstBps,
        lineTotalPaise = calc.totalPaise,
      )

      // Receive or Return Inventory
      catalogDao.findProduct(shopId, line.productId)?.let { prod ->
        val currentMilli = KiranaMoney.doubleToMilli(prod.stockQty)
        val deltaMilli = if (isReturn) -line.qtyMilli else line.qtyMilli
        val afterMilli = (currentMilli + deltaMilli).coerceAtLeast(0L)
        tenantDao.upsertProduct(
          prod.copy(
            stockQty = KiranaMoney.milliToDouble(afterMilli),
            purchaseCostPaise = if (!isReturn && line.unitCostPaise > 0L) line.unitCostPaise else prod.purchaseCostPaise,
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now,
          ),
        )
        var batchId: String? = null
        if (!isReturn) {
          batchId = IdGenerator.newUuid()
          catalogDao.upsertBatch(
            StockBatchEntity(
              id = batchId,
              shopId = shopId,
              productId = prod.id,
              batchNumber = line.batchNumber.trim().ifEmpty { "B-${now % 10000}" },
              expiryDateMillis = line.expiryDateMillis,
              purchaseCostPaise = line.unitCostPaise,
              qtyInitialMilli = line.qtyMilli,
              qtyRemainingMilli = line.qtyMilli,
              purchaseInvoiceId = invoiceId,
              receivedAt = now,
            ),
          )
        } else {
          var remaining = line.qtyMilli
          for (b in catalogDao.getAvailableBatches(shopId, prod.id)) {
            if (remaining <= 0L) break
            val take = minOf(remaining, b.qtyRemainingMilli)
            if (batchId == null) batchId = b.id
            catalogDao.upsertBatch(b.copy(qtyRemainingMilli = b.qtyRemainingMilli - take))
            remaining -= take
          }
        }
        catalogDao.insertMovement(
          StockMovementEntity(
            id = IdGenerator.newUuid(),
            shopId = shopId,
            productId = prod.id,
            productName = prod.name,
            batchId = batchId,
            movementType = if (isReturn) StockMovementType.PURCHASE_RETURN_OUT.name else StockMovementType.PURCHASE_IN.name,
            deltaMilli = deltaMilli,
            balanceAfterMilli = afterMilli,
            referenceType = if (isReturn) "purchase_return" else "purchase_invoice",
            referenceId = invoiceId,
            reason = "${if (isReturn) "Return" else "Received"} ${invoiceNumber.ifBlank { "Purchase" }} (${supplier.name})",
            actorUserId = actorUserId,
            createdAt = now,
          ),
        )
      }
    }

    val grandTotal = subtotal + gstTotal
    val safePaid = paidPaise.coerceIn(0L, grandTotal)
    val cleanInvNo = invoiceNumber.trim().ifEmpty {
      IdGenerator.newReferenceNumber(if (isReturn) "PRET" else "PINV")
    }
    val invoice = PurchaseInvoiceEntity(
      id = invoiceId,
      shopId = shopId,
      supplierId = supplier.id,
      supplierName = supplier.name,
      poId = poId,
      invoiceNumber = cleanInvNo,
      idempotencyKey = idempotencyKey,
      isReturn = isReturn,
      subtotalPaise = subtotal,
      gstPaise = gstTotal,
      totalPaise = grandTotal,
      paidPaise = safePaid,
      paymentMode = paymentMode,
      dueDateMillis = dueDateMillis ?: (now + supplier.paymentTermsDays * 24L * 60 * 60 * 1000),
      notes = notes.trim(),
      actorUserId = actorUserId,
      syncStatus = SyncStatus.PENDING.name,
      createdAt = now,
    )
    purchaseDao.insertPurchaseInvoice(invoice)
    purchaseDao.insertPurchaseInvoiceItems(invoiceItems)

    // Update supplier outstanding due
    val deltaDue = if (isReturn) -grandTotal else (grandTotal - safePaid)
    purchaseDao.upsertSupplier(
      supplier.copy(
        outstandingDuePaise = (supplier.outstandingDuePaise + deltaDue).coerceAtLeast(0L),
        syncStatus = SyncStatus.PENDING.name,
        updatedAt = now,
      ),
    )

    if (!poId.isNullOrBlank()) {
      purchaseDao.findPurchaseOrder(shopId, poId)?.let { po ->
        purchaseDao.upsertPurchaseOrder(
          po.copy(
            status = PurchaseOrderStatus.RECEIVED.name,
            deliveryStatus = SupplierDeliveryStatus.DELIVERED.name,
            deliveredAt = now,
            updatedAt = now,
          ),
        )
      }
    }

    tenantDao.insertTransaction(
      TransactionEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        referenceNumber = cleanInvNo,
        idempotencyKey = "${idempotencyKey}_tx",
        txType = if (isReturn) TransactionType.PURCHASE_RETURN.name else TransactionType.PURCHASE.name,
        paymentMode = paymentMode,
        amountPaise = grandTotal,
        notes = "${supplier.name} • $cleanInvNo",
        syncStatus = SyncStatus.PENDING.name,
        createdAt = now,
      ),
    )

    enqueueOpsSync(
      shopId = shopId,
      entityType = if (isReturn) "purchase_return" else "purchase_invoice",
      entityId = invoiceId,
      operation = "CREATE",
      idempotencyKey = idempotencyKey,
      payload = mapOf("invoiceNumber" to cleanInvNo, "supplierId" to supplier.id, "totalPaise" to grandTotal),
    )
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = if (isReturn) "PURCHASE_RETURN_RECORDED" else "PURCHASE_INVOICE_RECEIVED",
        entityType = "purchase_invoice",
        entityId = invoiceId,
        summary = "${supplier.name} $cleanInvNo total ₹${grandTotal / 100.0}, paid ₹${safePaid / 100.0}",
        createdAt = now,
      ),
    )
    invoice
  }

  suspend fun recordSupplierPayment(
    actorUserId: String,
    shopId: String,
    supplierId: String,
    amountPaise: Long,
    paymentMode: String,
    invoiceId: String? = null,
    notes: String = "",
    idempotencyKey: String = IdGenerator.newUuid(),
  ): Result<SupplierPaymentEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.PURCHASES_WRITE)
    require(amountPaise > 0L) { "Payment amount must be greater than ₹0." }
    purchaseDao.findSupplierPaymentByIdempotencyKey(shopId, idempotencyKey)?.let { return@runCatching it }

    val supplier = purchaseDao.findSupplier(shopId, supplierId)
      ?: throw IllegalArgumentException("Supplier not found.")

    val now = System.currentTimeMillis()
    val ref = IdGenerator.newReferenceNumber("SPAY")
    val payment = SupplierPaymentEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      supplierId = supplier.id,
      supplierName = supplier.name,
      invoiceId = invoiceId,
      referenceNumber = ref,
      idempotencyKey = idempotencyKey,
      paymentMode = paymentMode,
      amountPaise = amountPaise,
      notes = notes.trim(),
      actorUserId = actorUserId,
      createdAt = now,
    )
    purchaseDao.insertSupplierPayment(payment)

    purchaseDao.upsertSupplier(
      supplier.copy(
        outstandingDuePaise = (supplier.outstandingDuePaise - amountPaise).coerceAtLeast(0L),
        syncStatus = SyncStatus.PENDING.name,
        updatedAt = now,
      ),
    )

    if (!invoiceId.isNullOrBlank()) {
      purchaseDao.findPurchaseInvoice(shopId, invoiceId)?.let { inv ->
        val nextPaid = (inv.paidPaise + amountPaise).coerceAtMost(inv.totalPaise)
        purchaseDao.updatePurchaseInvoice(inv.copy(paidPaise = nextPaid, syncStatus = SyncStatus.PENDING.name))
      }
    }

    tenantDao.insertTransaction(
      TransactionEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        referenceNumber = ref,
        idempotencyKey = "${idempotencyKey}_tx",
        txType = TransactionType.SUPPLIER_PAYMENT.name,
        paymentMode = paymentMode,
        amountPaise = amountPaise,
        notes = "Paid ${supplier.name}: ${notes.trim()}".trim(),
        syncStatus = SyncStatus.PENDING.name,
        createdAt = now,
      ),
    )

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "SUPPLIER_PAYMENT_RECORDED",
        entityType = "supplier_payment",
        entityId = payment.id,
        summary = "Paid ₹${amountPaise / 100.0} to ${supplier.name} via $paymentMode",
        createdAt = now,
      ),
    )
    payment
  }

  private suspend fun enqueueOpsSync(
    shopId: String,
    entityType: String,
    entityId: String,
    operation: String,
    payload: Map<String, Any?>,
    idempotencyKey: String? = null,
  ) {
    val now = System.currentTimeMillis()
    tenantDao.enqueueSyncItem(
      SyncQueueEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        entityType = entityType,
        entityId = entityId,
        operation = operation,
        idempotencyKey = idempotencyKey ?: "${entityType}_${entityId}_${operation}_$now",
        payloadJson = JsonCodec.encode(payload),
        status = SyncStatus.PENDING.name,
        createdAt = now,
        updatedAt = now,
      ),
    )
  }
}
