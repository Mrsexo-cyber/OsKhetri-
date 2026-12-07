package com.example

import com.example.core.i18n.AppLanguage
import com.example.core.i18n.KiranaTransliterator
import com.example.core.i18n.OskhetriI18n
import com.example.core.money.DiscountType
import com.example.core.money.TaxMode
import com.example.core.network.BackendSyncResult
import com.example.core.network.KiranaNetworkBackendAdapter
import com.example.core.network.NetworkStockQuote
import com.example.core.network.NetworkUrlSecurityValidator
import com.example.core.network.UnconfiguredKiranaNetworkAdapter
import com.example.core.payments.AuthorizedPaymentGatewayAdapter
import com.example.core.payments.GatewayRefundResult
import com.example.core.payments.PaymentOrderInitResult
import com.example.core.payments.ServerPaymentConfirmation
import com.example.core.payments.SignedWebhookVerifier
import com.example.core.payments.SubscriptionPricing
import com.example.core.printing.EscPosTicketFormatter
import com.example.core.printing.ThermalWidth
import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.data.local.ApprovalActionType
import com.example.data.local.ApprovalRequestEntity
import com.example.data.local.ApprovalStatus
import com.example.data.local.GroupPoolStatus
import com.example.data.local.GroupPurchasePledgeEntity
import com.example.data.local.GroupPurchasePoolEntity
import com.example.data.local.NetworkMerchantProfileEntity
import com.example.data.local.NetworkMessageEntity
import com.example.data.local.NetworkNodeType
import com.example.data.local.NetworkStockExchangeEntity
import com.example.data.local.Part4NetworkGovernanceDao
import com.example.data.local.PermissionKey
import com.example.data.local.RoleCode
import com.example.data.local.SharedBarcodeCatalogEntity
import com.example.data.local.SharedCatalogStatus
import com.example.data.local.ShopEntity
import com.example.data.local.StockExchangeStatus
import com.example.data.local.SubscriptionPaymentEntity
import com.example.data.local.SubscriptionPaymentStatus
import com.example.data.local.SubscriptionPlan
import com.example.data.local.SubscriptionStatus
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.InventoryPurchaseRepository
import com.example.data.repository.KiranaNetworkRepository
import com.example.data.repository.KiranaRepository
import com.example.data.repository.MultiStoreGovernanceRepository
import com.example.data.repository.PosCartLineInput
import com.example.data.repository.PosCheckoutRequest
import com.example.data.repository.PosRepository
import com.example.data.repository.SharedBarcodeNetworkRepository
import com.example.data.repository.SharedCatalogContributionInput
import com.example.data.repository.SubscriptionPaymentRepository
import com.example.data.repository.SubscriptionReadOnlyException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val DAY_MS_4 = 86_400_000L

/**
 * Comprehensive Pure-JVM Security, Governance & Cross-Module Integration Tests for OSKHETRI Part 4/5:
 * A. Universal Shared Barcode Network (validation, duplicate detection, moderation/versioning, regional names, private price isolation)
 * B. Kirana-to-Kirana Network (no fake stores/availability, HTTPS/SSRF validator, dual-shop stock exchange approval, group pools, aggregated demand)
 * C. Multi-Store & Staff Governance (consolidated owner dashboard, staff-wise sales, role approval bounds, staff languages)
 * D. Multilingual Engine (all 11 languages, regional receipt formatting, Indic transliteration & commodity search)
 * E. Subscription Trial & Read-Only Lifecycle (30-day trial, Day 23/27/29/30 reminders, ₹299 no-auto-pay, read-only write block + JSON backup export)
 * F. Payment Integration Security (UPI checkout, client claim/screenshot blocking, HMAC-SHA256 webhook + server confirmation, replay dedup, tax receipt, refunds & reconciliation)
 */
class Part4OperationsTest {

  private lateinit var authDao: OpsMemoryAuthDao
  private lateinit var rbacDao: OpsMemoryRbacDao
  private lateinit var tenantDao: OpsMemoryTenantDao
  private lateinit var catalogDao: OpsMemoryCatalogDao
  private lateinit var posKhataDao: OpsMemoryPosKhataDao
  private lateinit var purchaseDao: OpsMemoryPurchaseDao
  private lateinit var part4Dao: Part4MemoryDao

  private lateinit var guard: TenantAuthorizationGuard
  private lateinit var authRepo: AuthRepository
  private lateinit var kiranaRepo: KiranaRepository
  private lateinit var posRepo: PosRepository
  private lateinit var invPurchaseRepo: InventoryPurchaseRepository
  private lateinit var sharedCatalogRepo: SharedBarcodeNetworkRepository
  private lateinit var multiStoreRepo: MultiStoreGovernanceRepository

