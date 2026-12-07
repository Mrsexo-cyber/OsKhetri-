package com.example

import com.example.core.security.AuthorizationException
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.security.TotpAuthenticator
import com.example.data.local.AuditEventEntity
import com.example.data.local.AuthDao
import com.example.data.local.CustomerEntity
import com.example.data.local.PermissionEntity
import com.example.data.local.ProductEntity
import com.example.data.local.RbacShopDao
import com.example.data.local.RoleCode
import com.example.data.local.RoleEntity
import com.example.data.local.RolePermissionCrossRef
import com.example.data.local.SessionEntity
import com.example.data.local.ShopEntity
import com.example.data.local.ShopMembershipEntity
import com.example.data.local.ShopMembershipView
import com.example.data.local.SubscriptionPlan
import com.example.data.local.SubscriptionRecordEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import com.example.data.local.UserEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.KiranaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Deterministic JVM integration tests exercising AuthRepository, TenantAuthorizationGuard,
 * KiranaRepository, RBAC, tenant isolation, offline sync queue, and backup JSON export.
 */
class RepositoryIntegrationTest {

  private lateinit var authDao: InMemoryAuthDao
  private lateinit var rbacDao: InMemoryRbacShopDao
  private lateinit var tenantDao: InMemoryTenantOperationsDao
  private lateinit var authRepo: AuthRepository
  private lateinit var kiranaRepo: KiranaRepository

  @Before
  fun setUp() {
    authDao = InMemoryAuthDao()
    tenantDao = InMemoryTenantOperationsDao()
    rbacDao = InMemoryRbacShopDao(authDao)
    val guard = TenantAuthorizationGuard(rbacDao, tenantDao)
    authRepo = AuthRepository(authDao, rbacDao, tenantDao)
    kiranaRepo = KiranaRepository(authDao, rbacDao, tenantDao, guard)
  }

  @Test
  fun `signup login verification 2fa password reset and session revocation work end to end`() = runTest {
    val signup = authRepo.signup(
      fullName = "Ramesh Gupta",
      email = "ramesh@guptakirana.in",
      phone = "9876543210",
      password = "KiranaPass1",
      shopName = "Gupta Super Mart",
      city = "Jaipur",
      state = "Rajasthan",
    ) as AuthResult.Authenticated

    val shopId = signup.session.activeShopId!!
    assertNotNull(authRepo.restoreSession(signup.rawSessionToken))

    // Email verification
    val code = signup.user.emailVerificationToken!!
    val verified = authRepo.verifyEmail(signup.user.id, code).getOrThrow()
    assertTrue(verified.emailVerified)

    // Enable optional TOTP 2FA
    val challenge = authRepo.beginTwoFactorSetup()
    val totpCode = TotpAuthenticator.currentCode(challenge.secret)
    authRepo.confirmTwoFactorEnable(signup.user.id, challenge, totpCode).getOrThrow()

    // Login without 2FA prompts TwoFactorRequired
    val secondLoginChallenge = authRepo.login("ramesh@guptakirana.in", "KiranaPass1")
    assertTrue(secondLoginChallenge is AuthResult.TwoFactorRequired)

    // Login with valid 2FA creates a second session
    val secondLogin = authRepo.login(
      "ramesh@guptakirana.in",
      "KiranaPass1",
      twoFactorCode = TotpAuthenticator.currentCode(challenge.secret),
      deviceLabel = "Desktop Counter",
    ) as AuthResult.Authenticated

    // Revoke other sessions keeps current and revokes original
    authRepo.revokeOtherSessions(signup.user.id, secondLogin.session.id).getOrThrow()
    assertNull(authRepo.restoreSession(signup.rawSessionToken))
    assertNotNull(authRepo.restoreSession(secondLogin.rawSessionToken))

    // Forgot + reset password revokes all active sessions
    val resetToken = authRepo.requestPasswordReset("ramesh@guptakirana.in").getOrThrow()
    authRepo.resetPassword(resetToken, "UpdatedPass9").getOrThrow()
    assertNull(authRepo.restoreSession(secondLogin.rawSessionToken))

    val postResetLogin = authRepo.login(
      "ramesh@guptakirana.in",
      "UpdatedPass9",
      twoFactorCode = TotpAuthenticator.currentCode(challenge.secret),
    ) as AuthResult.Authenticated
    assertEquals(shopId, postResetLogin.session.activeShopId)
  }

