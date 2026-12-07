package com.example

import com.example.core.money.DiscountType
import com.example.core.money.KiranaMoney
import com.example.core.money.TaxMode
import com.example.core.payments.UpiQrGenerator
import com.example.core.printing.EscPosTicketFormatter
import com.example.core.printing.ThermalWidth
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.local.AuditEventEntity
import com.example.data.local.AuthDao
import com.example.data.local.BillStatus
import com.example.data.local.CatalogInventoryDao
import com.example.data.local.ConflictResolutionStrategy
import com.example.data.local.CustomerEntity
import com.example.data.local.HeldBillEntity
import com.example.data.local.KhataEntryType
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.PermissionEntity
import com.example.data.local.PosKhataDao
import com.example.data.local.ProductEntity
import com.example.data.local.ProductVariantEntity
import com.example.data.local.PurchaseInvoiceEntity
import com.example.data.local.PurchaseInvoiceItemEntity
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.PurchaseOrderItemEntity
import com.example.data.local.PurchaseOrderStatus
import com.example.data.local.PurchaseSupplierDao
import com.example.data.local.RbacShopDao
import com.example.data.local.RoleEntity
import com.example.data.local.RolePermissionCrossRef
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.SessionEntity
import com.example.data.local.ShopEntity
import com.example.data.local.ShopMembershipEntity
import com.example.data.local.ShopMembershipView
import com.example.data.local.StockBatchEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementType
import com.example.data.local.StockTransferEntity
import com.example.data.local.SubscriptionRecordEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.UserEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.InventoryPurchaseRepository
import com.example.data.repository.KhataRepository
import com.example.data.repository.KiranaRepository
import com.example.data.repository.PosCartLineInput
import com.example.data.repository.PosCheckoutRequest
import com.example.data.repository.PosRepository
import com.example.data.repository.PurchaseLineInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Comprehensive Unit, Integration, and End-to-End tests covering OSKHETRI Part 2:
 * - Monetary arithmetic, GST inclusive/exclusive, loose-weight, rupee-worth qty
 * - Smart POS checkout, FEFO batch depletion, duplicate prevention, hold/resume, sales returns
 * - UPI QR generation & ESC/POS 58mm/80mm thermal ticket formatting
 * - Digital Khata opening balances, credit limits, overdue flags, settlements, reconciliation
 * - Inventory adjustments, damaged write-offs, expiry/dead/velocity insights, inter-store transfers
 * - Purchase orders, receiving invoices, purchase returns, supplier payments
 * - Offline airplane-mode billing, simulated app restart persistence, sync conflicts & backup recovery
 */
class KiranaOperationsTest {

  private lateinit var authDao: OpsMemoryAuthDao
  private lateinit var rbacDao: OpsMemoryRbacDao
  private lateinit var tenantDao: OpsMemoryTenantDao
  private lateinit var catalogDao: OpsMemoryCatalogDao
  private lateinit var posKhataDao: OpsMemoryPosKhataDao
  private lateinit var purchaseDao: OpsMemoryPurchaseDao

  private lateinit var authRepo: AuthRepository
  private lateinit var kiranaRepo: KiranaRepository
  private lateinit var posRepo: PosRepository
  private lateinit var khataRepo: KhataRepository
  private lateinit var invPurchaseRepo: InventoryPurchaseRepository

  @Before
  fun setUp() {
    authDao = OpsMemoryAuthDao()
    tenantDao = OpsMemoryTenantDao()
    rbacDao = OpsMemoryRbacDao(authDao)
    catalogDao = OpsMemoryCatalogDao(tenantDao)
    posKhataDao = OpsMemoryPosKhataDao()
    purchaseDao = OpsMemoryPurchaseDao()

    val guard = TenantAuthorizationGuard(rbacDao, tenantDao)
    authRepo = AuthRepository(authDao, rbacDao, tenantDao)
    kiranaRepo = KiranaRepository(authDao, rbacDao, tenantDao, guard)
    posRepo = PosRepository(tenantDao, catalogDao, posKhataDao, guard)
    khataRepo = KhataRepository(tenantDao, posKhataDao, guard)
    invPurchaseRepo = InventoryPurchaseRepository(tenantDao, rbacDao, catalogDao, purchaseDao, guard)
  }

  @Test
  fun `exact money math handles loose weights rupee worth inclusive and exclusive gst and change`() {
    // 1. Rupee-based quantity: ₹50 Sugar at ₹44/kg -> 1136 milli-kg (1.136 kg)
    val qtyMilli = KiranaMoney.quantityMilliForRupeeAmount(targetAmountPaise = 5000L, unitPricePaise = 4400L)
    assertEquals(1136L, qtyMilli)

    // 2. Inclusive GST 5% on ₹105 -> taxable ₹100.00, GST ₹5.00 (CGST ₹2.50, SGST ₹2.50)
    val inclusive = KiranaMoney.calculateLine(
      unitPricePaise = 10500L,
      qtyMilli = 1000L,
      gstBps = 500,
      discountPaise = 0L,
      taxMode = TaxMode.INCLUSIVE,
    )
    assertEquals(10500L, inclusive.totalPaise)
    assertEquals(10000L, inclusive.taxablePaise)
    assertEquals(500L, inclusive.gstPaise)
    assertEquals(250L, inclusive.cgstPaise)
    assertEquals(250L, inclusive.sgstPaise)

    // 3. Exclusive GST 18% on ₹100 with ₹10 discount -> taxable ₹90.00, GST ₹16.20, total ₹106.20
    val exclusive = KiranaMoney.calculateLine(
      unitPricePaise = 10000L,
      qtyMilli = 1000L,
      gstBps = 1800,
      discountPaise = 1000L,
      taxMode = TaxMode.EXCLUSIVE,
    )
    assertEquals(9000L, exclusive.taxablePaise)
    assertEquals(1620L, exclusive.gstPaise)
    assertEquals(10620L, exclusive.totalPaise)

    // 4. Bill percent discount 10% on ₹200 -> grand total ₹180, change from ₹500 -> ₹320
    val billTotals = KiranaMoney.calculateBillTotals(
      lines = listOf(KiranaMoney.calculateLine(20000L, 1000L, 500, 0L, TaxMode.INCLUSIVE)),
      billDiscountType = DiscountType.PERCENT_BPS,
      billDiscountValue = 1000L,
    )
    assertEquals(2000L, billTotals.billDiscountPaise)
    assertEquals(18000L, billTotals.grandTotalPaise)
    assertEquals(32000L, KiranaMoney.calculateCashChangePaise(billTotals.grandTotalPaise, 50000L))
  }

