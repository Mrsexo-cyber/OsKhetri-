package com.example.data.repository

import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.security.Validators
import com.example.core.serialization.JsonCodec
import com.example.data.local.AuditEventEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.KhataEntryType
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.PermissionKey
import com.example.data.local.PosKhataDao
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import kotlinx.coroutines.flow.Flow

data class KhataReconciliationReport(
  val customerId: String,
  val customerName: String,
  val ledgerCalculatedPaise: Long,
  val storedBalancePaise: Long,
  val isReconciled: Boolean,
  val totalCreditsPaise: Long,
  val totalPaymentsPaise: Long,
  val entryCount: Int,
)

class KhataRepository(
  private val tenantDao: TenantOperationsDao,
  private val posKhataDao: PosKhataDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeKhataEntries(shopId: String): Flow<List<KhataLedgerEntryEntity>> =
    posKhataDao.observeKhataEntries(shopId)

  suspend fun getCustomerLedger(shopId: String, customerId: String): List<KhataLedgerEntryEntity> =
    posKhataDao.getCustomerLedger(shopId, customerId)

  suspend fun upsertCustomerAccount(
    actorUserId: String,
    shopId: String,
    name: String,
    phone: String,
    openingBalancePaise: Long,
    creditLimitPaise: Long,
    dueDateMillis: Long?,
    whatsappOptIn: Boolean,
    notes: String = "",
    existingId: String? = null,
    preferredReceiptLanguage: String = "en",
  ): Result<CustomerEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    val cleanName = name.trim()
    val cleanPhone = phone.filter { it.isDigit() }.takeLast(10)
    require(cleanName.length >= 2) { "Customer name must be at least 2 characters." }
    Validators.validateIndianPhone(cleanPhone)?.let { throw IllegalArgumentException(it) }
    require(openingBalancePaise >= 0L) { "Opening balance cannot be negative." }
    require(creditLimitPaise >= 0L) { "Credit limit cannot be negative." }

    val now = System.currentTimeMillis()
    val existing = existingId?.let { tenantDao.findCustomer(shopId, it) }
    val customerId = existing?.id ?: IdGenerator.newUuid()

    val initialBalance = existing?.khataBalancePaise ?: openingBalancePaise
    val customer = CustomerEntity(
      id = customerId,
      shopId = shopId,
      name = cleanName,
      phone = cleanPhone,
      openingBalancePaise = existing?.openingBalancePaise ?: openingBalancePaise,
      khataBalancePaise = initialBalance,
      creditLimitPaise = creditLimitPaise,
      dueDateMillis = dueDateMillis,
      notes = notes.trim(),
      whatsappOptIn = whatsappOptIn,
      preferredReceiptLanguage = preferredReceiptLanguage.ifBlank { existing?.preferredReceiptLanguage ?: "en" },
      syncStatus = SyncStatus.PENDING.name,
      createdAt = existing?.createdAt ?: now,
      updatedAt = now,
    )
    tenantDao.upsertCustomer(customer)

    // Record Opening Balance into itemized ledger so balance reconciles 100%
    if (existing == null && openingBalancePaise > 0L) {
      val idempKey = "opening_${customerId}_$now"
      posKhataDao.insertKhataEntry(
        KhataLedgerEntryEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          customerId = customerId,
          entryType = KhataEntryType.OPENING_BALANCE.name,
          itemsSummary = "Opening carry-forward balance",
          amountPaise = openingBalancePaise,
          balanceAfterPaise = openingBalancePaise,
          paymentMode = "OPENING",
          dueDateMillis = dueDateMillis,
          idempotencyKey = idempKey,
          notes = notes.trim().ifEmpty { "Opening balance set on account creation" },
          actorUserId = actorUserId,
          createdAt = now,
        ),
      )
      tenantDao.insertTransaction(
        TransactionEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          actorUserId = actorUserId,
          customerId = customerId,
          referenceNumber = IdGenerator.newReferenceNumber("OPN"),
          idempotencyKey = "${idempKey}_tx",
          txType = TransactionType.KHATA_CREDIT.name,
          paymentMode = "OPENING",
          amountPaise = openingBalancePaise,
          notes = "Opening balance for $cleanName",
          syncStatus = SyncStatus.PENDING.name,
          createdAt = now,
        ),
      )
    }

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = if (existing == null) "KHATA_CUSTOMER_CREATED" else "KHATA_CUSTOMER_UPDATED",
        entityType = "customer",
        entityId = customerId,
        summary = "Saved customer $cleanName (Balance ₹${initialBalance / 100.0})",
        createdAt = now,
      ),
    )
    customer
  }

  suspend fun recordKhataEntry(
    actorUserId: String,
    shopId: String,
    customerId: String,
    entryType: KhataEntryType,
    amountPaise: Long,
    paymentMode: String = "CASH",
    itemsSummary: String = "",
    dueDateMillis: Long? = null,
    notes: String = "",
    idempotencyKey: String = IdGenerator.newUuid(),
    enforceCreditLimit: Boolean = false,
  ): Result<KhataLedgerEntryEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.KHATA_WRITE)
    require(amountPaise > 0L) { "Amount must be greater than ₹0." }

    posKhataDao.findKhataByIdempotencyKey(shopId, idempotencyKey)?.let { existing ->
      return@runCatching existing
    }

    val customer = tenantDao.findCustomer(shopId, customerId)
      ?: throw IllegalArgumentException("Customer account not found.")

    val nextBalance = if (entryType.increasesDue) {
      val tentative = customer.khataBalancePaise + amountPaise
      if (enforceCreditLimit && customer.creditLimitPaise > 0L && tentative > customer.creditLimitPaise) {
        throw IllegalArgumentException(
          "Credit limit of ₹${customer.creditLimitPaise / 100.0} exceeded for ${customer.name}.",
        )
      }
      tentative
    } else {
      (customer.khataBalancePaise - amountPaise).coerceAtLeast(0L)
    }

    val now = System.currentTimeMillis()
    val updatedDueDate = if (entryType == KhataEntryType.PAYMENT && nextBalance == 0L) {
      null
    } else {
      dueDateMillis ?: customer.dueDateMillis
    }

    tenantDao.upsertCustomer(
      customer.copy(
        khataBalancePaise = nextBalance,
        dueDateMillis = updatedDueDate,
        syncStatus = SyncStatus.PENDING.name,
        updatedAt = now,
      ),
    )

    val ref = IdGenerator.newReferenceNumber(if (entryType.increasesDue) "KHC" else "KHP")
    val ledgerEntry = KhataLedgerEntryEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      customerId = customer.id,
      entryType = entryType.name,
      billNumber = ref,
      itemsSummary = itemsSummary.trim().ifEmpty {
        if (entryType.increasesDue) "Manual Udhaar entry" else "Settlement via $paymentMode"
      },
      amountPaise = amountPaise,
      balanceAfterPaise = nextBalance,
      paymentMode = paymentMode,
      dueDateMillis = updatedDueDate,
      idempotencyKey = idempotencyKey,
      notes = notes.trim(),
      actorUserId = actorUserId,
      createdAt = now,
    )
    posKhataDao.insertKhataEntry(ledgerEntry)

    tenantDao.insertTransaction(
      TransactionEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        customerId = customer.id,
        referenceNumber = ref,
        idempotencyKey = "${idempotencyKey}_tx",
        txType = if (entryType.increasesDue) TransactionType.KHATA_CREDIT.name else TransactionType.KHATA_PAYMENT.name,
        paymentMode = paymentMode,
        amountPaise = amountPaise,
        notes = itemsSummary.ifBlank { notes }.take(180),
        syncStatus = SyncStatus.PENDING.name,
        createdAt = now,
      ),
    )

    tenantDao.enqueueSyncItem(
      SyncQueueEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        entityType = "khata_entry",
        entityId = ledgerEntry.id,
        operation = "CREATE",
        idempotencyKey = idempotencyKey,
        payloadJson = JsonCodec.encode(
          mapOf(
            "customerId" to customer.id,
            "entryType" to entryType.name,
            "amountPaise" to amountPaise,
            "balanceAfterPaise" to nextBalance,
          ),
        ),
        status = SyncStatus.PENDING.name,
        createdAt = now,
        updatedAt = now,
      ),
    )

    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = if (entryType.increasesDue) "KHATA_CREDIT_RECORDED" else "KHATA_SETTLEMENT_RECORDED",
        entityType = "customer",
        entityId = customer.id,
        summary = "${entryType.label} ₹${amountPaise / 100.0} for ${customer.name}; balance ₹${nextBalance / 100.0}",
        createdAt = now,
      ),
    )

    ledgerEntry
  }

  suspend fun verifyCustomerReconciliation(shopId: String, customerId: String): KhataReconciliationReport {
    val customer = tenantDao.findCustomer(shopId, customerId)
      ?: throw IllegalArgumentException("Customer not found.")
    val ledger = posKhataDao.getCustomerLedger(shopId, customerId)

    var running = 0L
    var credits = 0L
    var payments = 0L
    for (entry in ledger) {
      when (entry.entryType) {
        KhataEntryType.OPENING_BALANCE.name, KhataEntryType.CREDIT.name -> {
          credits += entry.amountPaise
          running += entry.amountPaise
        }
        KhataEntryType.PAYMENT.name, KhataEntryType.RETURN_ADJUSTMENT.name -> {
          payments += entry.amountPaise
          running = (running - entry.amountPaise).coerceAtLeast(0L)
        }
      }
    }

    return KhataReconciliationReport(
      customerId = customer.id,
      customerName = customer.name,
      ledgerCalculatedPaise = running,
      storedBalancePaise = customer.khataBalancePaise,
      isReconciled = running == customer.khataBalancePaise,
      totalCreditsPaise = credits,
      totalPaymentsPaise = payments,
      entryCount = ledger.size,
    )
  }

  fun isOverdue(customer: CustomerEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
    val due = customer.dueDateMillis ?: return false
    return customer.khataBalancePaise > 0L && due < nowMillis
  }
}
