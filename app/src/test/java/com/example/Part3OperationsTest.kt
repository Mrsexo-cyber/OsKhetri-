package com.example

import com.example.core.comms.UnconfiguredWhatsAppBusinessApiAdapter
import com.example.core.comms.WhatsAppBusinessPlatformAdapter
import com.example.core.comms.WhatsAppIntentHelper
import com.example.core.comms.WhatsAppProviderDispatchResult
import com.example.core.money.TaxMode
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.ai.VerifiedRuleBasedAiRepository
import com.example.data.ai.VerifiedShopAiContext
import com.example.data.analytics.AnalyticsAndGrowthEngine
import com.example.data.local.CashDrawerSessionEntity
import com.example.data.local.CashLedgerEntryEntity
import com.example.data.local.CashMovementKind
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.CustomerSegment
import com.example.data.local.GrowthCommsCashDao
import com.example.data.local.KhataEntryType
import com.example.data.local.PurchaseOrderStatus
import com.example.data.local.SupplierDeliveryStatus
import com.example.data.local.WhatsAppDeliveryStatus
import com.example.data.local.WhatsAppDispatchChannel
import com.example.data.local.WhatsAppMessageCategory
import com.example.data.local.WhatsAppMessageLogEntity
import com.example.data.local.WhatsAppTemplateEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.CashExpenseRepository
import com.example.data.repository.CustomerGrowthRepository
import com.example.data.repository.InventoryPurchaseRepository
import com.example.data.repository.KhataRepository
import com.example.data.repository.PosCartLineInput
import com.example.data.repository.PosCheckoutRequest
import com.example.data.repository.PosRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.WhatsAppCommandRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val DAY_MS = 24L * 60L * 60L * 1000L

/**
 * Comprehensive Pure-JVM Unit, Integration & Regression Tests for OSKHETRI Part 3/5:
 * A. WhatsApp Business Command Center (templates, opt-outs, manual approval, unverified handoff, Business API adapter)
 * B. Customer Growth Engine (segmentation, repeat patterns, inactive flagging, loyalty points, targeted offers, retention)
 * C. Supplier Intelligence (ledgers, cross-supplier price comparison, delivery tracking, performance, reorder lists)
 * D. Cash & Expense Management (opening/closing reconciliation, discrepancy audit, cash received/paid, expenses vs owner drawings)
 * E. Analytics & Reports (daily/weekly/monthly, COGS, gross margin vs revenue vs net profit estimate, slow movers, valuations)
 * F. Verified Rule-Based AI Kirana Assistant (7 core business questions, zero fabricated metrics, zero unapproved mutations)
 */
class Part3OperationsTest {

  private lateinit var authDao: OpsMemoryAuthDao
  private lateinit var rbacDao: OpsMemoryRbacDao
  private lateinit var tenantDao: OpsMemoryTenantDao
  private lateinit var catalogDao: OpsMemoryCatalogDao
  private lateinit var posKhataDao: OpsMemoryPosKhataDao
  private lateinit var purchaseDao: OpsMemoryPurchaseDao
  private lateinit var growthDao: Part3MemoryGrowthDao

  private lateinit var guard: TenantAuthorizationGuard
  private lateinit var authRepo: AuthRepository
  private lateinit var posRepo: PosRepository
  private lateinit var khataRepo: KhataRepository
  private lateinit var invPurchaseRepo: InventoryPurchaseRepository
  private lateinit var whatsappRepo: WhatsAppCommandRepository
  private lateinit var customerGrowthRepo: CustomerGrowthRepository
  private lateinit var cashExpenseRepo: CashExpenseRepository