  @Test
  fun `pos checkout fefo batches duplicate prevention hold resume returns upi qr and thermal ticket work end to end`() = runTest {
    val owner = authRepo.signup("Anil Sharma", "anil@sharmamart.in", "9876500001", "Pass1234", "Sharma Kirana", "Jaipur", "Rajasthan") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!
    kiranaRepo.updateShopDetails(owner.user.id, shopId, "Sharma Kirana", "Jaipur", "Rajasthan", "08ABCDE1234F1Z5", "sharma@okaxis").getOrThrow()

    // Create Sugar product with opening batch (expiring sooner) + variant
    val sugar = invPurchaseRepo.saveProductRich(
      actorUserId = owner.user.id,
      shopId = shopId,
      sku = "SUGAR-LOOSE",
      barcode = "8900011223344",
      name = "Refined Sugar",
      category = "Staples",
      brand = "Madhur",
      packSize = "Loose",
      unit = "kg",
      purchaseCostPaise = 3800L,
      mrpPaise = 4800L,
      sellingPricePaise = 4400L,
      gstBps = 500,
      hsnCode = "1701",
      isTaxInclusive = true,
      imageUri = "",
      isQuickShortcut = true,
      stockQtyMilli = 10_000L,
      reorderLevelMilli = 2_000L,
      batchNumber = "B-EARLY",
      expiryDateMillis = System.currentTimeMillis() + 5L * 86_400_000L,
    ).getOrThrow()

    val variant = invPurchaseRepo.saveVariant(
      actorUserId = owner.user.id,
      shopId = shopId,
      productId = sugar.id,
      variantName = "5kg Family Pack",
      packSize = "5kg",
      skuSuffix = "5KG",
      barcode = "8900011229999",
      purchaseCostPaise = 18500L,
      mrpPaise = 23500L,
      sellingPricePaise = 21500L,
      stockMilli = 5_000L,
    ).getOrThrow()

    // Hold a cart first and verify serialized restore
    val held = posRepo.holdBill(
      actorUserId = owner.user.id,
      shopId = shopId,
      label = "Counter Hold 1",
      customerId = null,
      customerName = "Walk-in",
      taxMode = TaxMode.INCLUSIVE,
      discountType = DiscountType.FLAT_PAISE,
      discountValue = 0L,
      lines = listOf(
        PosCartLineInput(
          productId = sugar.id,
          variantId = variant.id,
          productName = sugar.name,
          variantLabel = variant.variantName,
          unit = sugar.unit,
          qtyMilli = 1_500L, // 1.5 units loose
          unitPricePaise = variant.sellingPricePaise,
          purchaseCostPaise = variant.purchaseCostPaise,
          gstBps = sugar.gstBps,
          isLooseWeight = true,
        ),
      ),
    ).getOrThrow()
    val restoredLines = posRepo.parseHeldCartLines(held)
    assertEquals(1, restoredLines.size)
    assertEquals(1_500L, restoredLines.first().qtyMilli)

    // Complete POS bill using exact idempotency key and resumed held bill
    val checkoutKey = "pos-idemp-001"
    val request = PosCheckoutRequest(
      actorUserId = owner.user.id,
      shopId = shopId,
      idempotencyKey = checkoutKey,
      lines = restoredLines,
      paymentMode = "CASH",
      taxMode = TaxMode.INCLUSIVE,
      cashTenderedPaise = 50_000L,
      resumedHeldBillId = held.id,
    )
    val firstResult = posRepo.completeBill(request).getOrThrow()
    assertFalse(firstResult.duplicatePrevented)
    assertEquals(32_250L, firstResult.bill.grandTotalPaise)
    assertEquals(17_750L, firstResult.bill.cashChangePaise)
    assertTrue(posKhataDao.observeHeldBills(shopId).first().isEmpty())

    // Retrying with same idempotencyKey MUST prevent duplicate transaction and NOT deduct stock again
    val duplicateAttempt = posRepo.completeBill(request).getOrThrow()
    assertTrue(duplicateAttempt.duplicatePrevented)
    assertEquals(firstResult.bill.id, duplicateAttempt.bill.id)

    val updatedProd = catalogDao.findProduct(shopId, sugar.id)!!
    assertEquals(8.5, updatedProd.stockQty, 0.001)
    assertEquals(3_500L, catalogDao.findVariant(shopId, variant.id)!!.stockMilli)
    assertEquals(8_500L, catalogDao.getAvailableBatches(shopId, sugar.id).first().qtyRemainingMilli)

    // UPI QR & ESC/POS 58mm/80mm validation
    val upiUri = UpiQrGenerator.buildUpiUri("sharma@okaxis", "Sharma Kirana", firstResult.bill.grandTotalPaise, "Bill", firstResult.bill.billNumber)
    assertTrue(upiUri.startsWith("upi://pay?pa=sharma@okaxis"))
    val qr = UpiQrGenerator.encodeQrMatrix(upiUri, 64)
    assertTrue(qr.size >= 64)

    val shop = rbacDao.findShopById(shopId)
    val ticket58 = EscPosTicketFormatter.buildReadableTicket(shop, firstResult.bill, firstResult.items, ThermalWidth.MM_58)
    assertTrue(ticket58.contains("SHARMA KIRANA"))
    assertTrue(ticket58.contains(firstResult.bill.billNumber))
    val escBytes = EscPosTicketFormatter.buildEscPosBytes(shop, firstResult.bill, firstResult.items, ThermalWidth.MM_80)
    assertEquals(0x1B.toByte(), escBytes[0]) // ESC @ init header

    // Partial sales return restores 500 milli (0.5) back to stock & variant
    val itemId = firstResult.items.first().id
    val returnedBill = posRepo.returnBillItems(
      actorUserId = owner.user.id,
      shopId = shopId,
      billId = firstResult.bill.id,
      itemIdToReturnMilli = mapOf(itemId to 500L),
      refundMode = "CASH",
      reason = "Damaged pack",
      idempotencyKey = "ret-001",
    ).getOrThrow()
    assertEquals(BillStatus.PARTIALLY_RETURNED.name, returnedBill.status)
    assertEquals(9.0, catalogDao.findProduct(shopId, sugar.id)!!.stockQty, 0.001)
    assertEquals(4_000L, catalogDao.findVariant(shopId, variant.id)!!.stockMilli)
  }

