package com.example.data.repository

import com.example.core.money.DiscountType
import com.example.core.money.KiranaMoney
import com.example.core.money.TaxMode
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.serialization.JsonCodec
import com.example.core.serialization.SimpleJsonParser
import com.example.data.local.AuditEventEntity
import com.example.data.local.BillStatus
import com.example.data.local.CatalogInventoryDao
import com.example.data.local.HeldBillEntity
import com.example.data.local.KhataEntryType
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.PermissionKey
import com.example.data.local.PosKhataDao
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementType
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import kotlinx.coroutines.flow.Flow

data class PosCartLineInput(
  val productId: String,
  val variantId: String? = null,
  val productName: String,
  val variantLabel: String = "",
  val unit: String,
  val qtyMilli: Long,
  val unitPricePaise: Long,
  val purchaseCostPaise: Long = 0L,
  val discountPaise: Long = 0L,
  val gstBps: Int = 500,
  val isLooseWeight: Boolean = false,
  val isRupeeMode: Boolean = false,
)

data class PosCheckoutRequest(
  val actorUserId: String,
  val shopId: String,
  val idempotencyKey: String,
  val lines: List<PosCartLineInput>,
  val paymentMode: String, // CASH, UPI, CARD, KHATA, SPLIT
  val taxMode: TaxMode = TaxMode.INCLUSIVE,
  val billDiscountType: DiscountType = DiscountType.FLAT_PAISE,
  val billDiscountValue: Long = 0L,
  val customerId: String? = null,
  val cashTenderedPaise: Long = 0L,
  val khataPortionPaise: Long = 0L,
  val notes: String = "",
  val resumedHeldBillId: String? = null,
)

data class CompletedBillResult(
  val bill: SaleBillEntity,
  val items: List<SaleBillItemEntity>,
  val duplicatePrevented: Boolean = false,
)

class DuplicateTransactionException(message: String) : IllegalStateException(message)

