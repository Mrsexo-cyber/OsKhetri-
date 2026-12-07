package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AuthDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUser(user: UserEntity)

  @Update
  suspend fun updateUser(user: UserEntity)

  @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
  suspend fun findUserByEmail(email: String): UserEntity?

  @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
  suspend fun findUserById(userId: String): UserEntity?

  @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
  fun observeUser(userId: String): Flow<UserEntity?>

  @Query("SELECT * FROM users WHERE reset_token = :token LIMIT 1")
  suspend fun findUserByResetToken(token: String): UserEntity?

  @Query("SELECT COUNT(*) FROM users")
  suspend fun countUsers(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSession(session: SessionEntity)

  @Update
  suspend fun updateSession(session: SessionEntity)

  @Query("SELECT * FROM sessions WHERE token_hash = :tokenHash LIMIT 1")
  suspend fun findSessionByTokenHash(tokenHash: String): SessionEntity?

  @Query("SELECT * FROM sessions WHERE id = :sessionId LIMIT 1")
  suspend fun findSessionById(sessionId: String): SessionEntity?

  @Query("SELECT * FROM sessions WHERE user_id = :userId ORDER BY last_active_at DESC")
  fun observeUserSessions(userId: String): Flow<List<SessionEntity>>

  @Query("UPDATE sessions SET active_shop_id = :shopId, last_active_at = :now WHERE id = :sessionId")
  suspend fun updateActiveShop(sessionId: String, shopId: String, now: Long)

  @Query("UPDATE sessions SET is_revoked = 1, revoked_at = :now WHERE id = :sessionId")
  suspend fun revokeSession(sessionId: String, now: Long)

  @Query("UPDATE sessions SET is_revoked = 1, revoked_at = :now WHERE user_id = :userId AND id != :keepSessionId AND is_revoked = 0")
  suspend fun revokeOtherSessions(userId: String, keepSessionId: String, now: Long)

  @Query("UPDATE sessions SET is_revoked = 1, revoked_at = :now WHERE user_id = :userId AND is_revoked = 0")
  suspend fun revokeAllUserSessions(userId: String, now: Long)

  @Query("UPDATE users SET preferred_language = :languageCode, updated_at = :now WHERE id = :userId")
  suspend fun updateUserPreferredLanguage(userId: String, languageCode: String, now: Long)
}