  @Test
  fun `khata opening balance limit guard overdue status settlements and ledger reconciliation stay 100 percent consistent`() = runTest {
    val owner = authRepo.signup("Meera Joshi", "meera@joshistore.in", "9876500002", "Pass1234", "Joshi Provisions", "Pune", "Maharashtra") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    val pastDue = System.currentTimeMillis() - 2L * 86_400_000L
    val customer = khataRepo.upsertCustomerAccount(
      actorUserId = owner.user.id,
      shopId = shopId,
      name = "Rajesh Kulkarni",
      phone = "9820011223",
      openingBalancePaise = 20_000L, // ₹200 opening balance
      creditLimitPaise = 100_000L, // ₹1000 limit
      dueDateMillis = pastDue,
      whatsappOptIn = true,
      notes = "Old diary carry-forward",
    ).getOrThrow()

    assertTrue(khataRepo.isOverdue(customer))

    // Credit limit enforced: ₹900 credit on ₹200 due = ₹1100 > ₹1000 -> fails
    val overLimit = khataRepo.recordKhataEntry(
      actorUserId = owner.user.id,
      shopId = shopId,
      customerId = customer.id,
      entryType = KhataEntryType.CREDIT,
      amountPaise = 90_000L,
      itemsSummary = "Oil Tin",
      enforceCreditLimit = true,
    )
    assertTrue(overLimit.isFailure)

    // Valid credit ₹500 -> balance ₹700
    khataRepo.recordKhataEntry(
      actorUserId = owner.user.id,
      shopId = shopId,
      customerId = customer.id,
      entryType = KhataEntryType.CREDIT,
      amountPaise = 50_000L,
      itemsSummary = "Rice 10kg",
      enforceCreditLimit = true,
    ).getOrThrow()

    // Partial settlement ₹300 -> balance ₹400
    khataRepo.recordKhataEntry(
      actorUserId = owner.user.id,
      shopId = shopId,
      customerId = customer.id,
      entryType = KhataEntryType.PAYMENT,
      amountPaise = 30_000L,
      paymentMode = "UPI",
      itemsSummary = "Partial UPI settlement",
    ).getOrThrow()

    val reportPartial = khataRepo.verifyCustomerReconciliation(shopId, customer.id)
    assertTrue(reportPartial.isReconciled)
    assertEquals(40_000L, reportPartial.storedBalancePaise)
    assertEquals(70_000L, reportPartial.totalCreditsPaise)
    assertEquals(30_000L, reportPartial.totalPaymentsPaise)

    // Full settlement ₹400 -> balance ₹0 and overdue cleared
    khataRepo.recordKhataEntry(
      actorUserId = owner.user.id,
      shopId = shopId,
      customerId = customer.id,
      entryType = KhataEntryType.PAYMENT,
      amountPaise = 40_000L,
      paymentMode = "CASH",
      itemsSummary = "Full balance settled",
    ).getOrThrow()

    val reportFull = khataRepo.verifyCustomerReconciliation(shopId, customer.id)
    assertTrue(reportFull.isReconciled)
    assertEquals(0L, reportFull.storedBalancePaise)
    assertFalse(khataRepo.isOverdue(tenantDao.findCustomer(shopId, customer.id)!!))
  }