  @Before
  fun setUp() {
    authDao = OpsMemoryAuthDao()
    tenantDao = OpsMemoryTenantDao()
    rbacDao = OpsMemoryRbacDao(authDao)
    catalogDao = OpsMemoryCatalogDao(tenantDao)
    posKhataDao = OpsMemoryPosKhataDao()
    purchaseDao = OpsMemoryPurchaseDao()
    part4Dao = Part4MemoryDao()

    guard = TenantAuthorizationGuard(rbacDao, tenantDao)
    authRepo = AuthRepository(authDao, rbacDao, tenantDao)
    kiranaRepo = KiranaRepository(authDao, rbacDao, tenantDao, guard)
    posRepo = PosRepository(tenantDao, catalogDao, posKhataDao, guard)
    invPurchaseRepo = InventoryPurchaseRepository(tenantDao, rbacDao, catalogDao, purchaseDao, guard)
    sharedCatalogRepo = SharedBarcodeNetworkRepository(part4Dao, tenantDao, catalogDao, guard)
    multiStoreRepo = MultiStoreGovernanceRepository(authDao, rbacDao, tenantDao, posKhataDao, purchaseDao, part4Dao, guard)
  }

  @Test
  fun `shared barcode network enforces validation duplicates moderation versioning regional search and private economics`() = runTest {
    val owner1 = authRepo.signup("Asha Naik", "asha@naikkirana.in", "9811100001", "Pass1234", "Naik Supermart", "Bhubaneswar", "Odisha") as AuthResult.Authenticated
    val shop1 = owner1.session.activeShopId!!
    val owner2 = authRepo.signup("Vikram Roy", "vikram@roybazar.in", "9811100002", "Pass1234", "Roy Bazar", "Cuttack", "Odisha") as AuthResult.Authenticated
    val shop2 = owner2.session.activeShopId!!

    // Invalid pack size rejected
    val badPack = sharedCatalogRepo.submitContribution(
      owner1.user.id,
      shop1,
      SharedCatalogContributionInput(
        barcode = "8901058001129",
        productName = "Aashirvaad Shudh Chakki Atta",
        brand = "ITC",
        category = "Staples",
        packSize = "large bag",
        variantLabel = "Whole Wheat",
        unit = "kg",
        mrpPaise = 32_500L,
      ),
    )
    assertTrue(badPack.isFailure)

    // Valid contribution -> PENDING_MODERATION v1
    val pending = sharedCatalogRepo.submitContribution(
      owner1.user.id,
      shop1,
      SharedCatalogContributionInput(
        barcode = "8901058001129",
        productName = "Aashirvaad Shudh Chakki Atta",
        brand = "ITC",
        category = "Staples",
        packSize = "5kg",
        variantLabel = "Whole Wheat",
        unit = "kg",
        mrpPaise = 32_500L,
        regionalNames = mapOf(AppLanguage.HI to "आशीर्वाद आटा", AppLanguage.OR to "ଆଶୀର୍ବାଦ ଅଟା"),
      ),
    ).getOrThrow()
    assertEquals(SharedCatalogStatus.PENDING_MODERATION.name, pending.status)
    assertEquals(1, pending.catalogVersion)

    // Cannot adopt before verification
    val prematureAdopt = sharedCatalogRepo.adoptVerifiedEntryToPrivateShop(
      owner2.user.id, shop2, pending.id, "ATTA-5KG", 27_000L, 31_000L, 10_000L,
    )
    assertTrue(prematureAdopt.isFailure)

    // Duplicate barcode check rejects duplicate contribution cleanly
    val dupResult = sharedCatalogRepo.submitContribution(
      owner2.user.id,
      shop2,
      SharedCatalogContributionInput(
        barcode = "8901058001129",
        productName = "Atta Copy",
        brand = "ITC",
        category = "Staples",
        packSize = "5kg",
        variantLabel = "Whole Wheat",
        unit = "kg",
        mrpPaise = 32_000L,
      ),
    )
    assertTrue(dupResult.isFailure)

    // Verify & bump version
    val verified = sharedCatalogRepo.moderateContribution(owner1.user.id, shop1, pending.id, approve = true, notes = "Verified EAN & MRP").getOrThrow()
    assertEquals(SharedCatalogStatus.VERIFIED.name, verified.status)
    assertEquals(2, verified.catalogVersion)

    // Regional search matches Odia & Hindi queries offline
    val allEntries = sharedCatalogRepo.observeSharedCatalog().first()
    assertEquals(1, sharedCatalogRepo.searchSharedCatalogOffline(allEntries, "ଅଟା").size)
    assertEquals(1, sharedCatalogRepo.searchSharedCatalogOffline(allEntries, "आशीर्वाद").size)

    // Shop 2 adopts metadata with its OWN private purchase cost & selling price
    val adopted = sharedCatalogRepo.adoptVerifiedEntryToPrivateShop(
      actorUserId = owner2.user.id,
      shopId = shop2,
      entryId = verified.id,
      sku = "ITC-ATTA-5K",
      privatePurchaseCostPaise = 26_500L,
      privateSellingPricePaise = 30_500L,
      openingStockMilli = 20_000L,
    ).getOrThrow()
    assertEquals(shop2, adopted.shopId)
    assertEquals(26_500L, adopted.purchaseCostPaise)
    assertEquals(30_500L, adopted.sellingPricePaise)
    assertEquals(32_500L, adopted.mrpPaise)
    // Shop 1 remains completely untouched and private
    assertTrue(tenantDao.getProductsSnapshot(shop1).isEmpty())
  }