  @Test
  fun `owner manager cashier rbac and strict tenant isolation are enforced`() = runTest {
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

    // Invite Manager and Cashier
    kiranaRepo.inviteStaffMember(
      actorUserId = owner.user.id,
      shopId = shopId,
      fullName = "Manager Meera",
      email = "meera@kirana.in",
      phone = "9822222221",
      tempPassword = "Manager123",
      roleCode = RoleCode.MANAGER,
    ).getOrThrow()

    kiranaRepo.inviteStaffMember(
      actorUserId = owner.user.id,
      shopId = shopId,
      fullName = "Cashier Raju",
      email = "raju@kirana.in",
      phone = "9822222222",
      tempPassword = "Cashier123",
      roleCode = RoleCode.CASHIER,
    ).getOrThrow()

    val manager = authDao.findUserByEmail("meera@kirana.in")!!
    val cashier = authDao.findUserByEmail("raju@kirana.in")!!

    // Manager can add products
    assertTrue(
      kiranaRepo.upsertProduct(
        actorUserId = manager.id,
        shopId = shopId,
        sku = "ATTA-5KG",
        barcode = "8901111111111",
        name = "Whole Wheat Atta 5kg",
        category = "Staples",
        unit = "bag",
        mrpPaise = 24000L,
        sellingPricePaise = 22500L,
        gstBps = 0,
        stockQty = 15.0,
        reorderLevel = 3.0,
      ).isSuccess,
    )

    // Cashier can create billing & khata entries
    val customer = kiranaRepo.upsertCustomer(
      actorUserId = cashier.id,
      shopId = shopId,
      name = "Suresh Verma",
      phone = "9870001112",
      creditLimitPaise = 300_000L,
      whatsappOptIn = true,
    ).getOrThrow()

    kiranaRepo.recordTransaction(
      actorUserId = cashier.id,
      shopId = shopId,
      txType = TransactionType.KHATA_CREDIT,
      paymentMode = "KHATA",
      amountPaise = 50_000L,
      customerId = customer.id,
      notes = "Weekly groceries",
    ).getOrThrow()
    assertEquals(50_000L, tenantDao.findCustomer(shopId, customer.id)!!.khataBalancePaise)

    // Cashier CANNOT invite staff or change subscription
    val cashierDenied = kiranaRepo.updateSubscriptionPlan(cashier.id, shopId, SubscriptionPlan.KIRANA_PRO)
    assertTrue(cashierDenied.isFailure)
    assertTrue(cashierDenied.exceptionOrNull() is AuthorizationException)

    // Cross-tenant isolation blocks second shop owner
    val owner2 = authRepo.signup(
      fullName = "Owner Two",
      email = "owner2@kirana.in",
      phone = "9844444444",
      password = "Password1",
      shopName = "B2 Kirana",
      city = "Surat",
      state = "Gujarat",
    ) as AuthResult.Authenticated

    val crossTenantDenied = kiranaRepo.buildTenantBackupJson(owner2.user.id, shopId)
    assertTrue(crossTenantDenied.isFailure)
    assertTrue(crossTenantDenied.exceptionOrNull() is AuthorizationException)
  }