  @Test
  fun `inventory adjustments valuation transfers and full purchase lifecycle work with traceability`() = runTest {
    val owner = authRepo.signup("Vikram Rao", "vikram@raokirana.in", "9876500003", "Pass1234", "Rao Main Store", "Hyderabad", "Telangana") as AuthResult.Authenticated
    val shopA = owner.session.activeShopId!!
    val branchB = authRepo.createAdditionalShop(owner.user.id, owner.session.id, "Rao Branch 2", "Secunderabad", "Telangana", "", "").getOrThrow()

    val dal = invPurchaseRepo.saveProductRich(
      actorUserId = owner.user.id,
      shopId = shopA,
      sku = "TOOR-1KG",
      barcode = "8902222333344",
      name = "Toor Dal",
      category = "Pulses",
      brand = "Tata Sampann",
      packSize = "1kg",
      unit = "kg",
      purchaseCostPaise = 13000L,
      mrpPaise = 16500L,
      sellingPricePaise = 15500L,
      gstBps = 0,
      hsnCode = "0713",
      isTaxInclusive = true,
      imageUri = "",
      isQuickShortcut = false,
      stockQtyMilli = 10_000L,
      reorderLevelMilli = 12_000L, // intentionally low to test reorder suggestions
      batchNumber = "OPEN-1",
    ).getOrThrow()

    // Damage write-off 1kg -> 9kg left
    invPurchaseRepo.adjustStock(owner.user.id, shopA, dal.id, StockMovementType.DAMAGED_OUT, 1_000L, "Torn sack").getOrThrow()
    assertEquals(9.0, catalogDao.findProduct(shopA, dal.id)!!.stockQty, 0.001)

    // Inter-store transfer 3kg to Branch 2 -> Shop A 6kg, Branch 2 3kg
    val transfer = invPurchaseRepo.transferStockBetweenStores(owner.user.id, shopA, branchB.id, dal.id, 3_000L, "Urgent branch request").getOrThrow()
    assertEquals("COMPLETED", transfer.status)
    assertEquals(6.0, catalogDao.findProduct(shopA, dal.id)!!.stockQty, 0.001)
    assertEquals(3.0, catalogDao.findProductBySku(branchB.id, "TOOR-1KG")!!.stockQty, 0.001)

    // Supplier, PO, Receive Invoice (+20kg), Purchase Return (-2kg), Supplier Payment
    val supplier = invPurchaseRepo.upsertSupplier(owner.user.id, shopA, "Metro Cash & Carry", "9849012345", "36ABCDE9999K1Z2", "Hyderabad", 15).getOrThrow()
    val po = invPurchaseRepo.createPurchaseOrder(
      actorUserId = owner.user.id,
      shopId = shopA,
      supplierId = supplier.id,
      lines = listOf(PurchaseLineInput(dal.id, dal.name, dal.unit, 20_000L, 12500L, 0)),
      notes = "Weekly pulse restock",
    ).getOrThrow()
    assertEquals(PurchaseOrderStatus.ORDERED.name, po.status)

    val poItems = purchaseDao.getPurchaseOrderItems(shopA, po.id)
    val invoice = invPurchaseRepo.recordPurchaseInvoiceOrReturn(
      actorUserId = owner.user.id,
      shopId = shopA,
      supplierId = supplier.id,
      invoiceNumber = "MTR-8891",
      lines = poItems.map { PurchaseLineInput(it.productId, it.productName, it.unit, it.orderedQtyMilli, it.unitCostPaise, it.gstBps, "B-NEW") },
      paidPaise = 100_000L, // ₹1000 paid out of ₹2500
      paymentMode = "BANK",
      isReturn = false,
      poId = po.id,
    ).getOrThrow()

    assertEquals(PurchaseOrderStatus.RECEIVED.name, purchaseDao.findPurchaseOrder(shopA, po.id)!!.status)
    assertEquals(26.0, catalogDao.findProduct(shopA, dal.id)!!.stockQty, 0.001)
    assertEquals(150_000L, purchaseDao.findSupplier(shopA, supplier.id)!!.outstandingDuePaise)

    // Purchase Return of 2kg @ ₹125 = ₹250 -> due drops from ₹1500 to ₹1250, stock becomes 24kg
    invPurchaseRepo.recordPurchaseInvoiceOrReturn(
      actorUserId = owner.user.id,
      shopId = shopA,
      supplierId = supplier.id,
      invoiceNumber = "MTR-RET-1",
      lines = listOf(PurchaseLineInput(dal.id, dal.name, dal.unit, 2_000L, 12500L, 0)),
      paidPaise = 0L,
      paymentMode = "BANK",
      isReturn = true,
    ).getOrThrow()
    assertEquals(24.0, catalogDao.findProduct(shopA, dal.id)!!.stockQty, 0.001)
    assertEquals(125_000L, purchaseDao.findSupplier(shopA, supplier.id)!!.outstandingDuePaise)

    // Pay remaining ₹1250 due -> ₹0 outstanding
    invPurchaseRepo.recordSupplierPayment(owner.user.id, shopA, supplier.id, 125_000L, "UPI", invoice.id, "Settled MTR-8891").getOrThrow()
    assertEquals(0L, purchaseDao.findSupplier(shopA, supplier.id)!!.outstandingDuePaise)

    // Valuation & Dead-stock check
    val insights = invPurchaseRepo.computeInventoryInsights(tenantDao.getProductsSnapshot(shopA), catalogDao.observeBatches(shopA).first())
    assertTrue(insights.costValuationPaise > 0L)
    assertTrue(insights.retailValuationPaise > insights.costValuationPaise)
    assertTrue(insights.deadStockProducts.any { it.id == dal.id })
    assertTrue(catalogDao.getMovementsSnapshot(shopA).size >= 4)
  }