  @Test
  fun `kirana network rejects fake merchants enforces ssrf and requires strict dual-shop exchange approval`() = runTest {
    val ownerA = authRepo.signup("Shop A Owner", "a@kirana.in", "9822200001", "Pass1234", "Kaveri Mart", "Pune", "Maharashtra") as AuthResult.Authenticated
    val shopA = ownerA.session.activeShopId!!
    val ownerB = authRepo.signup("Shop B Owner", "b@kirana.in", "9822200002", "Pass1234", "Sahyadri Traders", "Pune", "Maharashtra") as AuthResult.Authenticated
    val shopB = ownerB.session.activeShopId!!
    val ownerC = authRepo.signup("Shop C Rogue", "c@kirana.in", "9822200003", "Pass1234", "Third Party Shop", "Pune", "Maharashtra") as AuthResult.Authenticated
    val shopC = ownerC.session.activeShopId!!

    // 1. Unconfigured adapter NEVER fabricates nearby stores or stock availability
    val unconfiguredRepo = KiranaNetworkRepository(part4Dao, rbacDao, tenantDao, guard, UnconfiguredKiranaNetworkAdapter())
    val dirSync = unconfiguredRepo.syncDirectoryFromBackend(ownerA.user.id, shopA, "Pune", "Maharashtra", 10)
    assertTrue(dirSync is BackendSyncResult.BackendNotConfigured)
    assertTrue(part4Dao.getNetworkMerchantsSnapshot().isEmpty())
    val stockQuote = unconfiguredRepo.queryLiveOptInAvailability(ownerA.user.id, shopA, "Rice", "Pune")
    assertTrue(stockQuote is BackendSyncResult.BackendNotConfigured)

    // 2. SSRF & HTTPS endpoint validation
    assertTrue(NetworkUrlSecurityValidator.validatePublicHttpsEndpoint("http://api.oskhetri.in/net").isFailure)
    assertTrue(NetworkUrlSecurityValidator.validatePublicHttpsEndpoint("https://127.0.0.1/admin").isFailure)
    assertTrue(NetworkUrlSecurityValidator.validatePublicHttpsEndpoint("https://192.168.1.50/internal").isFailure)
    assertTrue(NetworkUrlSecurityValidator.validatePublicHttpsEndpoint("https://10.0.0.4/internal").isFailure)
    assertTrue(NetworkUrlSecurityValidator.validatePublicHttpsEndpoint("https://network.oskhetri.in/v1").isSuccess)

    // 3. Configured backend adapter syncs real directory nodes
    val liveAdapter = FakeConfiguredNetworkAdapter(shopA, shopB)
    val networkRepo = KiranaNetworkRepository(part4Dao, rbacDao, tenantDao, guard, liveAdapter)
    val synced = networkRepo.syncDirectoryFromBackend(ownerA.user.id, shopA, "Pune", "Maharashtra", 10)
    assertTrue(synced is BackendSyncResult.Success)
    assertEquals(2, part4Dao.getNetworkMerchantsSnapshot().size)

    // 4. Dual-shop exchange approval enforcement
    val exchange = networkRepo.requestStockExchange(
      actorUserId = ownerA.user.id,
      requesterShopId = shopA,
      providerShopId = shopB,
      providerShopName = "Sahyadri Traders",
      barcode = "8901234560001",
      productName = "Indrayani Rice 10kg",
      unit = "bag",
      qtyMilli = 5_000L,
      agreedUnitCostPaise = 62_000L,
    ).getOrThrow()
    assertTrue(exchange.requesterApproved)
    assertFalse(exchange.providerApproved)
    assertEquals(StockExchangeStatus.REQUESTED.name, exchange.status)

    // Non-participant Shop C CANNOT approve/hijack the exchange
    val thirdPartyAttempt = networkRepo.respondToStockExchange(ownerC.user.id, shopC, exchange.id, approve = true)
    assertTrue(thirdPartyAttempt.isFailure)
    assertTrue(thirdPartyAttempt.exceptionOrNull() is SecurityException)

    // Even before provider approval, delivery cannot start
    val prematureDelivery = networkRepo.updateExchangeDeliveryStatus(ownerA.user.id, shopA, exchange.id, "DISPATCHED", "Driver out")
    assertTrue(prematureDelivery.isFailure)

    // Provider Shop B approves -> transitions to BOTH_APPROVED_COMPLETED and increments verified tx reputation
    val completed = networkRepo.respondToStockExchange(ownerB.user.id, shopB, exchange.id, approve = true, "Pickup at 5 PM").getOrThrow()
    assertEquals(StockExchangeStatus.BOTH_APPROVED_COMPLETED.name, completed.status)
    assertTrue(completed.requesterApproved && completed.providerApproved)
    assertEquals(1, part4Dao.findNetworkMerchantByShopId(shopA)?.verifiedTxCount)
    assertEquals(1, part4Dao.findNetworkMerchantByShopId(shopB)?.verifiedTxCount)

    // 5. Group purchase pooling & aggregated demand
    val pool = networkRepo.createGroupPurchasePool(
      actorUserId = ownerA.user.id,
      shopId = shopA,
      distributorName = "Pune Agro Wholesale",
      productName = "Indrayani Rice 10kg",
      barcode = "8901234560001",
      unit = "bag",
      targetQtyMilli = 50_000L,
      initialPledgeMilli = 20_000L,
      poolUnitPricePaise = 58_000L,
      city = "Pune",
    ).getOrThrow()
    assertEquals(GroupPoolStatus.OPEN.name, pool.status)
    val lockedPool = networkRepo.pledgeToGroupPool(ownerB.user.id, shopB, pool.id, 30_000L).getOrThrow()
    assertEquals(GroupPoolStatus.LOCKED_ORDERED.name, lockedPool.status)
  }