  @Test
  fun `offline sync queue and backup json export behave deterministically`() = runTest {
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

    val offlineSummary = kiranaRepo.processSyncQueue(owner.user.id, shopId, isOnline = false).getOrThrow()
    assertEquals(1, offlineSummary.remainingPendingCount)
    assertEquals(0, offlineSummary.syncedCount)

    val onlineSummary = kiranaRepo.processSyncQueue(owner.user.id, shopId, isOnline = true).getOrThrow()
    assertEquals(1, onlineSummary.syncedCount)
    assertEquals(0, onlineSummary.remainingPendingCount)
    assertTrue(kiranaRepo.observeSyncQueue(shopId).first().all { it.status == SyncStatus.SYNCED.name })

    val backupJson = kiranaRepo.buildTenantBackupJson(owner.user.id, shopId).getOrThrow()
    assertTrue(backupJson.contains("OSKHETRI_BACKUP_V1"))
    assertTrue(backupJson.contains("Offline Mart"))
    assertTrue(backupJson.contains("Toor Dal 1kg"))
  }
}

private class InMemoryAuthDao : AuthDao {
  val users = MutableStateFlow<Map<String, UserEntity>>(emptyMap())
  private val sessions = MutableStateFlow<Map<String, SessionEntity>>(emptyMap())

  override suspend fun insertUser(user: UserEntity) {
    users.value = users.value + (user.id to user)
  }

  override suspend fun updateUser(user: UserEntity) {
    users.value = users.value + (user.id to user)
  }

  override suspend fun findUserByEmail(email: String): UserEntity? =
    users.value.values.firstOrNull { it.email.equals(email, ignoreCase = true) }

  override suspend fun findUserById(userId: String): UserEntity? = users.value[userId]

  override fun observeUser(userId: String): Flow<UserEntity?> = users.map { it[userId] }

  override suspend fun findUserByResetToken(token: String): UserEntity? =
    users.value.values.firstOrNull { it.resetToken == token }

  override suspend fun countUsers(): Int = users.value.size

  override suspend fun insertSession(session: SessionEntity) {
    sessions.value = sessions.value + (session.id to session)
  }

  override suspend fun updateSession(session: SessionEntity) {
    sessions.value = sessions.value + (session.id to session)
  }

  override suspend fun findSessionByTokenHash(tokenHash: String): SessionEntity? =
    sessions.value.values.firstOrNull { it.tokenHash == tokenHash }

  override suspend fun findSessionById(sessionId: String): SessionEntity? = sessions.value[sessionId]

  override fun observeUserSessions(userId: String): Flow<List<SessionEntity>> =
    sessions.map { map -> map.values.filter { it.userId == userId }.sortedByDescending { it.lastActiveAt } }

  override suspend fun updateActiveShop(sessionId: String, shopId: String, now: Long) {
    sessions.value[sessionId]?.let { sess ->
      sessions.value = sessions.value + (sessionId to sess.copy(activeShopId = shopId, lastActiveAt = now))
    }
  }

  override suspend fun revokeSession(sessionId: String, now: Long) {
    sessions.value[sessionId]?.let { sess ->
      sessions.value = sessions.value + (sessionId to sess.copy(isRevoked = true, revokedAt = now))
    }
  }

  override suspend fun revokeOtherSessions(userId: String, keepSessionId: String, now: Long) {
    sessions.value = sessions.value.mapValues { (id, sess) ->
      if (sess.userId == userId && id != keepSessionId && !sess.isRevoked) {
        sess.copy(isRevoked = true, revokedAt = now)
      } else sess
    }
  }

  override suspend fun revokeAllUserSessions(userId: String, now: Long) {
    sessions.value = sessions.value.mapValues { (_, sess) ->
      if (sess.userId == userId && !sess.isRevoked) sess.copy(isRevoked = true, revokedAt = now) else sess
    }
  }

  override suspend fun updateUserPreferredLanguage(userId: String, languageCode: String, now: Long) {
    users.value[userId]?.let { u ->
      users.value = users.value + (userId to u.copy(preferredLanguage = languageCode, updatedAt = now))
    }
  }
}