  @Test
  fun `offline airplane billing app restart persistence sync conflict resolution and backup recovery succeed`() = runTest {
    val owner = authRepo.signup("Offline Trader", "offline@oskhetri.in", "9876500099", "Pass1234", "Offline Kirana", "Indore", "MP") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    val atta = invPurchaseRepo.saveProductRich(
      actorUserId = owner.user.id,
      shopId = shopId,
      sku = "ATTA-10KG",
      barcode = "8909998887771",
      name = "Chakki Atta 10kg",
      category = "Flour",
      brand = "Aashirvaad",
      packSize = "10kg",
      unit = "bag",
      purchaseCostPaise = 36000L,
      mrpPaise = 42000L,
      sellingPricePaise = 40000L,
      gstBps = 0,
      hsnCode = "1101",
      isTaxInclusive = true,
      imageUri = "",
      isQuickShortcut = true,
      stockQtyMilli = 15_000L,
      reorderLevelMilli = 3_000L,
    ).getOrThrow()

    val cust = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Deepak Sahu", "9811122233", 0L, 200_000L, null, true).getOrThrow()

    // Simulate Airplane / Offline Billing on Khata
    val billResult = posRepo.completeBill(
      PosCheckoutRequest(
        actorUserId = owner.user.id,
        shopId = shopId,
        idempotencyKey = "offline-bill-1",
        lines = listOf(PosCartLineInput(atta.id, null, atta.name, "", atta.unit, 2_000L, atta.sellingPricePaise, atta.purchaseCostPaise, 0L, 0)),
        paymentMode = "KHATA",
        customerId = cust.id,
      ),
    ).getOrThrow()
    assertEquals(80_000L, billResult.bill.khataAmountPaise)

    val offlineSync = kiranaRepo.processSyncQueue(owner.user.id, shopId, isOnline = false).getOrThrow()
    assertTrue(offlineSync.remainingPendingCount >= 2)
    assertEquals(0, offlineSync.syncedCount)

    // Export backup before restart/recovery test
    val backupJson = kiranaRepo.buildTenantBackupJson(owner.user.id, shopId).getOrThrow()

    // Simulate App Restart: fresh repository instances backed by same persisted DAO store
    val guard2 = TenantAuthorizationGuard(rbacDao, tenantDao)
    val kiranaRepoAfterRestart = KiranaRepository(authDao, rbacDao, tenantDao, guard2)
    val khataRepoAfterRestart = KhataRepository(tenantDao, posKhataDao, guard2)

    val reconAfterRestart = khataRepoAfterRestart.verifyCustomerReconciliation(shopId, cust.id)
    assertTrue(reconAfterRestart.isReconciled)
    assertEquals(80_000L, reconAfterRestart.storedBalancePaise)

    // Flag and resolve sync conflict before reconnecting
    val pendingItem = tenantDao.getPendingSyncItems(shopId).first()
    kiranaRepoAfterRestart.flagSyncConflict(owner.user.id, shopId, pendingItem.id, "{\"remoteVersion\":2}").getOrThrow()
    assertEquals(SyncStatus.CONFLICT.name, tenantDao.observeSyncQueue(shopId).first().first { it.id == pendingItem.id }.status)

    kiranaRepoAfterRestart.resolveSyncConflict(owner.user.id, shopId, pendingItem.id, ConflictResolutionStrategy.KEEP_LOCAL).getOrThrow()
    val reconnectedSync = kiranaRepoAfterRestart.processSyncQueue(owner.user.id, shopId, isOnline = true).getOrThrow()
    assertTrue(reconnectedSync.syncedCount >= 1)
    assertEquals(0, reconnectedSync.remainingPendingCount)

    // Wipe a product and recover cleanly from Backup JSON
    kiranaRepoAfterRestart.deleteProduct(owner.user.id, shopId, atta.id).getOrThrow()
    assertTrue(tenantDao.getProductsSnapshot(shopId).isEmpty())

    val restoredCount = kiranaRepoAfterRestart.restoreFromBackupJson(owner.user.id, shopId, backupJson).getOrThrow()
    assertTrue(restoredCount >= 2)
    assertNotNull(catalogDao.findProductBySku(shopId, "ATTA-10KG"))
  }
}

// --- Pure JVM In-Memory DAO Implementations for Part 1 & Part 2 E2E Tests ---

