package com.example.data.repository

import com.example.core.security.IdGenerator
import com.example.core.security.TenantAuthorizationGuard
import com.example.core.serialization.JsonCodec
import com.example.data.local.AuditEventEntity
import com.example.data.local.CashDrawerSessionEntity
import com.example.data.local.CashLedgerEntryEntity
import com.example.data.local.CashMovementKind
import com.example.data.local.GrowthCommsCashDao
import com.example.data.local.KhataEntryType
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.PermissionKey
import com.example.data.local.SaleBillEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TenantOperationsDao
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DailyCashSummary(
  val businessDate: String,
  val openingCashPaise: Long,
  val cashSalesInPaise: Long,
  val cashKhataCollectionsPaise: Long,
  val cashReceivedManualPaise: Long,
  val cashPaidManualPaise: Long,
  val cashExpensesPaise: Long,
  val ownerWithdrawalsPaise: Long,
  val supplierCashPaidPaise: Long,
  val expectedClosingCashPaise: Long,
  val paymentMethodTotalsPaise: Map<String, Long>,
)

class CashExpenseRepository(
  private val growthDao: GrowthCommsCashDao,
  private val tenantDao: TenantOperationsDao,
  private val guard: TenantAuthorizationGuard,
) {
  fun observeDrawerSessions(shopId: String): Flow<List<CashDrawerSessionEntity>> =
    growthDao.observeCashDrawerSessions(shopId)

  fun observeCashLedgerEntries(shopId: String): Flow<List<CashLedgerEntryEntity>> =
    growthDao.observeCashLedgerEntries(shopId)

  fun todayBusinessDate(nowMillis: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))

  suspend fun openCashDrawer(
    actorUserId: String,
    shopId: String,
    openingCashPaise: Long,
    businessDate: String = todayBusinessDate(),
    notes: String = "",
  ): Result<CashDrawerSessionEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.EXPENSES_WRITE)
    require(openingCashPaise >= 0L) { "Opening cash cannot be negative." }
    val existing = growthDao.findCashDrawerByDate(shopId, businessDate)
    if (existing != null && existing.status == "CLOSED") {
      throw IllegalStateException("Cash drawer for $businessDate is already closed & reconciled.")
    }
    val now = System.currentTimeMillis()
    val session = existing?.copy(
      openingCashPaise = openingCashPaise,
      notes = notes.trim().ifBlank { existing.notes },
    ) ?: CashDrawerSessionEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      businessDate = businessDate,
      openingCashPaise = openingCashPaise,
      expectedClosingCashPaise = openingCashPaise,
      status = "OPEN",
      notes = notes.trim(),
      openedByUserId = actorUserId,
      openedAt = now,
    )
    growthDao.upsertCashDrawerSession(session)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = "CASH_DRAWER_OPENED",
        entityType = "cash_drawer",
        entityId = session.id,
        summary = "Opened cash drawer for $businessDate with ₹${openingCashPaise / 100.0}",
        createdAt = now,
      ),
    )
    session
  }

  suspend fun recordCashMovement(
    actorUserId: String,
    shopId: String,
    kind: CashMovementKind,
    category: String,
    paymentMode: String,
    amountPaise: Long,
    notes: String,
    businessDate: String = todayBusinessDate(),
    idempotencyKey: String = IdGenerator.newUuid(),
  ): Result<CashLedgerEntryEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.EXPENSES_WRITE)
    require(amountPaise > 0L) { "Amount must be greater than ₹0." }
    growthDao.findCashEntryByIdempotencyKey(shopId, idempotencyKey)?.let { return@runCatching it }

    val cleanCategory = category.trim().ifEmpty { kind.label }
    val normalizedMode = paymentMode.trim().uppercase().ifEmpty { "CASH" }
    val now = System.currentTimeMillis()
    val drawer = growthDao.findCashDrawerByDate(shopId, businessDate)
    val prefix = when (kind) {
      CashMovementKind.CASH_RECEIVED -> "CRCV"
      CashMovementKind.CASH_PAID -> "CPAY"
      CashMovementKind.EXPENSE -> "EXP"
      CashMovementKind.OWNER_WITHDRAWAL -> "WDR"
    }
    val ref = IdGenerator.newReferenceNumber(prefix)
    val entry = CashLedgerEntryEntity(
      id = IdGenerator.newUuid(),
      shopId = shopId,
      drawerSessionId = drawer?.id,
      kind = kind.name,
      category = cleanCategory,
      paymentMode = normalizedMode,
      amountPaise = amountPaise,
      referenceNumber = ref,
      idempotencyKey = idempotencyKey,
      notes = notes.trim(),
      actorUserId = actorUserId,
      createdAt = now,
    )
    growthDao.insertCashLedgerEntry(entry)

    if (kind == CashMovementKind.EXPENSE) {
      tenantDao.insertTransaction(
        TransactionEntity(
          id = IdGenerator.newUuid(),
          shopId = shopId,
          actorUserId = actorUserId,
          referenceNumber = ref,
          idempotencyKey = "${idempotencyKey}_tx",
          txType = TransactionType.EXPENSE.name,
          paymentMode = normalizedMode,
          amountPaise = amountPaise,
          notes = "$cleanCategory${if (notes.isNotBlank()) ": ${notes.trim()}" else ""}",
          syncStatus = SyncStatus.PENDING.name,
          createdAt = now,
        ),
      )
    }

    tenantDao.enqueueSyncItem(
      SyncQueueEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        entityType = "cash_ledger_entry",
        entityId = entry.id,
        operation = "CREATE",
        idempotencyKey = idempotencyKey,
        payloadJson = JsonCodec.encode(
          mapOf("kind" to kind.name, "category" to cleanCategory, "amountPaise" to amountPaise, "mode" to normalizedMode),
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
        action = "CASH_${kind.name}",
        entityType = "cash_ledger_entry",
        entityId = entry.id,
        summary = "${kind.label} ($cleanCategory) ₹${amountPaise / 100.0} via $normalizedMode",
        createdAt = now,
      ),
    )
    entry
  }

  fun computeDailyCashSummary(
    businessDate: String,
    drawerSession: CashDrawerSessionEntity?,
    saleBills: List<SaleBillEntity>,
    khataEntries: List<KhataLedgerEntryEntity>,
    supplierPayments: List<SupplierPaymentEntity>,
    cashEntries: List<CashLedgerEntryEntity>,
    legacyTransactions: List<TransactionEntity> = emptyList(),
  ): DailyCashSummary {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayBills = saleBills.filter { fmt.format(Date(it.createdAt)) == businessDate }
    val dayKhata = khataEntries.filter { fmt.format(Date(it.createdAt)) == businessDate }
    val daySupPays = supplierPayments.filter { fmt.format(Date(it.createdAt)) == businessDate }
    val dayCash = cashEntries.filter {
      (drawerSession != null && it.drawerSessionId == drawerSession.id) || fmt.format(Date(it.createdAt)) == businessDate
    }

    val opening = drawerSession?.openingCashPaise ?: 0L
    val cashSalesIn = dayBills.filter { it.paymentMode == "CASH" || it.paymentMode == "SPLIT" }
      .sumOf { (it.paidAmountPaise - it.returnedPaise).coerceAtLeast(0L) }
    val cashKhataIn = dayKhata.filter {
      it.entryType == KhataEntryType.PAYMENT.name && it.paymentMode.equals("CASH", ignoreCase = true)
    }.sumOf { it.amountPaise }
    val cashReceivedManual = dayCash.filter {
      it.kind == CashMovementKind.CASH_RECEIVED.name && it.paymentMode == "CASH"
    }.sumOf { it.amountPaise }

    val cashPaidManual = dayCash.filter {
      it.kind == CashMovementKind.CASH_PAID.name && it.paymentMode == "CASH"
    }.sumOf { it.amountPaise }
    val cashExpenses = dayCash.filter {
      it.kind == CashMovementKind.EXPENSE.name && it.paymentMode == "CASH"
    }.sumOf { it.amountPaise }
    // Also count legacy expenses on the same day that don't have a CashLedgerEntry counterpart
    val existingRefSet = dayCash.mapTo(HashSet()) { it.referenceNumber }
    val legacyExpenses = legacyTransactions.filter {
      it.txType == TransactionType.EXPENSE.name &&
        it.paymentMode.equals("CASH", ignoreCase = true) &&
        fmt.format(Date(it.createdAt)) == businessDate &&
        it.referenceNumber !in existingRefSet
    }.sumOf { it.amountPaise }

    val totalCashExpenses = cashExpenses + legacyExpenses
    val ownerWithdrawals = dayCash.filter {
      it.kind == CashMovementKind.OWNER_WITHDRAWAL.name && it.paymentMode == "CASH"
    }.sumOf { it.amountPaise }
    val supplierCashPaid = daySupPays.filter {
      it.paymentMode.equals("CASH", ignoreCase = true)
    }.sumOf { it.amountPaise }

    val expectedClosing = (
      opening +
        cashSalesIn +
        cashKhataIn +
        cashReceivedManual -
        cashPaidManual -
        totalCashExpenses -
        ownerWithdrawals -
        supplierCashPaid
      ).coerceAtLeast(0L)

    val modeTotals = linkedMapOf<String, Long>()
    for (bill in dayBills) {
      val netPaid = (bill.paidAmountPaise - bill.returnedPaise).coerceAtLeast(0L)
      if (netPaid > 0L) {
        modeTotals[bill.paymentMode] = (modeTotals[bill.paymentMode] ?: 0L) + netPaid
      }
      if (bill.khataAmountPaise > 0L) {
        modeTotals["KHATA"] = (modeTotals["KHATA"] ?: 0L) + bill.khataAmountPaise
      }
    }

    return DailyCashSummary(
      businessDate = businessDate,
      openingCashPaise = opening,
      cashSalesInPaise = cashSalesIn,
      cashKhataCollectionsPaise = cashKhataIn,
      cashReceivedManualPaise = cashReceivedManual,
      cashPaidManualPaise = cashPaidManual,
      cashExpensesPaise = totalCashExpenses,
      ownerWithdrawalsPaise = ownerWithdrawals,
      supplierCashPaidPaise = supplierCashPaid,
      expectedClosingCashPaise = expectedClosing,
      paymentMethodTotalsPaise = modeTotals,
    )
  }

  suspend fun closeAndReconcileDrawer(
    actorUserId: String,
    shopId: String,
    sessionId: String,
    countedClosingCashPaise: Long,
    expectedClosingCashPaise: Long,
    notes: String = "",
  ): Result<CashDrawerSessionEntity> = runCatching {
    guard.authorize(actorUserId, shopId, PermissionKey.EXPENSES_WRITE)
    require(countedClosingCashPaise >= 0L) { "Counted closing cash cannot be negative." }
    val session = growthDao.findCashDrawerById(shopId, sessionId)
      ?: throw IllegalArgumentException("Cash drawer session not found.")
    val now = System.currentTimeMillis()
    val discrepancy = countedClosingCashPaise - expectedClosingCashPaise
    val updated = session.copy(
      expectedClosingCashPaise = expectedClosingCashPaise,
      countedClosingCashPaise = countedClosingCashPaise,
      discrepancyPaise = discrepancy,
      status = "CLOSED",
      notes = notes.trim().ifBlank { session.notes },
      closedByUserId = actorUserId,
      closedAt = now,
    )
    growthDao.upsertCashDrawerSession(updated)
    tenantDao.insertAuditEvent(
      AuditEventEntity(
        id = IdGenerator.newUuid(),
        shopId = shopId,
        actorUserId = actorUserId,
        action = if (discrepancy == 0L) "CASH_DRAWER_RECONCILED" else "CASH_DISCREPANCY_FLAGGED",
        entityType = "cash_drawer",
        entityId = updated.id,
        summary = "Closed ${updated.businessDate}: Expected ₹${expectedClosingCashPaise / 100.0}, Counted ₹${countedClosingCashPaise / 100.0}, Diff ₹${discrepancy / 100.0}",
        createdAt = now,
      ),
    )
    updated
  }
}