  @Before
  fun setUp() {
    authDao = OpsMemoryAuthDao()
    tenantDao = OpsMemoryTenantDao()
    rbacDao = OpsMemoryRbacDao(authDao)
    catalogDao = OpsMemoryCatalogDao(tenantDao)
    posKhataDao = OpsMemoryPosKhataDao()
    purchaseDao = OpsMemoryPurchaseDao()
    growthDao = Part3MemoryGrowthDao()

    guard = TenantAuthorizationGuard(rbacDao, tenantDao)
    authRepo = AuthRepository(authDao, rbacDao, tenantDao)
    posRepo = PosRepository(tenantDao, catalogDao, posKhataDao, guard)
    khataRepo = KhataRepository(tenantDao, posKhataDao, guard)
    invPurchaseRepo = InventoryPurchaseRepository(tenantDao, rbacDao, catalogDao, purchaseDao, guard)
    whatsappRepo = WhatsAppCommandRepository(growthDao, tenantDao, guard, UnconfiguredWhatsAppBusinessApiAdapter())
    customerGrowthRepo = CustomerGrowthRepository(growthDao, tenantDao, guard)
    cashExpenseRepo = CashExpenseRepository(growthDao, tenantDao, guard)
  }

  @Test
  fun `whatsapp command center enforces consent opt-out merchant approval and honest unverified delivery status`() = runTest {
    val owner = authRepo.signup("Neha Verma", "neha@vermakirana.in", "9876511111", "Pass1234", "Verma Mart", "Lucknow", "UP") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    whatsappRepo.ensureDefaultTemplates(shopId)
    val templates = whatsappRepo.observeTemplates(shopId).first()
    assertTrue(templates.size >= 16)
    assertTrue(templates.any { it.category == WhatsAppMessageCategory.FESTIVAL_GREETING.name })
    assertTrue(templates.any { it.isQuickReply })

    // Customer 1 opted-in, Customer 2 opted-out
    val optedInCust = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Amit Singh", "9810011223", 15_000L, 100_000L, null, true).getOrThrow()
    val optedOutCust = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Sunita Devi", "9810011224", 25_000L, 100_000L, null, false).getOrThrow()

    val reminderTpl = templates.first { it.category == WhatsAppMessageCategory.PAYMENT_REMINDER.name }
    val rendered = whatsappRepo.renderMessageForCustomer(
      templateBody = reminderTpl.bodyTemplate,
      shopName = "Verma Mart",
      upiId = "vermamart@okicici",
      customer = optedInCust,
    )
    assertTrue(rendered.contains("Amit Singh"))
    assertTrue(rendered.contains("Rs.150.00"))
    assertTrue(rendered.contains("vermamart@okicici"))
    assertEquals("919810011223", WhatsAppIntentHelper.normalizeIndiaE164Digits(optedInCust.phone))

    // 1. Without manual merchant approval -> MUST fail cleanly without logging send
    val unapproved = whatsappRepo.recordMerchantApprovedDispatch(
      actorUserId = owner.user.id,
      shopId = shopId,
      recipientType = "CUSTOMER",
      recipientId = optedInCust.id,
      recipientName = optedInCust.name,
      recipientPhone = optedInCust.phone,
      consentVerified = true,
      merchantApproved = false,
      category = WhatsAppMessageCategory.PAYMENT_REMINDER,
      messageBody = rendered,
      channel = WhatsAppDispatchChannel.WHATSAPP_DEEP_LINK,
    )
    assertTrue(unapproved.isFailure)

    // 2. Opted-out customer -> MUST block dispatch and record BLOCKED_OPT_OUT
    val blocked = whatsappRepo.recordMerchantApprovedDispatch(
      actorUserId = owner.user.id,
      shopId = shopId,
      recipientType = "CUSTOMER",
      recipientId = optedOutCust.id,
      recipientName = optedOutCust.name,
      recipientPhone = optedOutCust.phone,
      consentVerified = optedOutCust.whatsappOptIn,
      merchantApproved = true,
      category = WhatsAppMessageCategory.PAYMENT_REMINDER,
      messageBody = "Namaste Sunita Devi",
      channel = WhatsAppDispatchChannel.WHATSAPP_DEEP_LINK,
    )
    assertTrue(blocked.isFailure)
    val historyAfterBlock = whatsappRepo.observeMessageLogs(shopId).first()
    assertEquals(WhatsAppDeliveryStatus.BLOCKED_OPT_OUT.name, historyAfterBlock.first().deliveryStatus)

    // 3. Approved opted-in dispatch via deep link -> MUST stay HANDED_OFF_UNVERIFIED (never fake PROVIDER_CONFIRMED)
    val deepLinkResult = whatsappRepo.recordMerchantApprovedDispatch(
      actorUserId = owner.user.id,
      shopId = shopId,
      recipientType = "CUSTOMER",
      recipientId = optedInCust.id,
      recipientName = optedInCust.name,
      recipientPhone = optedInCust.phone,
      consentVerified = true,
      merchantApproved = true,
      category = WhatsAppMessageCategory.PAYMENT_REMINDER,
      messageBody = rendered,
      channel = WhatsAppDispatchChannel.WHATSAPP_DEEP_LINK,
    ).getOrThrow()
    assertEquals(WhatsAppDeliveryStatus.HANDED_OFF_UNVERIFIED.name, deepLinkResult.deliveryStatus)
    assertNull(deepLinkResult.providerMessageId)

    // 4. Unconfigured Business Platform API channel refuses fake confirmation
    val apiAttempt = whatsappRepo.recordMerchantApprovedDispatch(
      actorUserId = owner.user.id,
      shopId = shopId,
      recipientType = "CUSTOMER",
      recipientId = optedInCust.id,
      recipientName = optedInCust.name,
      recipientPhone = optedInCust.phone,
      consentVerified = true,
      merchantApproved = true,
      category = WhatsAppMessageCategory.PROMOTION,
      messageBody = "Weekend deal",
      channel = WhatsAppDispatchChannel.WHATSAPP_BUSINESS_API,
    )
    assertTrue(apiAttempt.isFailure)

    // 5. Connected official Platform API adapter returns verified provider message id
    val verifiedAdapter = object : WhatsAppBusinessPlatformAdapter {
      override val isProviderConfigured = true
      override suspend fun sendTemplateMessage(phoneE164: String, templateName: String, renderedBody: String) =
        WhatsAppProviderDispatchResult(true, WhatsAppDeliveryStatus.PROVIDER_CONFIRMED, "wamid.HBgMOTE=")
      override suspend fun checkDeliveryStatus(providerMessageId: String) = WhatsAppDeliveryStatus.PROVIDER_CONFIRMED
    }
    val connectedRepo = WhatsAppCommandRepository(growthDao, tenantDao, guard, verifiedAdapter)
    val verifiedLog = connectedRepo.recordMerchantApprovedDispatch(
      actorUserId = owner.user.id,
      shopId = shopId,
      recipientType = "CUSTOMER",
      recipientId = optedInCust.id,
      recipientName = optedInCust.name,
      recipientPhone = optedInCust.phone,
      consentVerified = true,
      merchantApproved = true,
      category = WhatsAppMessageCategory.PROMOTION,
      messageBody = "Festival offer",
      channel = WhatsAppDispatchChannel.WHATSAPP_BUSINESS_API,
    ).getOrThrow()
    assertEquals(WhatsAppDeliveryStatus.PROVIDER_CONFIRMED.name, verifiedLog.deliveryStatus)
    assertEquals("wamid.HBgMOTE=", verifiedLog.providerMessageId)
  }