private class InMemoryRbacShopDao(
  private val authDao: InMemoryAuthDao,
) : RbacShopDao {
  private val roles = MutableStateFlow<Map<String, RoleEntity>>(emptyMap())
  private val permissions = MutableStateFlow<Map<String, PermissionEntity>>(emptyMap())
  private val rolePerms = mutableSetOf<RolePermissionCrossRef>()
  private val shops = MutableStateFlow<Map<String, ShopEntity>>(emptyMap())
  private val memberships = MutableStateFlow<Map<String, ShopMembershipEntity>>(emptyMap())
  private val subscriptions = MutableStateFlow<Map<String, SubscriptionRecordEntity>>(emptyMap())

  override suspend fun insertRoles(roles: List<RoleEntity>) {
    this.roles.value = this.roles.value + roles.associateBy { it.id }
  }

  override suspend fun insertPermissions(permissions: List<PermissionEntity>) {
    this.permissions.value = this.permissions.value + permissions.associateBy { it.id }
  }

  override suspend fun insertRolePermissions(crossRefs: List<RolePermissionCrossRef>) {
    rolePerms.addAll(crossRefs)
  }

  override suspend fun getAllRoles(): List<RoleEntity> = roles.value.values.toList()

  override suspend fun findRoleByCode(code: String): RoleEntity? =
    roles.value.values.firstOrNull { it.code == code }

  override suspend fun getPermissionKeysForRole(roleId: String): List<String> {
    val permIds = rolePerms.filter { it.roleId == roleId }.map { it.permissionId }.toSet()
    return permissions.value.values.filter { it.id in permIds }.map { it.permKey }
  }

  override suspend fun insertShop(shop: ShopEntity) {
    shops.value = shops.value + (shop.id to shop)
  }

  override suspend fun updateShop(shop: ShopEntity) {
    shops.value = shops.value + (shop.id to shop)
  }

  override suspend fun findShopById(shopId: String): ShopEntity? = shops.value[shopId]

  override suspend fun insertMembership(membership: ShopMembershipEntity) {
    memberships.value = memberships.value + (membership.id to membership)
  }

  override suspend fun updateMembership(membership: ShopMembershipEntity) {
    memberships.value = memberships.value + (membership.id to membership)
  }

  override suspend fun findActiveMembership(shopId: String, userId: String): ShopMembershipEntity? =
    memberships.value.values.firstOrNull { it.shopId == shopId && it.userId == userId && it.isActive }

  override fun observeMembershipsForUser(userId: String): Flow<List<ShopMembershipView>> =
    memberships.map { map ->
      map.values.filter { it.userId == userId && it.isActive }.mapNotNull { toView(it) }
    }

  override fun observeStaffForShop(shopId: String): Flow<List<ShopMembershipView>> =
    memberships.map { map ->
      map.values.filter { it.shopId == shopId }.mapNotNull { toView(it) }
    }

  override suspend fun insertSubscription(subscription: SubscriptionRecordEntity) {
    subscriptions.value = subscriptions.value + (subscription.shopId to subscription)
  }

  override fun observeSubscription(shopId: String): Flow<SubscriptionRecordEntity?> =
    subscriptions.map { it[shopId] }

  override suspend fun getSubscription(shopId: String): SubscriptionRecordEntity? =
    subscriptions.value[shopId]

  private fun toView(m: ShopMembershipEntity): ShopMembershipView? {
    val shop = shops.value[m.shopId] ?: return null
    val user = authDao.users.value[m.userId] ?: return null
    val role = roles.value[m.roleId] ?: return null
    return ShopMembershipView(
      membershipId = m.id,
      shopId = shop.id,
      shopName = shop.name,
      shopCode = shop.shopCode,
      city = shop.city,
      state = shop.state,
      userId = user.id,
      userName = user.fullName,
      userEmail = user.email,
      roleCode = role.code,
      roleName = role.name,
      isActive = m.isActive,
      userPreferredLanguage = user.preferredLanguage,
    )
  }
}