internal class OpsMemoryAuthDao : AuthDao {
  val users = MutableStateFlow<Map<String, UserEntity>>(emptyMap())
  private val sessions = MutableStateFlow<Map<String, SessionEntity>>(emptyMap())
  override suspend fun insertUser(user: UserEntity) { users.value = users.value + (user.id to user) }
  override suspend fun updateUser(user: UserEntity) { users.value = users.value + (user.id to user) }
  override suspend fun findUserByEmail(email: String) = users.value.values.firstOrNull { it.email.equals(email, true) }
  override suspend fun findUserById(userId: String) = users.value[userId]
  override fun observeUser(userId: String): Flow<UserEntity?> = users.map { it[userId] }
  override suspend fun findUserByResetToken(token: String) = users.value.values.firstOrNull { it.resetToken == token }
  override suspend fun countUsers() = users.value.size
  override suspend fun insertSession(session: SessionEntity) { sessions.value = sessions.value + (session.id to session) }
  override suspend fun updateSession(session: SessionEntity) { sessions.value = sessions.value + (session.id to session) }
  override suspend fun findSessionByTokenHash(tokenHash: String) = sessions.value.values.firstOrNull { it.tokenHash == tokenHash }
  override suspend fun findSessionById(sessionId: String) = sessions.value[sessionId]
  override fun observeUserSessions(userId: String) = sessions.map { m -> m.values.filter { it.userId == userId } }
  override suspend fun updateActiveShop(sessionId: String, shopId: String, now: Long) {
    sessions.value[sessionId]?.let { sessions.value = sessions.value + (sessionId to it.copy(activeShopId = shopId, lastActiveAt = now)) }
  }
  override suspend fun revokeSession(sessionId: String, now: Long) {
    sessions.value[sessionId]?.let { sessions.value = sessions.value + (sessionId to it.copy(isRevoked = true, revokedAt = now)) }
  }
  override suspend fun revokeOtherSessions(userId: String, keepSessionId: String, now: Long) {
    sessions.value = sessions.value.mapValues { (id, s) -> if (s.userId == userId && id != keepSessionId) s.copy(isRevoked = true, revokedAt = now) else s }
  }
  override suspend fun revokeAllUserSessions(userId: String, now: Long) {
    sessions.value = sessions.value.mapValues { (_, s) -> if (s.userId == userId) s.copy(isRevoked = true, revokedAt = now) else s }
  }
  override suspend fun updateUserPreferredLanguage(userId: String, languageCode: String, now: Long) {
    users.value[userId]?.let { u ->
      users.value = users.value + (userId to u.copy(preferredLanguage = languageCode, updatedAt = now))
    }
  }
}

internal class OpsMemoryRbacDao(private val authDao: OpsMemoryAuthDao) : RbacShopDao {
  private val roles = MutableStateFlow<Map<String, RoleEntity>>(emptyMap())
  private val permissions = MutableStateFlow<Map<String, PermissionEntity>>(emptyMap())
  private val rolePerms = mutableSetOf<RolePermissionCrossRef>()
  private val shops = MutableStateFlow<Map<String, ShopEntity>>(emptyMap())
  private val memberships = MutableStateFlow<Map<String, ShopMembershipEntity>>(emptyMap())
  private val subscriptions = MutableStateFlow<Map<String, SubscriptionRecordEntity>>(emptyMap())

  override suspend fun insertRoles(roles: List<RoleEntity>) { this.roles.value = this.roles.value + roles.associateBy { it.id } }
  override suspend fun insertPermissions(permissions: List<PermissionEntity>) { this.permissions.value = this.permissions.value + permissions.associateBy { it.id } }
  override suspend fun insertRolePermissions(crossRefs: List<RolePermissionCrossRef>) { rolePerms.addAll(crossRefs) }
  override suspend fun getAllRoles() = roles.value.values.toList()
  override suspend fun findRoleByCode(code: String) = roles.value.values.firstOrNull { it.code == code }
  override suspend fun getPermissionKeysForRole(roleId: String): List<String> {
    val ids = rolePerms.filter { it.roleId == roleId }.map { it.permissionId }.toSet()
    return permissions.value.values.filter { it.id in ids }.map { it.permKey }
  }
  override suspend fun insertShop(shop: ShopEntity) { shops.value = shops.value + (shop.id to shop) }
  override suspend fun updateShop(shop: ShopEntity) { shops.value = shops.value + (shop.id to shop) }
  override suspend fun findShopById(shopId: String) = shops.value[shopId]
  override suspend fun insertMembership(membership: ShopMembershipEntity) { memberships.value = memberships.value + (membership.id to membership) }
  override suspend fun updateMembership(membership: ShopMembershipEntity) { memberships.value = memberships.value + (membership.id to membership) }
  override suspend fun findActiveMembership(shopId: String, userId: String) =
    memberships.value.values.firstOrNull { it.shopId == shopId && it.userId == userId && it.isActive }
  override fun observeMembershipsForUser(userId: String) = memberships.map { m -> m.values.filter { it.userId == userId && it.isActive }.mapNotNull { toView(it) } }
  override fun observeStaffForShop(shopId: String) = memberships.map { m -> m.values.filter { it.shopId == shopId }.mapNotNull { toView(it) } }
  override suspend fun insertSubscription(subscription: SubscriptionRecordEntity) { subscriptions.value = subscriptions.value + (subscription.shopId to subscription) }
  override fun observeSubscription(shopId: String) = subscriptions.map { it[shopId] }
  override suspend fun getSubscription(shopId: String) = subscriptions.value[shopId]

  private fun toView(m: ShopMembershipEntity): ShopMembershipView? {
    val s = shops.value[m.shopId] ?: return null
    val u = authDao.users.value[m.userId] ?: return null
    val r = roles.value[m.roleId] ?: return null
    return ShopMembershipView(m.id, s.id, s.name, s.shopCode, s.city, s.state, u.id, u.fullName, u.email, r.code, r.name, m.isActive, u.preferredLanguage)
  }
}

internal class OpsMemoryTenantDao : TenantOperationsDao {
  val products = MutableStateFlow<Map<String, ProductEntity>>(emptyMap())
  private val customers = MutableStateFlow<Map<String, CustomerEntity>>(emptyMap())
  private val transactions = MutableStateFlow<Map<String, TransactionEntity>>(emptyMap())
  private val audits = MutableStateFlow<List<AuditEventEntity>>(emptyList())
  private val queue = MutableStateFlow<Map<String, SyncQueueEntity>>(emptyMap())