  @Test
  fun `customer growth engine computes segments loyalty points offers and inactive detection`() = runTest {
    val owner = authRepo.signup("Rohit Mehta", "rohit@mehtagrocers.in", "9876522222", "Pass1234", "Mehta Grocers", "Ahmedabad", "Gujarat") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    val atta = invPurchaseRepo.saveProductRich(owner.user.id, shopId, "ATTA-5", "", "Sharbati Atta 5kg", "Flour", "Ashirvaad", "5kg", "bag", 20_000L, 26_000L, 25_000L, 0, "", true, "", true, 50_000L, 5_000L).getOrThrow()
    val priya = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Priya Patel", "9825011122", 0L, 200_000L, null, true).getOrThrow()
    val dormant = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Suresh Nair", "9825011199", 0L, 100_000L, null, true).getOrThrow()

    // Checkout 2 bills for Priya (should auto-earn loyalty points & become REPEAT)
    posRepo.completeBill(
      PosCheckoutRequest(
        actorUserId = owner.user.id,
        shopId = shopId,
        idempotencyKey = "g-bill-1",
        lines = listOf(PosCartLineInput(atta.id, null, atta.name, "", atta.unit, 2_000L, atta.sellingPricePaise, atta.purchaseCostPaise, 0L, 0)),
        paymentMode = "UPI",
        customerId = priya.id,
      ),
    ).getOrThrow()
    posRepo.completeBill(
      PosCheckoutRequest(
        actorUserId = owner.user.id,
        shopId = shopId,
        idempotencyKey = "g-bill-2",
        lines = listOf(PosCartLineInput(atta.id, null, atta.name, "", atta.unit, 1_000L, atta.sellingPricePaise, atta.purchaseCostPaise, 0L, 0)),
        paymentMode = "CASH",
        customerId = priya.id,
      ),
    ).getOrThrow()

    val priyaUpdated = tenantDao.findCustomer(shopId, priya.id)!!
    assertTrue(priyaUpdated.loyaltyPoints >= 7) // ₹500 -> 5 pts + ₹250 -> 2 pts
    assertNotNull(priyaUpdated.lastPurchaseAt)

    // Bonus loyalty + personal offer + redemption
    customerGrowthRepo.grantOrRedeemLoyaltyPoints(owner.user.id, shopId, priya.id, 10, "Diwali Bonus").getOrThrow()
    assertEquals(priyaUpdated.loyaltyPoints + 10, tenantDao.findCustomer(shopId, priya.id)!!.loyaltyPoints)

    val offer = customerGrowthRepo.createCustomerOffer(owner.user.id, shopId, priya.id, "Atta Refill 5%", "ATTA5", 500, 50_000L).getOrThrow()
    assertFalse(offer.isRedeemed)

    // Simulate Suresh Nair having lastPurchaseAt 45 days ago -> INACTIVE
    val fortyFiveDaysAgo = System.currentTimeMillis() - 45L * DAY_MS
    tenantDao.upsertCustomer(dormant.copy(lastPurchaseAt = fortyFiveDaysAgo))

    val summary = AnalyticsAndGrowthEngine.computeCustomerGrowth(
      customers = tenantDao.getCustomersSnapshot(shopId),
      saleBills = posKhataDao.getSaleBillsSnapshot(shopId),
      saleBillItems = posKhataDao.observeAllSaleBillItems(shopId).first(),
      rewardsAndOffers = growthDao.observeCustomerRewards(shopId).first(),
    )
    assertEquals(1, summary.repeatCustomersCount)
    assertEquals(50.0, summary.repeatRatePercent, 0.1)
    assertEquals(1, summary.inactiveCustomersCount)

    val priyaProfile = summary.profiles.first { it.customer.id == priya.id }
    assertEquals(CustomerSegment.REPEAT, priyaProfile.segment)
    assertTrue(priyaProfile.topPurchasedItems.contains("Sharbati Atta 5kg"))
    assertEquals(1, priyaProfile.activeOffers.size)

    val dormantProfile = summary.profiles.first { it.customer.id == dormant.id }
    assertEquals(CustomerSegment.INACTIVE, dormantProfile.segment)

    customerGrowthRepo.markOfferRedeemed(owner.user.id, shopId, offer).getOrThrow()
    assertTrue(growthDao.getCustomerRewards(shopId, priya.id).first { it.id == offer.id }.isRedeemed)
  }