private class InMemoryTenantOperationsDao : TenantOperationsDao {
  private val products = MutableStateFlow<Map<String, ProductEntity>>(emptyMap())
  private val customers = MutableStateFlow<Map<String, CustomerEntity>>(emptyMap())
  private val transactions = MutableStateFlow<Map<String, TransactionEntity>>(emptyMap())
  private val audits = MutableStateFlow<List<AuditEventEntity>>(emptyList())
  private val queue = MutableStateFlow<Map<String, SyncQueueEntity>>(emptyMap())

  override fun observeProducts(shopId: String): Flow<List<ProductEntity>> =
    products.map { map -> map.values.filter { it.shopId == shopId }.sortedByDescending { it.updatedAt } }

  override suspend fun getProductsSnapshot(shopId: String): List<ProductEntity> =
    products.value.values.filter { it.shopId == shopId }

  override suspend fun upsertProduct(product: ProductEntity) {
    products.value = products.value + (product.id to product)
  }

  override suspend fun deleteProduct(shopId: String, productId: String) {
    if (products.value[productId]?.shopId == shopId) {
      products.value = products.value - productId
    }
  }

  override fun observeCustomers(shopId: String): Flow<List<CustomerEntity>> =
    customers.map { map -> map.values.filter { it.shopId == shopId }.sortedByDescending { it.updatedAt } }

  override suspend fun getCustomersSnapshot(shopId: String): List<CustomerEntity> =
    customers.value.values.filter { it.shopId == shopId }

  override suspend fun upsertCustomer(customer: CustomerEntity) {
    customers.value = customers.value + (customer.id to customer)
  }

  override suspend fun findCustomer(shopId: String, customerId: String): CustomerEntity? =
    customers.value[customerId]?.takeIf { it.shopId == shopId }

  override fun observeTransactions(shopId: String): Flow<List<TransactionEntity>> =
    transactions.map { map -> map.values.filter { it.shopId == shopId }.sortedByDescending { it.createdAt } }

  override suspend fun getTransactionsSnapshot(shopId: String): List<TransactionEntity> =
    transactions.value.values.filter { it.shopId == shopId }

  override suspend fun insertTransaction(tx: TransactionEntity) {
    transactions.value = transactions.value + (tx.id to tx)
  }

  override suspend fun updateTransactionSyncStatus(shopId: String, txId: String, status: String) {
    transactions.value[txId]?.takeIf { it.shopId == shopId }?.let {
      transactions.value = transactions.value + (txId to it.copy(syncStatus = status))
    }
  }

  override suspend fun insertAuditEvent(event: AuditEventEntity) {
    audits.value = listOf(event) + audits.value
  }

  override fun observeAuditEvents(shopId: String): Flow<List<AuditEventEntity>> =
    audits.map { list -> list.filter { it.shopId == shopId || it.shopId == null } }

  override suspend fun getAuditEventsSnapshot(shopId: String): List<AuditEventEntity> =
    audits.value.filter { it.shopId == shopId }

  override suspend fun enqueueSyncItem(item: SyncQueueEntity) {
    queue.value = queue.value + (item.id to item)
  }

  override fun observeSyncQueue(shopId: String): Flow<List<SyncQueueEntity>> =
    queue.map { map -> map.values.filter { it.shopId == shopId }.sortedByDescending { it.createdAt } }

  override suspend fun getPendingSyncItems(shopId: String): List<SyncQueueEntity> =
    queue.value.values.filter {
      it.shopId == shopId && (it.status == SyncStatus.PENDING.name || it.status == SyncStatus.FAILED.name)
    }

  override suspend fun updateSyncItemState(
    shopId: String,
    id: String,
    status: String,
    retryCount: Int,
    lastError: String?,
    updatedAt: Long,
  ) {
    queue.value[id]?.takeIf { it.shopId == shopId }?.let {
      queue.value = queue.value + (id to it.copy(status = status, retryCount = retryCount, lastError = lastError, updatedAt = updatedAt))
    }
  }
}