  override fun observeProducts(shopId: String) = products.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getProductsSnapshot(shopId: String) = products.value.values.filter { it.shopId == shopId }
  override suspend fun upsertProduct(product: ProductEntity) { products.value = products.value + (product.id to product) }
  override suspend fun deleteProduct(shopId: String, productId: String) {
    if (products.value[productId]?.shopId == shopId) products.value = products.value - productId
  }
  override fun observeCustomers(shopId: String) = customers.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getCustomersSnapshot(shopId: String) = customers.value.values.filter { it.shopId == shopId }
  override suspend fun upsertCustomer(customer: CustomerEntity) { customers.value = customers.value + (customer.id to customer) }
  override suspend fun findCustomer(shopId: String, customerId: String) = customers.value[customerId]?.takeIf { it.shopId == shopId }
  override fun observeTransactions(shopId: String) = transactions.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getTransactionsSnapshot(shopId: String) = transactions.value.values.filter { it.shopId == shopId }
  override suspend fun insertTransaction(tx: TransactionEntity) { transactions.value = transactions.value + (tx.id to tx) }
  override suspend fun updateTransactionSyncStatus(shopId: String, txId: String, status: String) {
    transactions.value[txId]?.takeIf { it.shopId == shopId }?.let { transactions.value = transactions.value + (txId to it.copy(syncStatus = status)) }
  }
  override suspend fun insertAuditEvent(event: AuditEventEntity) { audits.value = listOf(event) + audits.value }
  override fun observeAuditEvents(shopId: String) = audits.map { list -> list.filter { it.shopId == shopId || it.shopId == null } }
  override suspend fun getAuditEventsSnapshot(shopId: String) = audits.value.filter { it.shopId == shopId }
  override suspend fun enqueueSyncItem(item: SyncQueueEntity) { queue.value = queue.value + (item.id to item) }
  override fun observeSyncQueue(shopId: String) = queue.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getPendingSyncItems(shopId: String) =
    queue.value.values.filter { it.shopId == shopId && (it.status == SyncStatus.PENDING.name || it.status == SyncStatus.FAILED.name) }
  override suspend fun updateSyncItemState(shopId: String, id: String, status: String, retryCount: Int, lastError: String?, updatedAt: Long) {
    queue.value[id]?.takeIf { it.shopId == shopId }?.let {
      queue.value = queue.value + (id to it.copy(status = status, retryCount = retryCount, lastError = lastError, updatedAt = updatedAt))
    }
  }
}

internal class OpsMemoryCatalogDao(private val tenantDao: OpsMemoryTenantDao) : CatalogInventoryDao {
  private val variants = MutableStateFlow<Map<String, ProductVariantEntity>>(emptyMap())
  private val batches = MutableStateFlow<Map<String, StockBatchEntity>>(emptyMap())
  private val movements = MutableStateFlow<List<StockMovementEntity>>(emptyList())
  private val transfers = MutableStateFlow<List<StockTransferEntity>>(emptyList())

  override fun observeVariants(shopId: String) = variants.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getVariantsForProduct(shopId: String, productId: String) = variants.value.values.filter { it.shopId == shopId && it.productId == productId }
  override suspend fun findVariant(shopId: String, variantId: String) = variants.value[variantId]?.takeIf { it.shopId == shopId }
  override suspend fun upsertVariant(variant: ProductVariantEntity) { variants.value = variants.value + (variant.id to variant) }
  override suspend fun deleteVariant(shopId: String, variantId: String) { if (variants.value[variantId]?.shopId == shopId) variants.value = variants.value - variantId }
  override fun observeBatches(shopId: String) = batches.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getAvailableBatches(shopId: String, productId: String) =
    batches.value.values.filter { it.shopId == shopId && it.productId == productId && it.qtyRemainingMilli > 0L }
      .sortedWith(compareBy<StockBatchEntity> { it.expiryDateMillis == null }.thenBy { it.expiryDateMillis ?: Long.MAX_VALUE }.thenBy { it.receivedAt })
  override suspend fun upsertBatch(batch: StockBatchEntity) { batches.value = batches.value + (batch.id to batch) }
  override fun observeMovements(shopId: String) = movements.map { l -> l.filter { it.shopId == shopId } }
  override suspend fun getMovementsSnapshot(shopId: String) = movements.value.filter { it.shopId == shopId }
  override suspend fun insertMovement(movement: StockMovementEntity) { movements.value = listOf(movement) + movements.value }
  override fun observeTransfers(shopId: String) = transfers.map { l -> l.filter { it.fromShopId == shopId || it.toShopId == shopId } }
  override suspend fun insertTransfer(transfer: StockTransferEntity) { transfers.value = listOf(transfer) + transfers.value }
  override suspend fun findProduct(shopId: String, productId: String) = tenantDao.products.value[productId]?.takeIf { it.shopId == shopId }
  override suspend fun findProductBySku(shopId: String, sku: String) = tenantDao.products.value.values.firstOrNull { it.shopId == shopId && it.sku == sku }
}

internal class OpsMemoryPosKhataDao : PosKhataDao {
  private val held = MutableStateFlow<Map<String, HeldBillEntity>>(emptyMap())
  private val bills = MutableStateFlow<Map<String, SaleBillEntity>>(emptyMap())
  private val billItems = MutableStateFlow<Map<String, SaleBillItemEntity>>(emptyMap())
  private val khataEntries = MutableStateFlow<List<KhataLedgerEntryEntity>>(emptyList())