  @Test
  fun `multistore consolidated dashboard staff sales approval governance and 11-language engine`() = runTest {
    val owner = authRepo.signup("Rohan Mehta", "rohan@mehtastores.in", "9833300001", "Pass1234", "Mehta Main", "Ahmedabad", "Gujarat") as AuthResult.Authenticated
    val shop1 = owner.session.activeShopId!!
    val branch2 = authRepo.createAdditionalShop(owner.user.id, owner.session.id, "Mehta Satellite", "Ahmedabad", "Gujarat", "", "").getOrThrow()
    val shop2 = branch2.id

    // Add cashier to shop1
    kiranaRepo.inviteStaffMember(owner.user.id, shop1, "Cashier Geeta", "geeta@mehtastores.in", "9833300002", "StaffPass1", RoleCode.CASHIER).getOrThrow()
    val geeta = authDao.findUserByEmail("geeta@mehtastores.in")!!

    // Add products and bills across both shops
    val p1 = invPurchaseRepo.saveProductRich(owner.user.id, shop1, "SKU1", "890001", "Sugar 1kg", "Staples", "Madhur", "1kg", "kg", 4_000L, 5_000L, 4_600L, 0, "", true, "", false, 50_000L, 5_000L, "B1", null).getOrThrow()
    val p2 = invPurchaseRepo.saveProductRich(owner.user.id, shop2, "SKU2", "890002", "Oil 1L", "Oils", "Fortune", "1L", "L", 11_000L, 14_000L, 13_000L, 500, "", true, "", false, 30_000L, 5_000L, "B2", null).getOrThrow()

    posRepo.completeBill(PosCheckoutRequest(geeta.id, shop1, "bill-1", listOf(PosCartLineInput(p1.id, null, p1.name, "", p1.unit, 2_000L, p1.sellingPricePaise, p1.purchaseCostPaise, 0L, 0)), "CASH", TaxMode.INCLUSIVE, DiscountType.FLAT_PAISE, 0L, null, 10_000L, 0L, "")).getOrThrow()
    posRepo.completeBill(PosCheckoutRequest(owner.user.id, shop2, "bill-2", listOf(PosCartLineInput(p2.id, null, p2.name, "", p2.unit, 1_000L, p2.sellingPricePaise, p2.purchaseCostPaise, 0L, 500)), "UPI", TaxMode.INCLUSIVE, DiscountType.FLAT_PAISE, 0L, null, 0L, 0L, "")).getOrThrow()

    val memberships = rbacDao.observeMembershipsForUser(owner.user.id).first()
    val consolidated = multiStoreRepo.buildConsolidatedDashboard(memberships)
    assertEquals(2, consolidated.totalStores)
    assertEquals(2, consolidated.totalBills)
    assertEquals(9_200L + 13_000L, consolidated.totalNetSalesPaise)

    // Staff-wise sales attribution & language preference update
    multiStoreRepo.updateStaffLanguagePreference(owner.user.id, shop1, geeta.id, AppLanguage.GU).getOrThrow()
    val staff = rbacDao.observeStaffForShop(shop1).first()
    val staffSales = multiStoreRepo.computeStaffSales(staff, posKhataDao.getSaleBillsSnapshot(shop1))
    val geetaSales = staffSales.first { it.userId == geeta.id }
    assertEquals(9_200L, geetaSales.totalSalesPaise)
    assertEquals(AppLanguage.GU, geetaSales.preferredLanguage)

    // Approval workflow: Cashier can request, Cashier CANNOT approve; Owner CAN approve
    val req = multiStoreRepo.submitApprovalRequest(geeta.id, shop1, ApprovalActionType.LARGE_DISCOUNT, "15% festival discount bill", 15_000L).getOrThrow()
    val cashierApprove = multiStoreRepo.reviewApprovalRequest(geeta.id, shop1, req.id, approve = true)
    assertTrue(cashierApprove.isFailure)
    val ownerApprove = multiStoreRepo.reviewApprovalRequest(owner.user.id, shop1, req.id, approve = true, "Approved by owner").getOrThrow()
    assertEquals(ApprovalStatus.APPROVED.name, ownerApprove.status)

    // Verify all 11 languages + transliteration + localized thermal receipt
    assertEquals(11, AppLanguage.entries.size)
    val distinctSubtitles = AppLanguage.entries.map { OskhetriI18n.forLanguage(it).brandSubtitle }.toSet()
    assertEquals(11, distinctSubtitles.size)
    assertTrue(AppLanguage.entries.all { OskhetriI18n.forLanguage(it).navHome.isNotBlank() && OskhetriI18n.forLanguage(it).receiptTotal.isNotBlank() })
    assertTrue(KiranaTransliterator.matchesRegionalQuery("चावल", "Basmati Rice 1kg"))
    assertTrue(KiranaTransliterator.matchesRegionalQuery("ଅଟା", "Wheat Atta 5kg"))

    val bill1 = posKhataDao.getSaleBillsSnapshot(shop1).first()
    val items1 = posKhataDao.getBillItems(shop1, bill1.id)
    val hindiTicket = EscPosTicketFormatter.buildReadableTicket(rbacDao.findShopById(shop1), bill1, items1, ThermalWidth.MM_58, AppLanguage.HI)
    assertTrue(hindiTicket.contains(OskhetriI18n.hindi.receiptTotal))
  }

