package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "users",
  indices = [
    Index(value = ["email"], unique = true),
    Index(value = ["phone"]),
  ],
)
data class UserEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "full_name") val fullName: String,
  val email: String,
  val phone: String,
  @ColumnInfo(name = "password_hash") val passwordHash: String,
  @ColumnInfo(name = "password_salt") val passwordSalt: String,
  @ColumnInfo(name = "email_verified") val emailVerified: Boolean = false,
  @ColumnInfo(name = "email_verification_token") val emailVerificationToken: String? = null,
  @ColumnInfo(name = "reset_token") val resetToken: String? = null,
  @ColumnInfo(name = "reset_token_expires_at") val resetTokenExpiresAt: Long? = null,
  @ColumnInfo(name = "two_factor_enabled") val twoFactorEnabled: Boolean = false,
  @ColumnInfo(name = "totp_secret") val totpSecret: String? = null,
  @ColumnInfo(name = "recovery_codes_csv") val recoveryCodesCsv: String? = null,
  @ColumnInfo(name = "preferred_language") val preferredLanguage: String = "en",
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "sessions",
  foreignKeys = [
    ForeignKey(
      entity = UserEntity::class,
      parentColumns = ["id"],
      childColumns = ["user_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["user_id"]),
    Index(value = ["token_hash"], unique = true),
  ],
)
data class SessionEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "user_id") val userId: String,
  @ColumnInfo(name = "active_shop_id") val activeShopId: String?,
  @ColumnInfo(name = "token_hash") val tokenHash: String,
  @ColumnInfo(name = "device_label") val deviceLabel: String,
  @ColumnInfo(name = "ip_or_node") val ipOrNode: String,
  @ColumnInfo(name = "is_revoked") val isRevoked: Boolean = false,
  @ColumnInfo(name = "revoked_at") val revokedAt: Long? = null,
  @ColumnInfo(name = "expires_at") val expiresAt: Long,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "last_active_at") val lastActiveAt: Long,
)

@Entity(
  tableName = "shops",
  foreignKeys = [
    ForeignKey(
      entity = UserEntity::class,
      parentColumns = ["id"],
      childColumns = ["owner_user_id"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["owner_user_id"]),
    Index(value = ["shop_code"], unique = true),
  ],
)
data class ShopEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "owner_user_id") val ownerUserId: String,
  @ColumnInfo(name = "shop_code") val shopCode: String,
  val name: String,
  val city: String,
  val state: String,
  val gstin: String = "",
  @ColumnInfo(name = "upi_id") val upiId: String = "",
  @ColumnInfo(name = "network_discoverable") val networkDiscoverable: Boolean = false,
  @ColumnInfo(name = "share_stock_availability") val shareStockAvailability: Boolean = false,
  @ColumnInfo(name = "service_radius_km") val serviceRadiusKm: Int = 5,
  @ColumnInfo(name = "delivery_available") val deliveryAvailable: Boolean = false,
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.LOCAL_ONLY.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "roles")
data class RoleEntity(
  @PrimaryKey val id: String,
  val code: String,
  val name: String,
  val description: String,
)

@Entity(
  tableName = "permissions",
  indices = [Index(value = ["perm_key"], unique = true)],
)
data class PermissionEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "perm_key") val permKey: String,
  val description: String,
)