  @Test
  fun `supplier intelligence compares prices across distributors tracks delivery status and computes ledger`() = runTest {
    val owner = authRepo.signup("Deepak Agarwal", "deepak@agarwal.in", "9876533333", "Pass1234", "Agarwal Kirana", "Jaipur", "Rajasthan") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    val oil = invPurchaseRepo.saveProductRich(owner.user.id, shopId, "OIL-1L", "", "Mustard Oil 1L", "Oils", "Fortune", "1L", "btl", 14_000L, 17_500L, 16_500L, 500, "", true, "", false, 2_000L, 10_000L).getOrThrow()
    val supA = invPurchaseRepo.upsertSupplier(owner.user.id, shopId, "Wholesale Bazaar", "9829011111", "", "Jaipur", 15).getOrThrow()
    val supB = invPurchaseRepo.upsertSupplier(owner.user.id, shopId, "Direct Mill Traders", "9829022222", "", "Kota", 7).getOrThrow()

    // Invoice from supA @ Rs.145/btl vs supB @ Rs.135/btl
    invPurchaseRepo.recordPurchaseInvoiceOrReturn(owner.user.id, shopId, supA.id, "WB-101", listOf(PurchaseLineInput(oil.id, oil.name, oil.unit, 5_000L, 14_500L, 500)), 0L, "CREDIT").getOrThrow()
    invPurchaseRepo.recordPurchaseInvoiceOrReturn(owner.user.id, shopId, supB.id, "DM-201", listOf(PurchaseLineInput(oil.id, oil.name, oil.unit, 5_000L, 13_500L, 500)), 50_000L, "BANK").getOrThrow()

    // Update PO delivery status tracking
    val po = invPurchaseRepo.createPurchaseOrder(owner.user.id, shopId, supB.id, listOf(PurchaseLineInput(oil.id, oil.name, oil.unit, 10_000L, 13_500L, 500))).getOrThrow()
    invPurchaseRepo.updatePurchaseOrderDeliveryStatus(owner.user.id, shopId, po.id, SupplierDeliveryStatus.IN_TRANSIT).getOrThrow()
    assertEquals(SupplierDeliveryStatus.IN_TRANSIT.name, purchaseDao.findPurchaseOrder(shopId, po.id)!!.deliveryStatus)

    invPurchaseRepo.updatePurchaseOrderDeliveryStatus(owner.user.id, shopId, po.id, SupplierDeliveryStatus.DELIVERED).getOrThrow()
    assertNotNull(purchaseDao.findPurchaseOrder(shopId, po.id)!!.deliveredAt)

    val (reports, priceComparisons) = AnalyticsAndGrowthEngine.computeSupplierReports(
      suppliers = purchaseDao.getSuppliersSnapshot(shopId),
      purchaseOrders = purchaseDao.observePurchaseOrders(shopId).first(),
      purchaseInvoices = purchaseDao.observePurchaseInvoices(shopId).first(),
      supplierPayments = purchaseDao.observeSupplierPayments(shopId).first(),
      products = tenantDao.getProductsSnapshot(shopId),
      purchaseInvoiceItems = purchaseDao.observeAllPurchaseInvoiceItems(shopId).first(),
    )

    val oilComp = priceComparisons.first { it.productId == oil.id }
    assertEquals(2, oilComp.quotes.size)
    assertEquals(supB.id, oilComp.quotes.first { it.isBestPrice }.supplierId)
    assertFalse(oilComp.quotes.first { it.supplierId == supA.id }.isBestPrice)

    val supBReport = reports.first { it.supplier.id == supB.id }
    assertEquals(100.0, supBReport.onTimeDeliveryRatePercent, 0.1)
    assertEquals(1, supBReport.ledgerRows.size)
  }

