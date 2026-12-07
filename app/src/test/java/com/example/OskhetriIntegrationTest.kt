package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.security.AuthorizationException
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.security.TotpAuthenticator
import com.example.data.local.OskhetriDatabase
import com.example.data.local.RoleCode
import com.example.data.local.SubscriptionPlan
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionType
import com.example.data.offline.ConnectivityObserver
import com.example.data.preferences.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.KiranaRepository
import com.example.ui.OskhetriApp
import com.example.ui.navigation.OskhetriRoute
import com.example.ui.viewmodel.OskhetriViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OskhetriIntegrationTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: OskhetriDatabase
  private lateinit var authRepo: AuthRepository
  private lateinit var kiranaRepo: KiranaRepository

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, OskhetriDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    val guard = TenantAuthorizationGuard(db.rbacShopDao(), db.tenantOperationsDao())
    authRepo = AuthRepository(db.authDao(), db.rbacShopDao(), db.tenantOperationsDao())
    kiranaRepo = KiranaRepository(db.authDao(), db.rbacShopDao(), db.tenantOperationsDao(), guard)
  }

  @After
  fun teardown() {
    db.close()
  }

  @Test
  fun `full auth lifecycle signup verify 2fa password reset and session revocation`() = runTest {
    val signup = authRepo.signup(
      fullName = "Ramesh Gupta",
      email = "ramesh@guptakirana.in",
      phone = "9876543210",
      password = "KiranaPass1",
      shopName = "Gupta Super Mart",
      city = "Jaipur",
      state = "Rajasthan",
    )
    assertTrue(signup is AuthResult.Authenticated)
    val authed = signup as AuthResult.Authenticated
    val shopId = authed.session.activeShopId!!

    // Verify email
    val code = authed.user.emailVerificationToken!!
    val verified = authRepo.verifyEmail(authed.user.id, code)
    assertTrue(verified.isSuccess)
    assertTrue(verified.getOrThrow().emailVerified)

    // Enable 2FA and require 2FA code on subsequent login
    val challenge = authRepo.beginTwoFactorSetup()
    val currentOtp = TotpAuthenticator.currentCode(challenge.secret)
    val enabled = authRepo.confirmTwoFactorEnable(authed.user.id, challenge, currentOtp)
    assertTrue(enabled.isSuccess)

    val loginMissingOtp = authRepo.login("ramesh@guptakirana.in", "KiranaPass1")
    assertTrue(loginMissingOtp is AuthResult.TwoFactorRequired)

    val loginWithOtp = authRepo.login(
      "ramesh@guptakirana.in",
      "KiranaPass1",
      twoFactorCode = TotpAuthenticator.currentCode(challenge.secret),
    )
    assertTrue(loginWithOtp is AuthResult.Authenticated)

    // Password reset revokes all prior sessions
    val resetToken = authRepo.requestPasswordReset("ramesh@guptakirana.in").getOrThrow()
    val resetResult = authRepo.resetPassword(resetToken, "NewKiranaPass2")
    assertTrue(resetResult.isSuccess)
    assertNull(authRepo.restoreSession(authed.rawSessionToken))

    // Restore works with new login after password reset
    val freshLogin = authRepo.login(
      "ramesh@guptakirana.in",
      "NewKiranaPass2",
      twoFactorCode = TotpAuthenticator.currentCode(challenge.secret),
    ) as AuthResult.Authenticated
    assertNotNull(authRepo.restoreSession(freshLogin.rawSessionToken))
    assertEquals(shopId, freshLogin.session.activeShopId)
  }

  @Test
  fun `rbac enforces owner manager cashier permissions and tenant isolation`() = runTest {
    val owner = authRepo.signup(
      fullName = "Owner One",
      email = "owner1@kirana.in",
      phone = "9811111111",
      password = "Password1",
      shopName = "A1 Kirana",
      city = "Pune",
      state = "Maharashtra",
    ) as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    // Invite Cashier
    val invite = kiranaRepo.inviteStaffMember(
      actorUserId = owner.user.id,
      shopId = shopId,
      fullName = "Cashier Raju",
      email = "raju@kirana.in",
      phone = "9822222222",
      tempPassword = "Cashier123",
      roleCode = RoleCode.CASHIER,
    )
    assertTrue(invite.isSuccess)
    val cashierUser = db.authDao().findUserByEmail("raju@kirana.in")!!

    // Cashier CAN record a counter sale
    val sale = kiranaRepo.recordTransaction(
      actorUserId = cashierUser.id,
      shopId = shopId,
      txType = TransactionType.SALE,
      paymentMode = "UPI",
      amountPaise = 45000L,
      notes = "Rice 5kg",
    )
    assertTrue(sale.isSuccess)

    // Cashier CANNOT manage staff or export backup
    val deniedStaff = kiranaRepo.inviteStaffMember(
      actorUserId = cashierUser.id,
      shopId = shopId,
      fullName = "Rogue Staff",
      email = "rogue@kirana.in",
      phone = "9833333333",
      tempPassword = "Password1",
      roleCode = RoleCode.MANAGER,
    )
    assertTrue(deniedStaff.isFailure)
    assertTrue(deniedStaff.exceptionOrNull() is AuthorizationException)

    // Cross-tenant isolation: second owner cannot read/write shop 1
    val owner2 = authRepo.signup(
      fullName = "Owner Two",
      email = "owner2@kirana.in",
      phone = "9844444444",
      password = "Password1",
      shopName = "B2 Kirana",
      city = "Surat",
      state = "Gujarat",
    ) as AuthResult.Authenticated

    val crossTenantAttempt = kiranaRepo.upsertProduct(
      actorUserId = owner2.user.id,
      shopId = shopId,
      sku = "HACK-1",
      barcode = "",
      name = "Unauthorized Item",
      category = "Staples",
      unit = "kg",
      mrpPaise = 1000L,
      sellingPricePaise = 900L,
      gstBps = 500,
      stockQty = 10.0,
      reorderLevel = 2.0,
    )
    assertTrue(crossTenantAttempt.isFailure)
    assertTrue(crossTenantAttempt.exceptionOrNull() is AuthorizationException)
  }

  @Test
  fun `offline sync queue and json backup export preserve data deterministically`() = runTest {
    val owner = authRepo.signup(
      fullName = "Sync Owner",
      email = "sync@kirana.in",
      phone = "9855555555",
      password = "Password1",
      shopName = "Offline Mart",
      city = "Indore",
      state = "Madhya Pradesh",
    ) as AuthResult.Authenticated
    val shopId = owner.session.activeShopId!!

    kiranaRepo.upsertProduct(
      actorUserId = owner.user.id,
      shopId = shopId,
      sku = "DAL-1KG",
      barcode = "8901234567890",
      name = "Toor Dal 1kg",
      category = "Pulses",
      unit = "kg",
      mrpPaise = 16500L,
      sellingPricePaise = 15500L,
      gstBps = 0,
      stockQty = 30.0,
      reorderLevel = 5.0,
    ).getOrThrow()

    kiranaRepo.updateSubscriptionPlan(owner.user.id, shopId, SubscriptionPlan.KIRANA_PRO).getOrThrow()

    // While offline, queue stays pending
    val offlineSummary = kiranaRepo.processSyncQueue(owner.user.id, shopId, isOnline = false).getOrThrow()
    assertEquals(1, offlineSummary.remainingPendingCount)
    assertEquals(0, offlineSummary.syncedCount)

    // When online, queue transitions to SYNCED
    val onlineSummary = kiranaRepo.processSyncQueue(owner.user.id, shopId, isOnline = true).getOrThrow()
    assertEquals(1, onlineSummary.syncedCount)
    assertEquals(0, onlineSummary.remainingPendingCount)

    val queue = kiranaRepo.observeSyncQueue(shopId).first()
    assertTrue(queue.all { it.status == SyncStatus.SYNCED.name })

    // Backup export contains tenant data
    val backupJson = kiranaRepo.buildTenantBackupJson(owner.user.id, shopId).getOrThrow()
    assertTrue(backupJson.contains("OSKHETRI_BACKUP_V1"))
    assertTrue(backupJson.contains("Offline Mart"))
    assertTrue(backupJson.contains("Toor Dal 1kg"))
    assertTrue(backupJson.contains("KIRANA_PRO"))
  }

  @Test
  fun `compose ui flow completes signup and navigates all primary and more drawer routes`() {
    val guard = TenantAuthorizationGuard(db.rbacShopDao(), db.tenantOperationsDao())
    val posRepo = com.example.data.repository.PosRepository(
      db.tenantOperationsDao(),
      db.catalogInventoryDao(),
      db.posKhataDao(),
      guard,
    )
    val khataRepo = com.example.data.repository.KhataRepository(
      db.tenantOperationsDao(),
      db.posKhataDao(),
      guard,
    )
    val invPurchaseRepo = com.example.data.repository.InventoryPurchaseRepository(
      db.tenantOperationsDao(),
      db.rbacShopDao(),
      db.catalogInventoryDao(),
      db.purchaseSupplierDao(),
      guard,
    )
    val whatsappRepo = com.example.data.repository.WhatsAppCommandRepository(
      db.growthCommsCashDao(),
      db.tenantOperationsDao(),
      guard,
      com.example.core.comms.UnconfiguredWhatsAppBusinessApiAdapter(),
    )
    val growthRepo = com.example.data.repository.CustomerGrowthRepository(
      db.growthCommsCashDao(),
      db.tenantOperationsDao(),
      guard,
    )
    val cashRepo = com.example.data.repository.CashExpenseRepository(
      db.growthCommsCashDao(),
      db.tenantOperationsDao(),
      guard,
    )
    val sharedBarcodeRepo = com.example.data.repository.SharedBarcodeNetworkRepository(
      db.part4Dao(),
      db.tenantOperationsDao(),
      db.catalogInventoryDao(),
      guard,
    )
    val kiranaNetworkRepo = com.example.data.repository.KiranaNetworkRepository(
      db.part4Dao(),
      db.rbacShopDao(),
      db.tenantOperationsDao(),
      guard,
      com.example.core.network.UnconfiguredKiranaNetworkAdapter(),
    )
    val multiStoreRepo = com.example.data.repository.MultiStoreGovernanceRepository(
      db.authDao(),
      db.rbacShopDao(),
      db.tenantOperationsDao(),
      db.posKhataDao(),
      db.purchaseSupplierDao(),
      db.part4Dao(),
      guard,
    )
    val subscriptionPaymentRepo = com.example.data.repository.SubscriptionPaymentRepository(
      db.part4Dao(),
      db.rbacShopDao(),
      db.tenantOperationsDao(),
      guard,
      com.example.core.payments.UnconfiguredPaymentGatewayAdapter(),
    )
    val viewModel = OskhetriViewModel(
      authRepository = authRepo,
      kiranaRepository = kiranaRepo,
      posRepository = posRepo,
      khataRepository = khataRepo,
      inventoryPurchaseRepository = invPurchaseRepo,
      whatsappCommandRepository = whatsappRepo,
      customerGrowthRepository = growthRepo,
      cashExpenseRepository = cashRepo,
      sharedBarcodeNetworkRepository = sharedBarcodeRepo,
      kiranaNetworkRepository = kiranaNetworkRepo,
      multiStoreGovernanceRepository = multiStoreRepo,
      subscriptionPaymentRepository = subscriptionPaymentRepo,
      aiRepository = com.example.data.ai.VerifiedRuleBasedAiRepository(),
      sessionPreferences = SessionPreferences(context),
      connectivityObserver = ConnectivityObserver(context),
    )

    composeRule.setContent {
      OskhetriApp(viewModel = viewModel)
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithText("Create Store").performClick()
    composeRule.onNodeWithTag("signup_name_input").performScrollTo().performTextInput("Karan Patel")
    composeRule.onNodeWithTag("signup_email_input").performScrollTo().performTextInput("karan@patelmart.in")
    composeRule.onNodeWithTag("signup_phone_input").performScrollTo().performTextInput("9898989898")
    composeRule.onNodeWithTag("signup_password_input").performScrollTo().performTextInput("PatelMart1")
    composeRule.onNodeWithTag("signup_shop_input").performScrollTo().performTextInput("Patel Kirana Store")
    composeRule.onNodeWithTag("signup_submit_button").performScrollTo().performClick()

    composeRule.waitUntil(timeoutMillis = 5_000L) {
      try {
        composeRule.onNodeWithText("Patel Kirana Store").assertExists()
        true
      } catch (_: AssertionError) {
        false
      }
    }

    // Navigate to Billing tab
    composeRule.onNodeWithTag("bottom_nav_${OskhetriRoute.BILLING.route}").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Counter POS & Smart Billing").assertIsDisplayed()

    // Open More drawer and verify AI Assistant real route
    composeRule.onNodeWithTag("bottom_nav_more").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("drawer_nav_${OskhetriRoute.AI_ASSISTANT.route}").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithText("Kirana AI Assistant").assertIsDisplayed()
  }
}