  @Test
  fun `subscription trial reminders expiry read-only backup export and hmac payment security`() = runTest {
    val owner = authRepo.signup("Suresh Das", "suresh@dasmart.in", "9844400001", "Pass1234", "Das Provision", "Cuttack", "Odisha") as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    val webhookSecret = "whsec_oskhetri_test_secret_987654"
    val mockPg = FakeVerifiedPaymentGateway(webhookSecret)
    val subRepo = SubscriptionPaymentRepository(part4Dao, rbacDao, tenantDao, guard, mockPg)

    val initialSub = rbacDao.getSubscription(shopId)!!
    assertEquals(SubscriptionPlan.TRIAL_30D.name, initialSub.plan)
    assertFalse(initialSub.autoRenew) // Never auto-renew

    // Reminder schedule hits Day 23, 27, 29, 30
    val day23 = initialSub.trialStartedAt + 23L * DAY_MS_4 + 1000L
    val eval23 = SubscriptionPaymentRepository.evaluate(initialSub, day23)
    assertEquals(23, eval23.dueReminderMilestoneDay)
    assertFalse(eval23.isReadOnlyMode)
    subRepo.acknowledgeReminderDay(owner.user.id, shopId, 23).getOrThrow()

    val subAfter23 = rbacDao.getSubscription(shopId)!!
    val eval27 = SubscriptionPaymentRepository.evaluate(subAfter23, initialSub.trialStartedAt + 27L * DAY_MS_4 + 1000L)
    assertEquals(27, eval27.dueReminderMilestoneDay)

    val eval29 = SubscriptionPaymentRepository.evaluate(subAfter23.copy(lastReminderDay = 27), initialSub.trialStartedAt + 29L * DAY_MS_4 + 1000L)
    assertEquals(29, eval29.dueReminderMilestoneDay)

    // After Day 30 -> expired read-only blocks writes, STILL allows JSON backup export
    val afterExpiry = initialSub.trialEndsAt + 60_000L
    var readOnlyBlocked = false
    try {
      subRepo.assertWritableSubscription(shopId, afterExpiry)
    } catch (_: SubscriptionReadOnlyException) {
      readOnlyBlocked = true
    }
    assertTrue(readOnlyBlocked)
    assertEquals(SubscriptionStatus.EXPIRED_READ_ONLY.name, rbacDao.getSubscription(shopId)?.status)

    val backupJson = kiranaRepo.buildTenantBackupJson(owner.user.id, shopId).getOrThrow()
    assertTrue(backupJson.contains("Das Provision"))
    assertTrue(backupJson.contains("\"schemaVersion\": 5"))

    // Initiate ₹299 annual checkout -> PENDING_WEBHOOK (does NOT activate subscription)
    val (pendingPay, upiUri) = subRepo.initiateAnnualCheckout(owner.user.id, shopId, "UPI").getOrThrow()
    assertEquals(SubscriptionPricing.ANNUAL_AMOUNT_PAISE, pendingPay.amountPaise)
    assertEquals(SubscriptionPaymentStatus.PENDING_WEBHOOK.name, pendingPay.status)
    assertNotNull(upiUri)
    assertEquals(SubscriptionStatus.EXPIRED_READ_ONLY.name, rbacDao.getSubscription(shopId)?.status)

    // Client-side screenshot / unverified SDK claim NEVER activates subscription
    val rejectedClaim = subRepo.rejectUnverifiedClientPaymentClaim(owner.user.id, shopId, pendingPay.orderId, "upi_screenshot_upload").getOrThrow()
    assertEquals(SubscriptionPaymentStatus.CLIENT_UNVERIFIED_REJECTED.name, rejectedClaim.status)
    assertEquals(SubscriptionStatus.EXPIRED_READ_ONLY.name, rbacDao.getSubscription(shopId)?.status)

    // Tampered webhook signature throws SecurityException & leaves read-only active
    val rawBody = """{"event":"payment.captured","order_id":"${pendingPay.orderId}","payment_id":"pay_real_123","amount":29900}"""
    val forgedRes = subRepo.verifyWebhookAndActivate(
      actorUserId = owner.user.id,
      shopId = shopId,
      orderId = pendingPay.orderId,
      paymentId = "pay_real_123",
      webhookEventId = "evt_forged_1",
      rawWebhookBody = rawBody,
      signatureHeader = "deadbeef0000",
      nowMillis = afterExpiry,
    )
    assertTrue(forgedRes.isFailure)
    assertTrue(forgedRes.exceptionOrNull() is SecurityException)
    assertEquals(SubscriptionStatus.EXPIRED_READ_ONLY.name, rbacDao.getSubscription(shopId)?.status)

    // Tampered server amount (₹1 instead of ₹299) is rejected even with valid signature
    mockPg.overrideCapturedAmountPaise = 100L
    val validSig = SignedWebhookVerifier.computeHmacSha256Hex(rawBody, webhookSecret)
    val tamperedAmtRes = subRepo.verifyWebhookAndActivate(
      actorUserId = owner.user.id,
      shopId = shopId,
      orderId = pendingPay.orderId,
      paymentId = "pay_real_123",
      webhookEventId = "evt_tamper_amt",
      rawWebhookBody = rawBody,
      signatureHeader = validSig,
      nowMillis = afterExpiry,
    )
    assertTrue(tamperedAmtRes.isFailure)
    assertTrue(tamperedAmtRes.exceptionOrNull() is SecurityException)

    // Valid signed webhook + confirmed ₹299 server verification activates 365 days + receipt + no auto-pay
    mockPg.overrideCapturedAmountPaise = SubscriptionPricing.ANNUAL_AMOUNT_PAISE
    val reactivated = subRepo.verifyWebhookAndActivate(
      actorUserId = owner.user.id,
      shopId = shopId,
      orderId = pendingPay.orderId,
      paymentId = "pay_real_123",
      webhookEventId = "evt_valid_299",
      rawWebhookBody = rawBody,
      signatureHeader = validSig,
      nowMillis = afterExpiry,
    ).getOrThrow()

    assertEquals(SubscriptionPlan.ANNUAL_299.name, reactivated.plan)
    assertEquals(SubscriptionStatus.ACTIVE.name, reactivated.status)
    assertFalse(reactivated.autoRenew)
    assertEquals(afterExpiry + 365L * DAY_MS_4, reactivated.currentPeriodEnd)

    // Store is writable again
    subRepo.assertWritableSubscription(shopId, afterExpiry + 1_000L)

    // Replaying same webhook event ID is safely deduplicated (periodEnd unchanged)
    val replayed = subRepo.verifyWebhookAndActivate(
      actorUserId = owner.user.id,
      shopId = shopId,
      orderId = pendingPay.orderId,
      paymentId = "pay_real_123",
      webhookEventId = "evt_valid_299",
      rawWebhookBody = rawBody,
      signatureHeader = validSig,
      nowMillis = afterExpiry + 5_000L,
    ).getOrThrow()
    assertEquals(reactivated.currentPeriodEnd, replayed.currentPeriodEnd)

    // Receipt & reconciliation
    val reconciled = subRepo.reconcilePayment(owner.user.id, shopId, pendingPay.orderId).getOrThrow()
    assertTrue(reconciled.reconciled)
    val receiptText = subRepo.formatPaymentReceipt(rbacDao.findShopById(shopId), reconciled)
    assertTrue(receiptText.contains("₹299.00 INR"))
    assertTrue(receiptText.contains("Webhook Verified: YES"))

    // Refund reverts subscription to EXPIRED_READ_ONLY
    val refunded = subRepo.recordRefund(owner.user.id, shopId, pendingPay.orderId, "Duplicate order", afterExpiry + 10_000L).getOrThrow()
    assertEquals(SubscriptionPaymentStatus.REFUNDED.name, refunded.status)
    assertEquals(SubscriptionStatus.EXPIRED_READ_ONLY.name, rbacDao.getSubscription(shopId)?.status)
  }
}