  @Test
  fun `cash drawer reconciliation separates owner withdrawals from expenses and verifies analytics plus 7 ai queries`() = runTest {
    val owner = authRepo.signup("Sanjay Kulkarni", "sanjay@kulkarni.in", "9876544444", "Pass1234", "Kulkarni Superstore", "Pune", "Maharashtra") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    // Setup products: Fast mover Rice (cost ₹40, sell ₹60), Slow mover Saffron (stock 5, sold 0)
    val rice = invPurchaseRepo.saveProductRich(owner.user.id, shopId, "RICE-1", "", "Kolam Rice 1kg", "Grains", "IndiaGate", "1kg", "kg", 4_000L, 6_500L, 6_000L, 0, "", true, "", true, 30_000L, 10_000L).getOrThrow()
    val saffron = invPurchaseRepo.saveProductRich(owner.user.id, shopId, "SAFFRON-1G", "", "Kashmiri Saffron", "Spices", "Royal", "1g", "pack", 25_000L, 35_000L, 32_000L, 500, "", true, "", false, 5_000L, 2_000L).getOrThrow()
    val sugarLow = invPurchaseRepo.saveProductRich(owner.user.id, shopId, "SUGAR-LOW", "", "Jaggery Powder", "Sweeteners", "Desi", "1kg", "kg", 6_000L, 8_000L, 7_500L, 0, "", true, "", false, 2_000L, 5_000L).getOrThrow()

    // Overdue customer (due 5 days ago) + Inactive customer (35 days ago)
    val overdueCust = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Ramesh Patil", "9811100001", 30_000L, 100_000L, System.currentTimeMillis() - 5L * DAY_MS, true).getOrThrow()
    val inactiveCust = khataRepo.upsertCustomerAccount(owner.user.id, shopId, "Kiran Joshi", "9811100002", 0L, 50_000L, null, true).getOrThrow()
    tenantDao.upsertCustomer(inactiveCust.copy(lastPurchaseAt = System.currentTimeMillis() - 35L * DAY_MS))

    // Supplier with dues
    val sup = invPurchaseRepo.upsertSupplier(owner.user.id, shopId, "Sahyadri Distributors", "9822000111", "", "Pune", 15).getOrThrow()
    invPurchaseRepo.recordPurchaseInvoiceOrReturn(owner.user.id, shopId, sup.id, "SH-500", listOf(PurchaseLineInput(rice.id, rice.name, rice.unit, 10_000L, 4_000L, 0)), 10_000L, "UPI").getOrThrow()

    // Open Cash Drawer with ₹2,000 opening cash
    val bizDate = cashExpenseRepo.todayBusinessDate()
    val drawer = cashExpenseRepo.openCashDrawer(owner.user.id, shopId, 200_000L, bizDate, "Morning shift").getOrThrow()

    // Sell 10kg Rice for Cash (₹600 rev, ₹400 COGS -> ₹200 gross margin)
    posRepo.completeBill(
      PosCheckoutRequest(
        actorUserId = owner.user.id,
        shopId = shopId,
        idempotencyKey = "p3-sale-1",
        lines = listOf(PosCartLineInput(rice.id, null, rice.name, "", rice.unit, 10_000L, rice.sellingPricePaise, rice.purchaseCostPaise, 0L, 0)),
        paymentMode = "CASH",
        taxMode = TaxMode.INCLUSIVE,
        cashTenderedPaise = 60_000L,
      ),
    ).getOrThrow()

    // Khata Cash collection ₹100 (reduces overdueCust from ₹300 to ₹200)
    khataRepo.recordKhataEntry(owner.user.id, shopId, overdueCust.id, KhataEntryType.PAYMENT, 10_000L, "CASH", "Partial cash settlement").getOrThrow()

    // Cash Received ₹50 + Electricity Expense ₹80 + Owner Withdrawal ₹150
    cashExpenseRepo.recordCashMovement(owner.user.id, shopId, CashMovementKind.CASH_RECEIVED, "Bottle Deposit", "CASH", 5_000L, "Crate refund", bizDate).getOrThrow()
    cashExpenseRepo.recordCashMovement(owner.user.id, shopId, CashMovementKind.EXPENSE, "Electricity", "CASH", 8_000L, "MSEB bill", bizDate).getOrThrow()
    cashExpenseRepo.recordCashMovement(owner.user.id, shopId, CashMovementKind.OWNER_WITHDRAWAL, "Personal Draw", "CASH", 15_000L, "Home draw", bizDate).getOrThrow()

    // Expected closing cash = 2000 + 600 + 100 + 50 - 80 - 150 = ₹2520.00 (252,000 paise)
    val bills = posKhataDao.getSaleBillsSnapshot(shopId)
    val billItems = posKhataDao.observeAllSaleBillItems(shopId).first()
    val khataList = posKhataDao.observeKhataEntries(shopId).first()
    val cashEntries = growthDao.getCashLedgerSnapshot(shopId)

    val cashSummary = cashExpenseRepo.computeDailyCashSummary(
      businessDate = bizDate,
      drawerSession = drawer,
      saleBills = bills,
      khataEntries = khataList,
      supplierPayments = emptyList(),
      cashEntries = cashEntries,
    )
    assertEquals(252_000L, cashSummary.expectedClosingCashPaise)
    assertEquals(8_000L, cashSummary.cashExpensesPaise)
    assertEquals(15_000L, cashSummary.ownerWithdrawalsPaise)

    // Close drawer with counted ₹2,500 -> discrepancy -₹20.00 (-2000 paise)
    val closed = cashExpenseRepo.closeAndReconcileDrawer(owner.user.id, shopId, drawer.id, 250_000L, cashSummary.expectedClosingCashPaise, "₹20 short").getOrThrow()
    assertEquals(-2_000L, closed.discrepancyPaise)
    assertEquals("CLOSED", closed.status)

    // Analytics verifies Revenue != Gross Margin != Profit Estimate (Owner withdrawal excluded from Expenses)
    val report = AnalyticsAndGrowthEngine.computeStoreAnalytics(
      products = tenantDao.getProductsSnapshot(shopId),
      customers = tenantDao.getCustomersSnapshot(shopId),
      saleBills = bills,
      saleBillItems = billItems,
      suppliers = purchaseDao.getSuppliersSnapshot(shopId),
      purchaseInvoices = purchaseDao.observePurchaseInvoices(shopId).first(),
      transactions = tenantDao.getTransactionsSnapshot(shopId),
      cashEntries = cashEntries,
    )
    assertEquals(60_000L, report.dailyRevenuePaise)
    assertEquals(40_000L, report.totalCogsPaise)
    assertEquals(20_000L, report.grossMarginPaise)
    assertEquals(8_000L, report.totalExpensesPaise) // Only Electricity ₹80, NOT ₹150 withdrawal
    assertEquals(15_000L, report.ownerWithdrawalsPaise)
    assertEquals(12_000L, report.estimatedNetProfitPaise) // ₹200 margin - ₹80 expense = ₹120 profit
    assertEquals(30_000L, report.supplierDuesPaise) // ₹400 - ₹100 paid = ₹300
    assertEquals("Kolam Rice 1kg", report.topSellingProducts.first().productName)
    assertTrue(report.slowMovingProducts.any { it.id == saffron.id })

    // Verified Rule-Based AI Assistant answers all 7 core Kirana questions from real DB state only
    val aiCtx = VerifiedShopAiContext(
      shopName = "Kulkarni Superstore",
      products = tenantDao.getProductsSnapshot(shopId),
      customers = tenantDao.getCustomersSnapshot(shopId),
      saleBills = bills,
      saleBillItems = billItems,
      suppliers = purchaseDao.getSuppliersSnapshot(shopId),
      purchaseInvoices = purchaseDao.observePurchaseInvoices(shopId).first(),
      transactions = tenantDao.getTransactionsSnapshot(shopId),
      cashEntries = cashEntries,
      rewardsAndOffers = growthDao.observeCustomerRewards(shopId).first(),
    )
    val aiRepo = VerifiedRuleBasedAiRepository { aiCtx }

    val q1 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "What were today's sales?").getOrThrow()
    assertFalse(q1.isPlaceholder)
    assertTrue(q1.answer.contains("₹600.00"))
    assertTrue(q1.answer.contains("₹120.00")) // Profit distinct from revenue