@Dao
interface RbacShopDao {
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertRoles(roles: List<RoleEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertPermissions(permissions: List<PermissionEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertRolePermissions(crossRefs: List<RolePermissionCrossRef>)

  @Query("SELECT * FROM roles ORDER BY name ASC")
  suspend fun getAllRoles(): List<RoleEntity>

  @Query("SELECT * FROM roles WHERE code = :code LIMIT 1")
  suspend fun findRoleByCode(code: String): RoleEntity?

  @Query(
    """
    SELECT p.perm_key FROM permissions p
    INNER JOIN role_permissions rp ON rp.permission_id = p.id
    WHERE rp.role_id = :roleId
    """,
  )
  suspend fun getPermissionKeysForRole(roleId: String): List<String>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertShop(shop: ShopEntity)

  @Update
  suspend fun updateShop(shop: ShopEntity)

  @Query("SELECT * FROM shops WHERE id = :shopId LIMIT 1")
  suspend fun findShopById(shopId: String): ShopEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertMembership(membership: ShopMembershipEntity)

  @Update
  suspend fun updateMembership(membership: ShopMembershipEntity)

  @Query("SELECT * FROM shop_memberships WHERE shop_id = :shopId AND user_id = :userId AND is_active = 1 LIMIT 1")
  suspend fun findActiveMembership(shopId: String, userId: String): ShopMembershipEntity?

  @Query(
    """
    SELECT m.id AS membershipId, s.id AS shopId, s.name AS shopName, s.shop_code AS shopCode,
           s.city AS city, s.state AS state, u.id AS userId, u.full_name AS userName,
           u.email AS userEmail, r.code AS roleCode, r.name AS roleName, m.is_active AS isActive,
           u.preferred_language AS userPreferredLanguage
    FROM shop_memberships m
    INNER JOIN shops s ON s.id = m.shop_id
    INNER JOIN users u ON u.id = m.user_id
    INNER JOIN roles r ON r.id = m.role_id
    WHERE m.user_id = :userId AND m.is_active = 1
    ORDER BY s.created_at ASC
    """,
  )
  fun observeMembershipsForUser(userId: String): Flow<List<ShopMembershipView>>

  @Query(
    """
    SELECT m.id AS membershipId, s.id AS shopId, s.name AS shopName, s.shop_code AS shopCode,
           s.city AS city, s.state AS state, u.id AS userId, u.full_name AS userName,
           u.email AS userEmail, r.code AS roleCode, r.name AS roleName, m.is_active AS isActive,
           u.preferred_language AS userPreferredLanguage
    FROM shop_memberships m
    INNER JOIN shops s ON s.id = m.shop_id
    INNER JOIN users u ON u.id = m.user_id
    INNER JOIN roles r ON r.id = m.role_id
    WHERE m.shop_id = :shopId
    ORDER BY m.created_at ASC
    """,
  )
  fun observeStaffForShop(shopId: String): Flow<List<ShopMembershipView>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSubscription(subscription: SubscriptionRecordEntity)

  @Query("SELECT * FROM subscription_records WHERE shop_id = :shopId LIMIT 1")
  fun observeSubscription(shopId: String): Flow<SubscriptionRecordEntity?>

  @Query("SELECT * FROM subscription_records WHERE shop_id = :shopId LIMIT 1")
  suspend fun getSubscription(shopId: String): SubscriptionRecordEntity?
}

@Dao
interface TenantOperationsDao {
  // Tenant-isolated Products
  @Query("SELECT * FROM products WHERE shop_id = :shopId ORDER BY updated_at DESC")
  fun observeProducts(shopId: String): Flow<List<ProductEntity>>

  @Query("SELECT * FROM products WHERE shop_id = :shopId ORDER BY updated_at DESC")
  suspend fun getProductsSnapshot(shopId: String): List<ProductEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProduct(product: ProductEntity)

  @Query("DELETE FROM products WHERE shop_id = :shopId AND id = :productId")
  suspend fun deleteProduct(shopId: String, productId: String)

  // Tenant-isolated Customers
  @Query("SELECT * FROM customers WHERE shop_id = :shopId ORDER BY updated_at DESC")
  fun observeCustomers(shopId: String): Flow<List<CustomerEntity>>

  @Query("SELECT * FROM customers WHERE shop_id = :shopId ORDER BY updated_at DESC")
  suspend fun getCustomersSnapshot(shopId: String): List<CustomerEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertCustomer(customer: CustomerEntity)

  @Query("SELECT * FROM customers WHERE shop_id = :shopId AND id = :customerId LIMIT 1")
  suspend fun findCustomer(shopId: String, customerId: String): CustomerEntity?

  // Tenant-isolated Transactions
  @Query("SELECT * FROM transactions WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeTransactions(shopId: String): Flow<List<TransactionEntity>>

  @Query("SELECT * FROM transactions WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getTransactionsSnapshot(shopId: String): List<TransactionEntity>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertTransaction(tx: TransactionEntity)

  @Query("UPDATE transactions SET sync_status = :status WHERE shop_id = :shopId AND id = :txId")
  suspend fun updateTransactionSyncStatus(shopId: String, txId: String, status: String)

  // Tenant-isolated Audit Events
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertAuditEvent(event: AuditEventEntity)

  @Query("SELECT * FROM audit_events WHERE shop_id = :shopId OR shop_id IS NULL ORDER BY created_at DESC LIMIT 100")
  fun observeAuditEvents(shopId: String): Flow<List<AuditEventEntity>>

  @Query("SELECT * FROM audit_events WHERE shop_id = :shopId ORDER BY created_at DESC")
  suspend fun getAuditEventsSnapshot(shopId: String): List<AuditEventEntity>

  // Tenant-isolated Offline Sync Queue
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueueSyncItem(item: SyncQueueEntity)

  @Query("SELECT * FROM sync_queue WHERE shop_id = :shopId ORDER BY created_at DESC")
  fun observeSyncQueue(shopId: String): Flow<List<SyncQueueEntity>>

  @Query("SELECT * FROM sync_queue WHERE shop_id = :shopId AND status IN ('PENDING', 'FAILED') ORDER BY created_at ASC")
  suspend fun getPendingSyncItems(shopId: String): List<SyncQueueEntity>

  @Query("UPDATE sync_queue SET status = :status, retry_count = :retryCount, last_error = :lastError, updated_at = :updatedAt WHERE id = :id AND shop_id = :shopId")
  suspend fun updateSyncItemState(
    shopId: String,
    id: String,
    status: String,
    retryCount: Int,
    lastError: String?,
    updatedAt: Long,
  )
}