private class FakeConfiguredNetworkAdapter(
  private val shopA: String,
  private val shopB: String,
) : KiranaNetworkBackendAdapter {
  override val isServerConfigured: Boolean = true

  override suspend fun fetchParticipatingNodes(
    city: String,
    state: String,
    radiusKm: Int,
    includeDistributors: Boolean,
  ): BackendSyncResult<List<NetworkMerchantProfileEntity>> {
    val now = System.currentTimeMillis()
    return BackendSyncResult.Success(
      listOf(
        NetworkMerchantProfileEntity(
          id = "node-$shopA",
          shopId = shopA,
          shopCode = "OSK-A",
          businessName = "Kaveri Mart",
          nodeType = NetworkNodeType.KIRANA.name,
          city = city,
          state = state,
          distanceKm = 0.5,
          optInStockSummary = "Rice, Sugar",
          deliverySupported = true,
          reputationScoreBps = 460,
          verifiedTxCount = 0,
          lastSyncedAt = now,
        ),
        NetworkMerchantProfileEntity(
          id = "node-$shopB",
          shopId = shopB,
          shopCode = "OSK-B",
          businessName = "Sahyadri Traders",
          nodeType = NetworkNodeType.DISTRIBUTOR.name,
          city = city,
          state = state,
          distanceKm = 2.1,
          optInStockSummary = "Indrayani Rice 10kg, Toor Dal",
          deliverySupported = true,
          reputationScoreBps = 480,
          verifiedTxCount = 0,
          lastSyncedAt = now,
        ),
      ),
    )
  }

  override suspend fun queryOptInStockAvailability(query: String, city: String): BackendSyncResult<List<NetworkStockQuote>> =
    BackendSyncResult.Success(
      listOf(
        NetworkStockQuote(
          merchantId = "node-$shopB",
          shopCode = "OSK-B",
          businessName = "Sahyadri Traders",
          city = city,
          productSummary = "Indrayani Rice 10kg",
          availableForExchange = true,
          deliverySupported = true,
          syncedAt = System.currentTimeMillis(),
        ),
      ),
    )

  override suspend fun registerOptInStore(shop: ShopEntity, optInStockSummary: String): BackendSyncResult<NetworkMerchantProfileEntity> =
    BackendSyncResult.Success(
      NetworkMerchantProfileEntity(
        id = "node-${shop.id}",
        shopId = shop.id,
        shopCode = shop.shopCode,
        businessName = shop.name,
        nodeType = NetworkNodeType.KIRANA.name,
        city = shop.city,
        state = shop.state,
        optInStockSummary = optInStockSummary,
        deliverySupported = shop.deliveryAvailable,
        lastSyncedAt = System.currentTimeMillis(),
      ),
    )
}