    val q2 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "Which products need restocking?").getOrThrow()
    assertTrue(q2.answer.contains("Jaggery Powder"))

    val q3 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "Who has overdue payments?").getOrThrow()
    assertTrue(q3.answer.contains("Ramesh Patil"))
    assertTrue(q3.answer.contains("₹200.00"))

    val q4 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "Which products are selling fastest?").getOrThrow()
    assertTrue(q4.answer.contains("Kolam Rice 1kg"))

    val q5 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "What are my major expenses?").getOrThrow()
    assertTrue(q5.answer.contains("Electricity"))
    assertTrue(q5.answer.contains("₹80.00"))

    val q6 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "Which customers have become inactive?").getOrThrow()
    assertTrue(q6.answer.contains("Kiran Joshi"))

    val q7 = aiRepo.askKiranaAssistant("Kulkarni Superstore", "Which suppliers have outstanding dues?").getOrThrow()
    assertTrue(q7.answer.contains("Sahyadri Distributors"))
    assertTrue(q7.answer.contains("₹300.00"))
  }
}

private class Part3MemoryGrowthDao : GrowthCommsCashDao {
  private val templates = MutableStateFlow<Map<String, WhatsAppTemplateEntity>>(emptyMap())
  private val logs = MutableStateFlow<List<WhatsAppMessageLogEntity>>(emptyList())
  private val rewards = MutableStateFlow<Map<String, CustomerRewardOfferEntity>>(emptyMap())
  private val drawers = MutableStateFlow<Map<String, CashDrawerSessionEntity>>(emptyMap())
  private val cashEntries = MutableStateFlow<List<CashLedgerEntryEntity>>(emptyList())