class PosRepository(
  private val tenantDao: TenantOperationsDao,
  private val catalogDao: CatalogInventoryDao,
  private val posKhataDao: PosKhataDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeHeldBills(shopId: String): Flow<List<HeldBillEntity>> = posKhataDao.observeHeldBills(shopId)

  fun observeSaleBills(shopId: String): Flow<List<SaleBillEntity>> = posKhataDao.observeSaleBills(shopId)

  fun observeAllBillItems(shopId: String): Flow<List<SaleBillItemEntity>> = posKhataDao.observeAllSaleBillItems(shopId)

  suspend fun getBillItems(shopId: String, billId: String): List<SaleBillItemEntity> =
    posKhataDao.getBillItems(shopId, billId)

  suspend fun holdBill(
    actorUserId: String,
    shopId: String,
    label: String,
    customerId: String?,
    customerName: String,
    taxMode: TaxMode,
    discountType: DiscountType,
    discountValue: Long,
    lines: List<PosCartLineInput>,
  ): Result<HeldBillEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.BILLING_CREATE)
    require(lines.isNotEmpty()) { "Add at least one item before holding a bill." }

    val lineCalcs = lines.map {
      KiranaMoney.calculateLine(it.unitPricePaise, it.qtyMilli, it.gstBps, it.discountPaise, taxMode)
    }
    val totals = KiranaMoney.calculateBillTotals(lineCalcs, discountType, discountValue)
    val cartJson = JsonCodec.encode(
      lines.map { line ->
        linkedMapOf(
          "productId" to line.productId,
          "variantId" to line.variantId,
          "productName" to line.productName,
          "variantLabel" to line.variantLabel,
          "unit" to line.unit,
          "qtyMilli" to line.qtyMilli,
          "unitPricePaise" to line.unitPricePaise,
          "purchaseCostPaise" to line.purchaseCostPaise,
          "discountPaise" to line.discountPaise,
          "gstBps" to line.gstBps,
          "isLooseWeight" to line.isLooseWeight,
          "isRupeeMode" to line.isRupeeMode,
        )
      },
    )
    val now = System.currentTimeMillis()
    val held = HeldBillEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      label = label.trim().ifEmpty { "Counter Hold ${(now % 1000)}" },
      customerId = customerId,
      customerName = customerName.ifBlank { "Walk-in Customer" },
      discountType = discountType.name,
      discountValue = discountValue,
      taxMode = taxMode.name,
      cartJson = cartJson,
      itemCount = lines.size,
      totalPaise = totals.grandTotalPaise,
      createdAt = now,
      updatedAt = now,
    )
    posKhataDao.upsertHeldBill(held)
    held
  }

  fun parseHeldCartLines(heldBill: HeldBillEntity): List<PosCartLineInput> {
    val rawList = SimpleJsonParser.parseArray(heldBill.cartJson)
    return rawList.mapNotNull { entry ->
      @Suppress("UNCHECKED_CAST")
      val map = entry as? Map<String, Any?> ?: return@mapNotNull null
      PosCartLineInput(
        productId = map["productId"]?.toString().orEmpty(),
        variantId = map["variantId"]?.toString(),
        productName = map["productName"]?.toString().orEmpty(),
        variantLabel = map["variantLabel"]?.toString().orEmpty(),
        unit = map["unit"]?.toString() ?: "pcs",
        qtyMilli = (map["qtyMilli"] as? Number)?.toLong() ?: 1000L,
        unitPricePaise = (map["unitPricePaise"] as? Number)?.toLong() ?: 0L,
        purchaseCostPaise = (map["purchaseCostPaise"] as? Number)?.toLong() ?: 0L,
        discountPaise = (map["discountPaise"] as? Number)?.toLong() ?: 0L,
        gstBps = (map["gstBps"] as? Number)?.toInt() ?: 500,
        isLooseWeight = map["isLooseWeight"] as? Boolean ?: false,
        isRupeeMode = map["isRupeeMode"] as? Boolean ?: false,
      )
    }
  }

  suspend fun discardHeldBill(actorUserId: String, shopId: String, heldId: String): Result<Unit> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.BILLING_CREATE)
    posKhataDao.deleteHeldBill(shopId, heldId)
  }

  suspend fun completeBill(request: PosCheckoutRequest): Result<CompletedBillResult> = runCatching {
    val perm = if (request.paymentMode == "KHATA" || request.khataPortionPaise > 0L) {
      PermissionKey.KHATA_WRITE
    } else {
      PermissionKey.BILLING_CREATE
    }
    guard.authorize(request.actorUserId, request.shopId, perm)
    require(request.idempotencyKey.isNotBlank()) { "Checkout idempotency key is required." }
    require(request.lines.isNotEmpty()) { "Add at least one item to complete the bill." }

    // Duplicate prevention: return cleanly if the exact checkout key was already committed
    posKhataDao.findSaleBillByIdempotencyKey(request.shopId, request.idempotencyKey)?.let { existing ->
      val items = posKhataDao.getBillItems(request.shopId, existing.id)
      return@runCatching CompletedBillResult(bill = existing, items = items, duplicatePrevented = true)
    }

    val customer = request.customerId?.let { tenantDao.findCustomer(request.shopId, it) }
    val normalizedMode = request.paymentMode.trim().uppercase()
    if ((normalizedMode == "KHATA" || request.khataPortionPaise > 0L) && customer == null) {
      throw IllegalArgumentException("Select a customer account for Khata billing.")
    }

    val calcs = request.lines.map {
      KiranaMoney.calculateLine(it.unitPricePaise, it.qtyMilli, it.gstBps, it.discountPaise, request.taxMode)
    }
    val totals = KiranaMoney.calculateBillTotals(calcs, request.billDiscountType, request.billDiscountValue)
    require(totals.grandTotalPaise > 0L) { "Bill total must be greater than ₹0." }

    val khataAmount = when (normalizedMode) {
      "KHATA" -> totals.grandTotalPaise
      "SPLIT" -> request.khataPortionPaise.coerceIn(0L, totals.grandTotalPaise)
      else -> 0L
    }
    val paidAmount = (totals.grandTotalPaise - khataAmount).coerceAtLeast(0L)
    if (normalizedMode == "CASH" && request.cashTenderedPaise > 0L && request.cashTenderedPaise < paidAmount) {
      throw IllegalArgumentException("Cash tendered is less than payable bill total.")
    }
    val changePaise = if (normalizedMode == "CASH" || (normalizedMode == "SPLIT" && request.cashTenderedPaise > 0L)) {
      KiranaMoney.calculateCashChangePaise(paidAmount, request.cashTenderedPaise)
    } else {
      0L
    }

    val now = System.currentTimeMillis()
    val billId = IdGenerator.newUuid()
    val billNumber = IdGenerator.newReferenceNumber("INV")

    val billItems = request.lines.mapIndexed { idx, line ->
      val calc = calcs[idx]
      SaleBillItemEntity(
        id = IdGenerator.newUuid(),
        shopId = request.shopId,
        billId = billId,
        productId = line.productId,
        variantId = line.variantId,
        productName = line.productName,
        variantLabel = line.variantLabel,
        unit = line.unit,
        qtyMilli = line.qtyMilli,
        returnedQtyMilli = 0L,
        unitPricePaise = line.unitPricePaise,
        purchaseCostPaise = line.purchaseCostPaise,
        discountPaise = line.discountPaise,
        gstBps = line.gstBps,
        taxablePaise = calc.taxablePaise,
        gstPaise = calc.gstPaise,
        lineTotalPaise = calc.totalPaise,
        isLooseWeight = line.isLooseWeight,
        isRupeeMode = line.isRupeeMode,
      )
    }

    val bill = SaleBillEntity(
      id = billId,
      shopId = request.shopId,
      billNumber = billNumber,
      idempotencyKey = request.idempotencyKey,
      actorUserId = request.actorUserId,
      customerId = customer?.id,
      customerName = customer?.name ?: "Walk-in Customer",
      subtotalPaise = totals.subtotalBeforeDiscountPaise,
      discountPaise = totals.lineDiscountsPaise + totals.billDiscountPaise,
      taxablePaise = totals.totalTaxablePaise,
      cgstPaise = totals.totalCgstPaise,
      sgstPaise = totals.totalSgstPaise,
      totalGstPaise = totals.totalGstPaise,
      grandTotalPaise = totals.grandTotalPaise,
      paymentMode = normalizedMode,
      cashTenderedPaise = request.cashTenderedPaise,
      cashChangePaise = changePaise,
      paidAmountPaise = paidAmount,
      khataAmountPaise = khataAmount,
      taxMode = request.taxMode.name,
      status = BillStatus.COMPLETED.name,
      returnedPaise = 0L,
      notes = request.notes.trim(),
      syncStatus = SyncStatus.PENDING.name,
      createdAt = now,
    )

    posKhataDao.insertSaleBill(bill)
    posKhataDao.insertSaleBillItems(billItems)

    // Deduct stock, consume FEFO batches, and log traceable StockMovements
    for (line in request.lines) {
      val prod = catalogDao.findProduct(request.shopId, line.productId) ?: continue
      val currentMilli = KiranaMoney.doubleToMilli(prod.stockQty)
      val afterMilli = (currentMilli - line.qtyMilli).coerceAtLeast(0L)
      tenantDao.upsertProduct(
        prod.copy(
          stockQty = KiranaMoney.milliToDouble(afterMilli),
          soldUnitsMilli = prod.soldUnitsMilli + line.qtyMilli,
          lastSoldAt = now,
          syncStatus = SyncStatus.PENDING.name,
          updatedAt = now,
        ),
      )

      if (!line.variantId.isNullOrBlank()) {
        catalogDao.findVariant(request.shopId, line.variantId)?.let { variant ->
          catalogDao.upsertVariant(
            variant.copy(
              stockMilli = (variant.stockMilli - line.qtyMilli).coerceAtLeast(0L),
              updatedAt = now,
            ),
          )
        }
      }

      // FEFO Batch consumption
      var toConsume = line.qtyMilli
      var consumedBatchId: String? = null
      val batches = catalogDao.getAvailableBatches(request.shopId, line.productId)
      for (batch in batches) {
        if (toConsume <= 0L) break
        val take = minOf(toConsume, batch.qtyRemainingMilli)
        if (consumedBatchId == null) consumedBatchId = batch.id
        catalogDao.upsertBatch(batch.copy(qtyRemainingMilli = batch.qtyRemainingMilli - take))
        toConsume -= take
      }

      catalogDao.insertMovement(
        StockMovementEntity(
          id = IdGenerator.newUuid(),
          shopId = request.shopId,
          productId = prod.id,
          productName = prod.name,
          variantId = line.variantId,
          batchId = consumedBatchId,
          movementType = StockMovementType.SALE_OUT.name,
          deltaMilli = -line.qtyMilli,
          balanceAfterMilli = afterMilli,
          referenceType = "sale_bill",
          referenceId = billId,
          reason = "POS Bill $billNumber (${KiranaMoney.formatMilli(line.qtyMilli, line.unit)})",
          actorUserId = request.actorUserId,
          createdAt = now,
        ),
      )
    }

    // Record financial transaction
    val itemSummary = billItems.joinToString(", ") {
      "${it.productName} x${KiranaMoney.formatMilli(it.qtyMilli, it.unit)}"
    }
    if (paidAmount > 0L) {
      tenantDao.insertTransaction(
        TransactionEntity(
          id = IdGenerator.newUuid(),
          shopId = request.shopId,
          actorUserId = request.actorUserId,
          customerId = customer?.id,
          referenceNumber = billNumber,
          idempotencyKey = "${request.idempotencyKey}_sale",
          linkedBillId = billId,
          txType = TransactionType.SALE.name,
          paymentMode = normalizedMode,
          amountPaise = paidAmount,
          notes = itemSummary.take(180),
          syncStatus = SyncStatus.PENDING.name,
          createdAt = now,
        ),
      )
    }

    // Update customer loyalty points, lastPurchaseAt, and Khata ledger if applicable
    if (customer != null) {
      val earnedPoints = if (totals.grandTotalPaise >= 5_000L) {
        (totals.grandTotalPaise / 10_000L).toInt().coerceAtLeast(1)
      } else {
        0
      }
      val newBalance = customer.khataBalancePaise + khataAmount
      tenantDao.upsertCustomer(
        customer.copy(
          khataBalancePaise = newBalance,
          loyaltyPoints = customer.loyaltyPoints + earnedPoints,
          lastPurchaseAt = now,
          syncStatus = SyncStatus.PENDING.name,
          updatedAt = now,
        ),
      )

      if (khataAmount > 0L) {
        posKhataDao.insertKhataEntry(
          KhataLedgerEntryEntity(
            id = IdGenerator.newUuid(),
            shopId = request.shopId,
            customerId = customer.id,
            entryType = KhataEntryType.CREDIT.name,
            billId = billId,
            billNumber = billNumber,
            itemsSummary = itemSummary,
            amountPaise = khataAmount,
            balanceAfterPaise = newBalance,
            paymentMode = normalizedMode,
            dueDateMillis = customer.dueDateMillis,
            idempotencyKey = "${request.idempotencyKey}_khata",
            notes = request.notes.trim().ifEmpty { "POS Khata Bill $billNumber" },
            actorUserId = request.actorUserId,
            createdAt = now,
          ),
        )
        tenantDao.insertTransaction(
          TransactionEntity(
            id = IdGenerator.newUuid(),
            shopId = request.shopId,
            actorUserId = request.actorUserId,
            customerId = customer.id,
            referenceNumber = "$billNumber-KH",
            idempotencyKey = "${request.idempotencyKey}_khata_tx",
            linkedBillId = billId,
            txType = TransactionType.KHATA_CREDIT.name,
            paymentMode = "KHATA",
            amountPaise = khataAmount,
            notes = itemSummary.take(180),
            syncStatus = SyncStatus.PENDING.name,
            createdAt = now,
          ),
        )
      }
    }

    if (!request.resumedHeldBillId.isNullOrBlank()) {
      posKhataDao.deleteHeldBill(request.shopId, request.resumedHeldBillId)
    }

    enqueuePosSync(
      shopId = request.shopId,
      entityType = "sale_bill",
      entityId = billId,
      operation = "CREATE",
      idempotencyKey = request.idempotencyKey,
      payload = mapOf(
        "billId" to billId,
        "billNumber" to billNumber,
        "grandTotalPaise" to totals.grandTotalPaise,
        "paymentMode" to normalizedMode,
        "itemCount" to billItems.size,
      ),
    )

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = request.shopId,
        actorUserId = request.actorUserId,
        action = "POS_BILL_COMPLETED",
        entityType = "sale_bill",
        entityId = billId,
        summary = "Completed $billNumber (${normalizedMode}) total ₹${totals.grandTotalPaise / 100.0}",
        createdAt = now,
      ),
    )

    CompletedBillResult(bill = bill, items = billItems, duplicatePrevented = false)
  }

  suspend fun returnBillItems(
    actorUserId: String,
    shopId: String,
    billId: String,
    itemIdToReturnMilli: Map<String, Long>,
    refundMode: String, // CASH, UPI, KHATA_ADJUST
    reason: String,
    idempotencyKey: String,
  ): Result<SaleBillEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.BILLING_CREATE)
    val bill = posKhataDao.findSaleBill(shopId, billId)
      ?: throw IllegalArgumentException("Bill not found.")
    val items = posKhataDao.getBillItems(shopId, billId)
    val requestedItems = items.filter { (itemIdToReturnMilli[it.id] ?: 0L) > 0L }
    require(requestedItems.isNotEmpty()) { "Select at least one item quantity to return." }

    val now = System.currentTimeMillis()
    var refundPaise = 0L

    for (item in requestedItems) {
      val reqMilli = itemIdToReturnMilli[item.id] ?: 0L
      val returnableMilli = (item.qtyMilli - item.returnedQtyMilli).coerceAtLeast(0L)
      val actualReturnMilli = reqMilli.coerceAtMost(returnableMilli)
      if (actualReturnMilli <= 0L) continue

      val itemRefund = if (actualReturnMilli == item.qtyMilli) {
        item.lineTotalPaise
      } else {
        KiranaMoney.lineGrossPaise(
          unitPricePaise = (item.lineTotalPaise * KiranaMoney.MILLI_SCALE) / item.qtyMilli.coerceAtLeast(1L),
          qtyMilli = actualReturnMilli,
        ).coerceAtMost(item.lineTotalPaise)
      }
      refundPaise += itemRefund

      posKhataDao.updateSaleBillItem(
        item.copy(returnedQtyMilli = item.returnedQtyMilli + actualReturnMilli),
      )

      catalogDao.findProduct(shopId, item.productId)?.let { prod ->
        val afterMilli = KiranaMoney.doubleToMilli(prod.stockQty) + actualReturnMilli
        tenantDao.upsertProduct(
          prod.copy(
            stockQty = KiranaMoney.milliToDouble(afterMilli),
            syncStatus = SyncStatus.PENDING.name,
            updatedAt = now,
          ),
        )
        if (!item.variantId.isNullOrBlank()) {
          catalogDao.findVariant(shopId, item.variantId)?.let { v ->
            catalogDao.upsertVariant(v.copy(stockMilli = v.stockMilli + actualReturnMilli, updatedAt = now))
          }
        }
        catalogDao.insertMovement(
          StockMovementEntity(
            id = IdGenerator.newUuid(),
            shopId = shopId,
            productId = prod.id,
            productName = prod.name,
            variantId = item.variantId,
            movementType = StockMovementType.SALE_RETURN_IN.name,
            deltaMilli = actualReturnMilli,
            balanceAfterMilli = afterMilli,
            referenceType = "sale_return",
            referenceId = billId,
            reason = reason.ifBlank { "Return against ${bill.billNumber}" },
            actorUserId = actorUserId,
            createdAt = now,
          ),
        )
      }
    }

    require(refundPaise > 0L) { "Selected items have already been returned." }

    val updatedItems = posKhataDao.getBillItems(shopId, billId)
    val allReturned = updatedItems.all { it.returnedQtyMilli >= it.qtyMilli }
    val newReturnedTotal = (bill.returnedPaise + refundPaise).coerceAtMost(bill.grandTotalPaise)
    val updatedBill = bill.copy(
      status = if (allReturned) BillStatus.RETURNED.name else BillStatus.PARTIALLY_RETURNED.name,
      returnedPaise = newReturnedTotal,
      syncStatus = SyncStatus.PENDING.name,
    )
    posKhataDao.updateSaleBill(updatedBill)

    val ref = IdGenerator.newReferenceNumber("RET")
    tenantDao.insertTransaction(
      TransactionEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        customerId = bill.customerId,
        referenceNumber = ref,
        idempotencyKey = idempotencyKey,
        linkedBillId = bill.id,
        txType = TransactionType.SALE_RETURN.name,
        paymentMode = refundMode,
        amountPaise = refundPaise,
        notes = "Return for ${bill.billNumber}: $reason",
        syncStatus = SyncStatus.PENDING.name,
        createdAt = now,
      ),
    )

    if (refundMode == "KHATA_ADJUST" && bill.customerId != null) {
      tenantDao.findCustomer(shopId, bill.customerId)?.let { customer ->
        val nextBal = (customer.khataBalancePaise - refundPaise).coerceAtLeast(0L)
        tenantDao.upsertCustomer(
          customer.copy(khataBalancePaise = nextBal, syncStatus = SyncStatus.PENDING.name, updatedAt = now),
        )
        posKhataDao.insertKhataEntry(
          KhataLedgerEntryEntity(
            id = IdGenerator.newUuid(),
            shopId = shopId,
            customerId = customer.id,
            entryType = KhataEntryType.RETURN_ADJUSTMENT.name,
            billId = bill.id,
            billNumber = bill.billNumber,
            itemsSummary = reason.ifBlank { "Bill return refund" },
            amountPaise = refundPaise,
            balanceAfterPaise = nextBal,
            paymentMode = "RETURN",
            idempotencyKey = "${idempotencyKey}_kh_ret",
            notes = "Return adjustment for ${bill.billNumber}",
            actorUserId = actorUserId,
            createdAt = now,
          ),
        )
      }
    }

    enqueuePosSync(
      shopId = shopId,
      entityType = "sale_return",
      entityId = bill.id,
      operation = "RETURN",
      idempotencyKey = idempotencyKey,
      payload = mapOf(
        "billId" to bill.id,
        "refundPaise" to refundPaise,
        "refundMode" to refundMode,
      ),
    )

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "POS_BILL_RETURNED",
        entityType = "sale_bill",
        entityId = bill.id,
        summary = "Refunded ₹${refundPaise / 100.0} on ${bill.billNumber} via $refundMode",
        createdAt = now,
      ),
    )

    updatedBill
  }

  private suspend fun enqueuePosSync(
    shopId: String,
    entityType: String,
    entityId: String,
    operation: String,
    idempotencyKey: String,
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
        idempotencyKey = idempotencyKey,
        payloadJson = JsonCodec.encode(payload),
        status = SyncStatus.PENDING.name,
        createdAt = now,
        updatedAt = now,
      ),
    )
  }
}