private class FakeVerifiedPaymentGateway(
  private val webhookSecret: String,
) : AuthorizedPaymentGatewayAdapter {
  override val providerName: String = "RAZORPAY_VERIFIED_TEST"
  override val isLiveConfigured: Boolean = true
  var overrideCapturedAmountPaise: Long = SubscriptionPricing.ANNUAL_AMOUNT_PAISE

  override suspend fun createAnnualOrder(
    shopId: String,
    shopName: String,
    receiptRef: String,
    preferredMethod: String,
  ): PaymentOrderInitResult {
    val oid = "order_${IdGenerator.newUuid().take(10)}"
    return PaymentOrderInitResult(
      accepted = true,
      providerName = providerName,
      orderId = oid,
      amountPaise = SubscriptionPricing.ANNUAL_AMOUNT_PAISE,
      currency = SubscriptionPricing.CURRENCY_INR,
      upiIntentUri = "upi://pay?pa=oskhetri@icici&pn=OSKHETRI&am=299.00&cu=INR&tr=$oid",
    )
  }

  override fun verifyWebhookSignature(rawWebhookBody: String, signatureHeader: String): Boolean =
    SignedWebhookVerifier.verifySignature(rawWebhookBody, signatureHeader, webhookSecret)

  override suspend fun confirmPaymentOnServer(orderId: String, paymentId: String): ServerPaymentConfirmation {
    return ServerPaymentConfirmation(
      verified = overrideCapturedAmountPaise == SubscriptionPricing.ANNUAL_AMOUNT_PAISE,
      orderId = orderId,
      paymentId = paymentId,
      capturedAmountPaise = overrideCapturedAmountPaise,
      currency = SubscriptionPricing.CURRENCY_INR,
      paymentMethod = "UPI",
      failureReason = if (overrideCapturedAmountPaise != SubscriptionPricing.ANNUAL_AMOUNT_PAISE) {
        "Amount mismatch detected by server PG verification."
      } else null,
    )
  }

  override suspend fun issueRefund(paymentId: String, amountPaise: Long, reason: String): GatewayRefundResult {
    return GatewayRefundResult(
      success = true,
      refundId = "rfnd_${IdGenerator.newUuid().take(8)}",
      refundedPaise = amountPaise,
    )
  }
}

private class Part4MemoryDao : Part4NetworkGovernanceDao {
  private val catalog = MutableStateFlow<Map<String, SharedBarcodeCatalogEntity>>(emptyMap())
  private val merchants = MutableStateFlow<Map<String, NetworkMerchantProfileEntity>>(emptyMap())
  private val exchanges = MutableStateFlow<Map<String, NetworkStockExchangeEntity>>(emptyMap())
  private val messages = MutableStateFlow<List<NetworkMessageEntity>>(emptyList())
  private val pools = MutableStateFlow<Map<String, GroupPurchasePoolEntity>>(emptyMap())
  private val pledges = MutableStateFlow<Map<String, GroupPurchasePledgeEntity>>(emptyMap())
  private val approvals = MutableStateFlow<Map<String, ApprovalRequestEntity>>(emptyMap())
  private val payments = MutableStateFlow<Map<String, SubscriptionPaymentEntity>>(emptyMap())