  override fun observeHeldBills(shopId: String) = held.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun upsertHeldBill(heldBill: HeldBillEntity) { held.value = held.value + (heldBill.id to heldBill) }
  override suspend fun deleteHeldBill(shopId: String, heldId: String) { if (held.value[heldId]?.shopId == shopId) held.value = held.value - heldId }
  override fun observeSaleBills(shopId: String) = bills.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getSaleBillsSnapshot(shopId: String) = bills.value.values.filter { it.shopId == shopId }
  override suspend fun findSaleBill(shopId: String, billId: String) = bills.value[billId]?.takeIf { it.shopId == shopId }
  override suspend fun findSaleBillByIdempotencyKey(shopId: String, key: String) = bills.value.values.firstOrNull { it.shopId == shopId && it.idempotencyKey == key }
  override suspend fun insertSaleBill(bill: SaleBillEntity) { bills.value = bills.value + (bill.id to bill) }
  override suspend fun updateSaleBill(bill: SaleBillEntity) { bills.value = bills.value + (bill.id to bill) }
  override fun observeAllSaleBillItems(shopId: String) = billItems.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getBillItems(shopId: String, billId: String) = billItems.value.values.filter { it.shopId == shopId && it.billId == billId }
  override suspend fun insertSaleBillItems(items: List<SaleBillItemEntity>) { billItems.value = billItems.value + items.associateBy { it.id } }
  override suspend fun updateSaleBillItem(item: SaleBillItemEntity) { billItems.value = billItems.value + (item.id to item) }
  override fun observeKhataEntries(shopId: String) = khataEntries.map { l -> l.filter { it.shopId == shopId } }
  override suspend fun getCustomerLedger(shopId: String, customerId: String) =
    khataEntries.value.filter { it.shopId == shopId && it.customerId == customerId }.sortedBy { it.createdAt }
  override suspend fun findKhataByIdempotencyKey(shopId: String, key: String) = khataEntries.value.firstOrNull { it.shopId == shopId && it.idempotencyKey == key }
  override suspend fun insertKhataEntry(entry: KhataLedgerEntryEntity) { khataEntries.value = khataEntries.value + entry }
}

internal class OpsMemoryPurchaseDao : PurchaseSupplierDao {
  private val suppliers = MutableStateFlow<Map<String, SupplierEntity>>(emptyMap())
  private val pos = MutableStateFlow<Map<String, PurchaseOrderEntity>>(emptyMap())
  private val poItems = MutableStateFlow<Map<String, PurchaseOrderItemEntity>>(emptyMap())
  private val invoices = MutableStateFlow<Map<String, PurchaseInvoiceEntity>>(emptyMap())
  private val invItems = MutableStateFlow<Map<String, PurchaseInvoiceItemEntity>>(emptyMap())
  private val payments = MutableStateFlow<Map<String, SupplierPaymentEntity>>(emptyMap())

  override fun observeSuppliers(shopId: String) = suppliers.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getSuppliersSnapshot(shopId: String) = suppliers.value.values.filter { it.shopId == shopId }
  override suspend fun findSupplier(shopId: String, supplierId: String) = suppliers.value[supplierId]?.takeIf { it.shopId == shopId }
  override suspend fun upsertSupplier(supplier: SupplierEntity) { suppliers.value = suppliers.value + (supplier.id to supplier) }
  override fun observePurchaseOrders(shopId: String) = pos.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun findPurchaseOrder(shopId: String, poId: String) = pos.value[poId]?.takeIf { it.shopId == shopId }
  override suspend fun upsertPurchaseOrder(po: PurchaseOrderEntity) { pos.value = pos.value + (po.id to po) }
  override suspend fun getPurchaseOrderItems(shopId: String, poId: String) = poItems.value.values.filter { it.shopId == shopId && it.poId == poId }
  override fun observeAllPurchaseOrderItems(shopId: String) = poItems.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun insertPurchaseOrderItems(items: List<PurchaseOrderItemEntity>) { poItems.value = poItems.value + items.associateBy { it.id } }
  override fun observePurchaseInvoices(shopId: String) = invoices.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun findPurchaseInvoice(shopId: String, invoiceId: String) = invoices.value[invoiceId]?.takeIf { it.shopId == shopId }
  override suspend fun findPurchaseInvoiceByIdempotencyKey(shopId: String, key: String) = invoices.value.values.firstOrNull { it.shopId == shopId && it.idempotencyKey == key }
  override suspend fun insertPurchaseInvoice(invoice: PurchaseInvoiceEntity) { invoices.value = invoices.value + (invoice.id to invoice) }
  override suspend fun updatePurchaseInvoice(invoice: PurchaseInvoiceEntity) { invoices.value = invoices.value + (invoice.id to invoice) }
  override suspend fun getPurchaseInvoiceItems(shopId: String, invoiceId: String) = invItems.value.values.filter { it.shopId == shopId && it.invoiceId == invoiceId }
  override fun observeAllPurchaseInvoiceItems(shopId: String) = invItems.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun insertPurchaseInvoiceItems(items: List<PurchaseInvoiceItemEntity>) { invItems.value = invItems.value + items.associateBy { it.id } }
  override fun observeSupplierPayments(shopId: String) = payments.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun findSupplierPaymentByIdempotencyKey(shopId: String, key: String) = payments.value.values.firstOrNull { it.shopId == shopId && it.idempotencyKey == key }
  override suspend fun insertSupplierPayment(payment: SupplierPaymentEntity) { payments.value = payments.value + (payment.id to payment) }
}