@Entity(
  tableName = "role_permissions",
  primaryKeys = ["role_id", "permission_id"],
  foreignKeys = [
    ForeignKey(
      entity = RoleEntity::class,
      parentColumns = ["id"],
      childColumns = ["role_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = PermissionEntity::class,
      parentColumns = ["id"],
      childColumns = ["permission_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["permission_id"])],
)
data class RolePermissionCrossRef(
  @ColumnInfo(name = "role_id") val roleId: String,
  @ColumnInfo(name = "permission_id") val permissionId: String,
)

@Entity(
  tableName = "shop_memberships",
  foreignKeys = [
    ForeignKey(
      entity = ShopEntity::class,
      parentColumns = ["id"],
      childColumns = ["shop_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = UserEntity::class,
      parentColumns = ["id"],
      childColumns = ["user_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = RoleEntity::class,
      parentColumns = ["id"],
      childColumns = ["role_id"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["shop_id", "user_id"], unique = true),
    Index(value = ["user_id"]),
    Index(value = ["role_id"]),
  ],
)
data class ShopMembershipEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "user_id") val userId: String,
  @ColumnInfo(name = "role_id") val roleId: String,
  @ColumnInfo(name = "is_active") val isActive: Boolean = true,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "products",
  foreignKeys = [
    ForeignKey(
      entity = ShopEntity::class,
      parentColumns = ["id"],
      childColumns = ["shop_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["shop_id", "sku"], unique = true),
    Index(value = ["barcode"]),
  ],
)
data class ProductEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val sku: String,
  val barcode: String = "",
  val name: String,
  val category: String,
  val brand: String = "",
  @ColumnInfo(name = "pack_size") val packSize: String = "",
  val unit: String = "pcs",
  @ColumnInfo(name = "purchase_cost_paise") val purchaseCostPaise: Long = 0L,
  @ColumnInfo(name = "mrp_paise") val mrpPaise: Long,
  @ColumnInfo(name = "selling_price_paise") val sellingPricePaise: Long,
  @ColumnInfo(name = "gst_bps") val gstBps: Int = 500,
  @ColumnInfo(name = "hsn_code") val hsnCode: String = "",
  @ColumnInfo(name = "is_tax_inclusive") val isTaxInclusive: Boolean = true,
  @ColumnInfo(name = "image_uri") val imageUri: String = "",
  @ColumnInfo(name = "is_quick_shortcut") val isQuickShortcut: Boolean = false,
  @ColumnInfo(name = "stock_qty") val stockQty: Double = 0.0,
  @ColumnInfo(name = "reorder_level") val reorderLevel: Double = 5.0,
  @ColumnInfo(name = "sold_units_milli") val soldUnitsMilli: Long = 0L,
  @ColumnInfo(name = "last_sold_at") val lastSoldAt: Long? = null,
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "customers",
  foreignKeys = [
    ForeignKey(
      entity = ShopEntity::class,
      parentColumns = ["id"],
      childColumns = ["shop_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["shop_id", "phone"], unique = true),
  ],
)
data class CustomerEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val name: String,
  val phone: String,
  @ColumnInfo(name = "opening_balance_paise") val openingBalancePaise: Long = 0L,
  @ColumnInfo(name = "khata_balance_paise") val khataBalancePaise: Long = 0L,
  @ColumnInfo(name = "credit_limit_paise") val creditLimitPaise: Long = 500_000L,
  @ColumnInfo(name = "due_date_millis") val dueDateMillis: Long? = null,
  val notes: String = "",
  @ColumnInfo(name = "whatsapp_opt_in") val whatsappOptIn: Boolean = true,
  @ColumnInfo(name = "preferred_receipt_language") val preferredReceiptLanguage: String = "en",
  @ColumnInfo(name = "loyalty_points") val loyaltyPoints: Int = 0,
  @ColumnInfo(name = "last_purchase_at") val lastPurchaseAt: Long? = null,
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "transactions",
  foreignKeys = [
    ForeignKey(
      entity = ShopEntity::class,
      parentColumns = ["id"],
      childColumns = ["shop_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = UserEntity::class,
      parentColumns = ["id"],
      childColumns = ["actor_user_id"],
      onDelete = ForeignKey.RESTRICT,
    ),
    ForeignKey(
      entity = CustomerEntity::class,
      parentColumns = ["id"],
      childColumns = ["customer_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["actor_user_id"]),
    Index(value = ["customer_id"]),
    Index(value = ["reference_number"], unique = true),
    Index(value = ["shop_id", "idempotency_key"], unique = true),
  ],
)
data class TransactionEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String,
  @ColumnInfo(name = "customer_id") val customerId: String? = null,
  @ColumnInfo(name = "reference_number") val referenceNumber: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String? = null,
  @ColumnInfo(name = "linked_bill_id") val linkedBillId: String? = null,
  @ColumnInfo(name = "tx_type") val txType: String,
  @ColumnInfo(name = "payment_mode") val paymentMode: String,
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  val notes: String = "",
  @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "audit_events",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["actor_user_id"]),
    Index(value = ["created_at"]),
  ],
)
data class AuditEventEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String?,
  @ColumnInfo(name = "actor_user_id") val actorUserId: String?,
  val action: String,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String?,
  val summary: String,
  @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(
  tableName = "subscription_records",
  foreignKeys = [
    ForeignKey(
      entity = ShopEntity::class,
      parentColumns = ["id"],
      childColumns = ["shop_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["shop_id"], unique = true)],
)
data class SubscriptionRecordEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  val plan: String,
  val status: String,
  @ColumnInfo(name = "billing_cycle") val billingCycle: String = "ANNUAL",
  @ColumnInfo(name = "amount_paise") val amountPaise: Long,
  @ColumnInfo(name = "trial_started_at") val trialStartedAt: Long = 0L,
  @ColumnInfo(name = "trial_ends_at") val trialEndsAt: Long = 0L,
  @ColumnInfo(name = "last_reminder_day") val lastReminderDay: Int = 0,
  @ColumnInfo(name = "activated_at") val activatedAt: Long? = null,
  @ColumnInfo(name = "auto_renew") val autoRenew: Boolean = false,
  @ColumnInfo(name = "read_only_since") val readOnlySince: Long? = null,
  @ColumnInfo(name = "current_period_end") val currentPeriodEnd: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(
  tableName = "sync_queue",
  indices = [
    Index(value = ["shop_id"]),
    Index(value = ["status"]),
    Index(value = ["idempotency_key"], unique = true),
  ],
)
data class SyncQueueEntity(
  @PrimaryKey val id: String,
  @ColumnInfo(name = "shop_id") val shopId: String,
  @ColumnInfo(name = "entity_type") val entityType: String,
  @ColumnInfo(name = "entity_id") val entityId: String,
  val operation: String,
  @ColumnInfo(name = "idempotency_key") val idempotencyKey: String,
  @ColumnInfo(name = "payload_json") val payloadJson: String,
  val status: String = SyncStatus.PENDING.name,
  @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
  @ColumnInfo(name = "local_version") val localVersion: Int = 1,
  @ColumnInfo(name = "remote_version") val remoteVersion: Int = 1,
  @ColumnInfo(name = "conflict_json") val conflictJson: String? = null,
  @ColumnInfo(name = "last_error") val lastError: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long,
  @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

data class ShopMembershipView(
  val membershipId: String,
  val shopId: String,
  val shopName: String,
  val shopCode: String,
  val city: String,
  val state: String,
  val userId: String,
  val userName: String,
  val userEmail: String,
  val roleCode: String,
  val roleName: String,
  val isActive: Boolean,
  val userPreferredLanguage: String = "en",
)