  override fun observeWhatsAppTemplates(shopId: String) =
    templates.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getWhatsAppTemplatesSnapshot(shopId: String) =
    templates.value.values.filter { it.shopId == shopId }
  override suspend fun upsertWhatsAppTemplate(template: WhatsAppTemplateEntity) {
    templates.value = templates.value + (template.id to template)
  }
  override suspend fun deleteWhatsAppTemplate(shopId: String, templateId: String) {
    if (templates.value[templateId]?.shopId == shopId) templates.value = templates.value - templateId
  }

  override fun observeWhatsAppLogs(shopId: String) =
    logs.map { list -> list.filter { it.shopId == shopId } }
  override suspend fun getWhatsAppLogsSnapshot(shopId: String) =
    logs.value.filter { it.shopId == shopId }
  override suspend fun insertWhatsAppLog(log: WhatsAppMessageLogEntity) {
    logs.value = listOf(log) + logs.value
  }

  override fun observeCustomerRewards(shopId: String) =
    rewards.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getCustomerRewards(shopId: String, customerId: String) =
    rewards.value.values.filter { it.shopId == shopId && it.customerId == customerId }
  override suspend fun upsertCustomerRewardOffer(entry: CustomerRewardOfferEntity) {
    rewards.value = rewards.value + (entry.id to entry)
  }

  override fun observeCashDrawerSessions(shopId: String) =
    drawers.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun findCashDrawerByDate(shopId: String, businessDate: String) =
    drawers.value.values.firstOrNull { it.shopId == shopId && it.businessDate == businessDate }
  override suspend fun findCashDrawerById(shopId: String, sessionId: String) =
    drawers.value[sessionId]?.takeIf { it.shopId == shopId }
  override suspend fun upsertCashDrawerSession(session: CashDrawerSessionEntity) {
    drawers.value = drawers.value + (session.id to session)
  }

  override fun observeCashLedgerEntries(shopId: String) =
    cashEntries.map { list -> list.filter { it.shopId == shopId } }
  override suspend fun getCashLedgerSnapshot(shopId: String) =
    cashEntries.value.filter { it.shopId == shopId }
  override suspend fun findCashEntryByIdempotencyKey(shopId: String, key: String) =
    cashEntries.value.firstOrNull { it.shopId == shopId && it.idempotencyKey == key }
  override suspend fun insertCashLedgerEntry(entry: CashLedgerEntryEntity) {
    cashEntries.value = listOf(entry) + cashEntries.value
  }
}