  override fun observeSharedCatalog(): Flow<List<SharedBarcodeCatalogEntity>> =
    catalog.map { it.values.sortedByDescending { e -> e.updatedAt } }
  override suspend fun getSharedCatalogSnapshot() = catalog.value.values.toList()
  override suspend fun findCatalogByBarcode(barcode: String) = catalog.value.values.filter { it.barcode == barcode }
  override suspend fun findCatalogByDedupKey(dedupKey: String) = catalog.value.values.firstOrNull { it.normalizedDedupKey == dedupKey }
  override suspend fun findCatalogEntry(id: String) = catalog.value[id]
  override suspend fun upsertSharedCatalogEntry(entry: SharedBarcodeCatalogEntity) { catalog.value = catalog.value + (entry.id to entry) }
  override suspend fun upsertSharedCatalogBatch(entries: List<SharedBarcodeCatalogEntity>) {
    catalog.value = catalog.value + entries.associateBy { it.id }
  }

  override fun observeNetworkMerchants(): Flow<List<NetworkMerchantProfileEntity>> =
    merchants.map { it.values.toList() }
  override suspend fun getNetworkMerchantsSnapshot() = merchants.value.values.toList()
  override suspend fun findNetworkMerchant(id: String) = merchants.value[id]
  override suspend fun findNetworkMerchantByShopId(shopId: String) = merchants.value.values.firstOrNull { it.shopId == shopId }
  override suspend fun upsertNetworkMerchant(profile: NetworkMerchantProfileEntity) { merchants.value = merchants.value + (profile.id to profile) }
  override suspend fun upsertNetworkMerchants(profiles: List<NetworkMerchantProfileEntity>) {
    merchants.value = merchants.value + profiles.associateBy { it.id }
  }

  override fun observeExchangesForShop(shopId: String): Flow<List<NetworkStockExchangeEntity>> =
    exchanges.map { m -> m.values.filter { it.requesterShopId == shopId || it.providerShopId == shopId } }
  override suspend fun getExchangesSnapshot(shopId: String) =
    exchanges.value.values.filter { it.requesterShopId == shopId || it.providerShopId == shopId }
  override suspend fun findExchange(exchangeId: String) = exchanges.value[exchangeId]
  override suspend fun upsertExchange(exchange: NetworkStockExchangeEntity) { exchanges.value = exchanges.value + (exchange.id to exchange) }

  override fun observeMessagesForShop(shopId: String): Flow<List<NetworkMessageEntity>> =
    messages.map { list -> list.filter { it.senderShopId == shopId || it.recipientShopId == shopId } }
  override suspend fun insertNetworkMessage(message: NetworkMessageEntity) { messages.value = listOf(message) + messages.value }

  override fun observeGroupPools(): Flow<List<GroupPurchasePoolEntity>> = pools.map { it.values.toList() }
  override suspend fun findGroupPool(poolId: String) = pools.value[poolId]
  override suspend fun upsertGroupPool(pool: GroupPurchasePoolEntity) { pools.value = pools.value + (pool.id to pool) }

  override fun observeGroupPledges(): Flow<List<GroupPurchasePledgeEntity>> = pledges.map { it.values.toList() }
  override suspend fun getPledgesForPool(poolId: String) = pledges.value.values.filter { it.poolId == poolId }
  override suspend fun upsertGroupPledge(pledge: GroupPurchasePledgeEntity) { pledges.value = pledges.value + (pledge.id to pledge) }

  override fun observeApprovalsForShop(shopId: String): Flow<List<ApprovalRequestEntity>> =
    approvals.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun findApproval(shopId: String, approvalId: String) =
    approvals.value[approvalId]?.takeIf { it.shopId == shopId }
  override suspend fun upsertApproval(approval: ApprovalRequestEntity) { approvals.value = approvals.value + (approval.id to approval) }

  override fun observePaymentsForShop(shopId: String): Flow<List<SubscriptionPaymentEntity>> =
    payments.map { m -> m.values.filter { it.shopId == shopId } }
  override suspend fun getPaymentsSnapshot(shopId: String) = payments.value.values.filter { it.shopId == shopId }
  override suspend fun findPaymentByOrderId(orderId: String) = payments.value.values.firstOrNull { it.orderId == orderId }
  override suspend fun findPaymentByWebhookEventId(eventId: String) = payments.value.values.firstOrNull { it.webhookEventId == eventId }
  override suspend fun upsertPayment(payment: SubscriptionPaymentEntity) { payments.value = payments.value + (payment.id to payment) }
}
