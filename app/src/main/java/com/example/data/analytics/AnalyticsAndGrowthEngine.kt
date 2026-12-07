package com.example.data.analytics

import com.example.core.money.KiranaMoney
import com.example.data.local.CashLedgerEntryEntity
import com.example.data.local.CashMovementKind
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.CustomerSegment
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseInvoiceEntity
import com.example.data.local.PurchaseInvoiceItemEntity
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.PurchaseOrderStatus
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.SupplierDeliveryStatus
import com.example.data.local.SupplierEntity
import com.example.data.local.SupplierPaymentEntity
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode

private const val DAY_MS = 24L * 60L * 60L * 1000L

data class ProductSalesPerformance(
  val productId: String,
  val productName: String,
  val unit: String,
  val soldQtyMilli: Long,
  val revenuePaise: Long,
  val cogsPaise: Long,
  val stockQty: Double,
  val reorderLevel: Double,
)

data class PurchaseTrendSummary(
  val totalPurchasesPaise: Long,
  val totalPurchaseReturnsPaise: Long,
  val netPurchasesPaise: Long,
  val last30DaysPurchasesPaise: Long,
  val invoiceCount: Int,
)

data class StoreAnalyticsReport(
  val dailyRevenuePaise: Long,
  val weeklyRevenuePaise: Long,
  val monthlyRevenuePaise: Long,
  val totalNetRevenuePaise: Long,
  val totalReturnsPaise: Long,
  val totalCogsPaise: Long,
  val grossMarginPaise: Long,
  val grossMarginPercent: Double,
  val totalExpensesPaise: Long,
  val ownerWithdrawalsPaise: Long,
  val estimatedNetProfitPaise: Long,
  val totalBillCount: Int,
  val dailyBillCount: Int,
  val averageBillValuePaise: Long,
  val topSellingProducts: List<ProductSalesPerformance>,
  val slowMovingProducts: List<ProductEntity>,
  val outstandingCustomerBalancesPaise: Long,
  val overdueCustomers: List<CustomerEntity>,
  val supplierDuesPaise: Long,
  val inventoryCostValuationPaise: Long,
  val inventoryRetailValuationPaise: Long,
  val expenseCategoriesPaise: Map<String, Long>,
  val purchaseTrends: PurchaseTrendSummary,
)

data class CustomerGrowthProfile(
  val customer: CustomerEntity,
  val segment: CustomerSegment,
  val orderCount: Int,
  val totalSpendPaise: Long,
  val averageBasketPaise: Long,
  val lastPurchaseAt: Long?,
  val daysSinceLastPurchase: Int?,
  val topPurchasedItems: List<String>,
  val reorderSuggestions: List<String>,
  val purchaseBills: List<SaleBillEntity>,
  val activeOffers: List<CustomerRewardOfferEntity>,
)

data class RetentionAnalyticsSummary(
  val totalCustomers: Int,
  val repeatCustomersCount: Int,
  val activeCustomersCount: Int,
  val inactiveCustomersCount: Int,
  val repeatRatePercent: Double,
  val totalLoyaltyPointsOutstanding: Int,
  val profiles: List<CustomerGrowthProfile>,
)

data class SupplierLedgerRow(
  val id: String,
  val dateMillis: Long,
  val type: String, // INVOICE, RETURN, PAYMENT
  val reference: String,
  val creditOrDebitLabel: String,
  val amountPaise: Long,
  val notes: String,
)

data class SupplierPriceComparison(
  val productId: String,
  val productName: String,
  val quotes: List<SupplierProductQuote>,
)

data class SupplierProductQuote(
  val supplierId: String,
  val supplierName: String,
  val latestUnitCostPaise: Long,
  val lastPurchasedAt: Long,
  val isBestPrice: Boolean,
)

data class SupplierIntelligenceReport(
  val supplier: SupplierEntity,
  val totalPurchasesPaise: Long,
  val totalPaidPaise: Long,
  val invoiceCount: Int,
  val poCount: Int,
  val deliveredPoCount: Int,
  val onTimeDeliveryRatePercent: Double,
  val ledgerRows: List<SupplierLedgerRow>,
  val reorderSuggestions: List<ProductEntity>,
)

object AnalyticsAndGrowthEngine {

  fun computeStoreAnalytics(
    products: List<ProductEntity>,
    customers: List<CustomerEntity>,
    saleBills: List<SaleBillEntity>,
    saleBillItems: List<SaleBillItemEntity>,
    suppliers: List<SupplierEntity>,
    purchaseInvoices: List<PurchaseInvoiceEntity>,
    transactions: List<TransactionEntity>,
    cashEntries: List<CashLedgerEntryEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ): StoreAnalyticsReport {
    val startOfDay = startOfLocalDay(nowMillis)
    val startOfWeek = nowMillis - 7L * DAY_MS
    val startOfMonth = nowMillis - 30L * DAY_MS

    val activeBills = saleBills
    val billNetAmount: (SaleBillEntity) -> Long = { (it.grandTotalPaise - it.returnedPaise).coerceAtLeast(0L) }

    val dailyBills = activeBills.filter { it.createdAt >= startOfDay }
    val weeklyBills = activeBills.filter { it.createdAt >= startOfWeek }
    val monthlyBills = activeBills.filter { it.createdAt >= startOfMonth }

    val dailySalesFromBills = dailyBills.sumOf(billNetAmount)
    val weeklySalesFromBills = weeklyBills.sumOf(billNetAmount)
    val monthlySalesFromBills = monthlyBills.sumOf(billNetAmount)
    val totalNetFromBills = activeBills.sumOf(billNetAmount)
    val totalReturns = activeBills.sumOf { it.returnedPaise }

    // Fallback to legacy SALE transactions only when POS bills are absent (Part 1 compatibility)
    val legacySales = if (activeBills.isEmpty()) {
      transactions.filter { it.txType == TransactionType.SALE.name }
    } else {
      emptyList()
    }
    val dailyRevenue = if (activeBills.isNotEmpty()) dailySalesFromBills else legacySales.filter { it.createdAt >= startOfDay }.sumOf { it.amountPaise }
    val weeklyRevenue = if (activeBills.isNotEmpty()) weeklySalesFromBills else legacySales.filter { it.createdAt >= startOfWeek }.sumOf { it.amountPaise }
    val monthlyRevenue = if (activeBills.isNotEmpty()) monthlySalesFromBills else legacySales.filter { it.createdAt >= startOfMonth }.sumOf { it.amountPaise }
    val totalNetRevenue = if (activeBills.isNotEmpty()) totalNetFromBills else legacySales.sumOf { it.amountPaise }

    val productMap = products.associateBy { it.id }
    val cogsByProduct = linkedMapOf<String, Long>()
    val revenueByProduct = linkedMapOf<String, Long>()
    val qtyByProduct = linkedMapOf<String, Long>()

    for (item in saleBillItems) {
      val netQtyMilli = (item.qtyMilli - item.returnedQtyMilli).coerceAtLeast(0L)
      if (netQtyMilli <= 0L) continue
      val unitCost = if (item.purchaseCostPaise > 0L) item.purchaseCostPaise else (productMap[item.productId]?.purchaseCostPaise ?: 0L)
      val lineCogs = KiranaMoney.lineGrossPaise(unitCost, netQtyMilli)
      val proportionalRev = if (item.qtyMilli > 0L) {
        BigDecimal(item.lineTotalPaise)
          .multiply(BigDecimal(netQtyMilli))
          .divide(BigDecimal(item.qtyMilli), 0, RoundingMode.HALF_UP)
          .longValueExact()
      } else {
        0L
      }
      cogsByProduct[item.productId] = (cogsByProduct[item.productId] ?: 0L) + lineCogs
      revenueByProduct[item.productId] = (revenueByProduct[item.productId] ?: 0L) + proportionalRev
      qtyByProduct[item.productId] = (qtyByProduct[item.productId] ?: 0L) + netQtyMilli
    }

    val totalCogs = cogsByProduct.values.sum()
    // Gross Margin = Net Revenue - COGS (if COGS = 0 on uncosted items, gross margin accurately equals revenue less known COGS)
    val grossMargin = totalNetRevenue - totalCogs
    val marginPct = if (totalNetRevenue > 0L) {
      (grossMargin.toDouble() / totalNetRevenue.toDouble()) * 100.0
    } else {
      0.0
    }

    // Expenses from CashLedgerEntry + non-duplicated legacy EXPENSE transactions
    val expenseCategories = linkedMapOf<String, Long>()
    val cashExpenseRefs = cashEntries.filter { it.kind == CashMovementKind.EXPENSE.name }.mapTo(HashSet()) { it.referenceNumber }
    for (c in cashEntries) {
      if (c.kind == CashMovementKind.EXPENSE.name) {
        expenseCategories[c.category] = (expenseCategories[c.category] ?: 0L) + c.amountPaise
      }
    }
    for (tx in transactions) {
      if (tx.txType == TransactionType.EXPENSE.name && tx.referenceNumber !in cashExpenseRefs) {
        val cat = tx.notes.substringBefore(":").trim().ifEmpty { "General Expense" }
        expenseCategories[cat] = (expenseCategories[cat] ?: 0L) + tx.amountPaise
      }
    }
    val totalExpenses = expenseCategories.values.sum()
    val ownerWithdrawals = cashEntries.filter { it.kind == CashMovementKind.OWNER_WITHDRAWAL.name }.sumOf { it.amountPaise }
    val estimatedProfit = grossMargin - totalExpenses

    val billCount = activeBills.size
    val avgBill = if (billCount > 0) totalNetRevenue / billCount else 0L

    val topSelling = products.mapNotNull { p ->
      val sold = maxOf(qtyByProduct[p.id] ?: 0L, p.soldUnitsMilli)
      val rev = revenueByProduct[p.id] ?: 0L
      val cogs = cogsByProduct[p.id] ?: 0L
      if (sold <= 0L && rev <= 0L) null
      else ProductSalesPerformance(
        productId = p.id,
        productName = p.name,
        unit = p.unit,
        soldQtyMilli = sold,
        revenuePaise = rev,
        cogsPaise = cogs,
        stockQty = p.stockQty,
        reorderLevel = p.reorderLevel,
      )
    }.sortedWith(compareByDescending<ProductSalesPerformance> { it.soldQtyMilli }.thenByDescending { it.revenuePaise })

    val slowMoving = products.filter { p ->
      p.stockQty > 0.0 && (p.soldUnitsMilli <= 2_000L || p.lastSoldAt == null || (nowMillis - p.lastSoldAt) > 21L * DAY_MS)
    }.sortedBy { it.soldUnitsMilli }

    val overdueCustomers = customers.filter {
      it.khataBalancePaise > 0L && it.dueDateMillis != null && it.dueDateMillis < nowMillis
    }

    val costValuation = products.sumOf { KiranaMoney.lineGrossPaise(it.purchaseCostPaise, KiranaMoney.doubleToMilli(it.stockQty)) }
    val retailValuation = products.sumOf { KiranaMoney.lineGrossPaise(it.sellingPricePaise, KiranaMoney.doubleToMilli(it.stockQty)) }

    val grossPurchases = purchaseInvoices.filter { !it.isReturn }.sumOf { it.totalPaise }
      .coerceAtLeast(transactions.filter { it.txType == TransactionType.PURCHASE.name }.sumOf { it.amountPaise })
    val purchaseReturns = purchaseInvoices.filter { it.isReturn }.sumOf { it.totalPaise }
    val last30Purchases = purchaseInvoices.filter { !it.isReturn && it.createdAt >= startOfMonth }.sumOf { it.totalPaise }

    return StoreAnalyticsReport(
      dailyRevenuePaise = dailyRevenue,
      weeklyRevenuePaise = weeklyRevenue,
      monthlyRevenuePaise = monthlyRevenue,
      totalNetRevenuePaise = totalNetRevenue,
      totalReturnsPaise = totalReturns,
      totalCogsPaise = totalCogs,
      grossMarginPaise = grossMargin,
      grossMarginPercent = marginPct,
      totalExpensesPaise = totalExpenses,
      ownerWithdrawalsPaise = ownerWithdrawals,
      estimatedNetProfitPaise = estimatedProfit,
      totalBillCount = billCount,
      dailyBillCount = dailyBills.size,
      averageBillValuePaise = avgBill,
      topSellingProducts = topSelling,
      slowMovingProducts = slowMoving,
      outstandingCustomerBalancesPaise = customers.sumOf { it.khataBalancePaise },
      overdueCustomers = overdueCustomers,
      supplierDuesPaise = suppliers.sumOf { it.outstandingDuePaise },
      inventoryCostValuationPaise = costValuation,
      inventoryRetailValuationPaise = retailValuation,
      expenseCategoriesPaise = expenseCategories,
      purchaseTrends = PurchaseTrendSummary(
        totalPurchasesPaise = grossPurchases,
        totalPurchaseReturnsPaise = purchaseReturns,
        netPurchasesPaise = (grossPurchases - purchaseReturns).coerceAtLeast(0L),
        last30DaysPurchasesPaise = last30Purchases,
        invoiceCount = purchaseInvoices.size,
      ),
    )
  }

  fun computeCustomerGrowth(
    customers: List<CustomerEntity>,
    saleBills: List<SaleBillEntity>,
    saleBillItems: List<SaleBillItemEntity>,
    rewardsAndOffers: List<CustomerRewardOfferEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ): RetentionAnalyticsSummary {
    val billsByCustomer = saleBills.filter { it.customerId != null }.groupBy { it.customerId!! }
    val itemsByBill = saleBillItems.groupBy { it.billId }
    val offersByCustomer = rewardsAndOffers.filter { it.entryKind == "OFFER" }.groupBy { it.customerId }

    val profiles = customers.map { cust ->
      val custBills = billsByCustomer[cust.id].orEmpty().sortedByDescending { it.createdAt }
      val totalSpend = custBills.sumOf { (it.grandTotalPaise - it.returnedPaise).coerceAtLeast(0L) }
      val orderCount = custBills.size
      val avgBasket = if (orderCount > 0) totalSpend / orderCount else 0L
      val lastPurchase = listOfNotNull(cust.lastPurchaseAt, custBills.firstOrNull()?.createdAt).maxOrNull()
      val daysSince = lastPurchase?.let { ((nowMillis - it).coerceAtLeast(0L) / DAY_MS).toInt() }

      val segment = when {
        orderCount == 0 && lastPurchase == null -> CustomerSegment.NEW
        daysSince != null && daysSince >= 30 -> CustomerSegment.INACTIVE
        daysSince != null && daysSince >= 15 -> CustomerSegment.AT_RISK
        orderCount >= 4 || totalSpend >= 500_000L -> CustomerSegment.VIP
        orderCount >= 2 -> CustomerSegment.REPEAT
        else -> CustomerSegment.REGULAR
      }

      val itemFreq = linkedMapOf<String, Int>()
      for (b in custBills) {
        for (item in itemsByBill[b.id].orEmpty()) {
          itemFreq[item.productName] = (itemFreq[item.productName] ?: 0) + 1
        }
      }
      val topItems = itemFreq.entries.sortedByDescending { it.value }.map { it.key }.take(4)
      val reorderSuggestions = if (topItems.isNotEmpty()) {
        topItems.take(3)
      } else {
        emptyList()
      }

      CustomerGrowthProfile(
        customer = cust,
        segment = segment,
        orderCount = orderCount,
        totalSpendPaise = totalSpend,
        averageBasketPaise = avgBasket,
        lastPurchaseAt = lastPurchase,
        daysSinceLastPurchase = daysSince,
        topPurchasedItems = topItems,
        reorderSuggestions = reorderSuggestions,
        purchaseBills = custBills,
        activeOffers = offersByCustomer[cust.id].orEmpty().filter { !it.isRedeemed },
      )
    }

    val total = profiles.size
    val repeatCount = profiles.count { it.orderCount >= 2 }
    val inactiveCount = profiles.count { it.segment == CustomerSegment.INACTIVE || it.segment == CustomerSegment.AT_RISK }
    val activeCount = total - inactiveCount
    val repeatRate = if (total > 0) (repeatCount.toDouble() / total.toDouble()) * 100.0 else 0.0

    return RetentionAnalyticsSummary(
      totalCustomers = total,
      repeatCustomersCount = repeatCount,
      activeCustomersCount = activeCount,
      inactiveCustomersCount = inactiveCount,
      repeatRatePercent = repeatRate,
      totalLoyaltyPointsOutstanding = customers.sumOf { it.loyaltyPoints },
      profiles = profiles,
    )
  }

  fun computeSupplierReports(
    suppliers: List<SupplierEntity>,
    purchaseOrders: List<PurchaseOrderEntity>,
    purchaseInvoices: List<PurchaseInvoiceEntity>,
    supplierPayments: List<SupplierPaymentEntity>,
    products: List<ProductEntity>,
    purchaseInvoiceItems: List<PurchaseInvoiceItemEntity>,
  ): Pair<List<SupplierIntelligenceReport>, List<SupplierPriceComparison>> {
    val invBySup = purchaseInvoices.groupBy { it.supplierId }
    val payBySup = supplierPayments.groupBy { it.supplierId }
    val poBySup = purchaseOrders.groupBy { it.supplierId }
    val invToSupplier = purchaseInvoices.associateBy { it.id }

    // Map productId -> set of supplierIds that ever supplied it
    val suppliersForProduct = mutableMapOf<String, MutableSet<String>>()
    for (item in purchaseInvoiceItems) {
      val supId = invToSupplier[item.invoiceId]?.supplierId ?: continue
      suppliersForProduct.getOrPut(item.productId) { mutableSetOf() }.add(supId)
    }

    val reports = suppliers.map { sup ->
      val invs = invBySup[sup.id].orEmpty()
      val pays = payBySup[sup.id].orEmpty()
      val pos = poBySup[sup.id].orEmpty()
      val totalPurchases = invs.filter { !it.isReturn }.sumOf { it.totalPaise }
      val totalPaid = invs.filter { !it.isReturn }.sumOf { it.paidPaise } + pays.sumOf { it.amountPaise }

      val deliveredCount = pos.count {
        it.deliveryStatus == SupplierDeliveryStatus.DELIVERED.name || it.status == PurchaseOrderStatus.RECEIVED.name
      }
      val onTimeRate = if (pos.isNotEmpty()) (deliveredCount.toDouble() / pos.size.toDouble()) * 100.0 else 100.0

      val ledgerRows = buildList {
        invs.forEach { inv ->
          add(
            SupplierLedgerRow(
              id = inv.id,
              dateMillis = inv.createdAt,
              type = if (inv.isReturn) "RETURN" else "INVOICE",
              reference = inv.invoiceNumber,
              creditOrDebitLabel = if (inv.isReturn) "Return (-Due)" else "Purchase (+Due)",
              amountPaise = inv.totalPaise,
              notes = inv.notes.ifBlank { "Paid now: Rs.${inv.paidPaise / 100.0}" },
            ),
          )
        }
        pays.forEach { p ->
          add(
            SupplierLedgerRow(
              id = p.id,
              dateMillis = p.createdAt,
              type = "PAYMENT",
              reference = p.referenceNumber,
              creditOrDebitLabel = "Payment (-Due)",
              amountPaise = p.amountPaise,
              notes = "${p.paymentMode} • ${p.notes}".trim(' ', '•'),
            ),
          )
        }
      }.sortedByDescending { it.dateMillis }

      val reorderForSup = products.filter { p ->
        p.stockQty <= p.reorderLevel && (suppliersForProduct[p.id]?.contains(sup.id) == true)
      }

      SupplierIntelligenceReport(
        supplier = sup,
        totalPurchasesPaise = totalPurchases,
        totalPaidPaise = totalPaid,
        invoiceCount = invs.size,
        poCount = pos.size,
        deliveredPoCount = deliveredCount,
        onTimeDeliveryRatePercent = onTimeRate,
        ledgerRows = ledgerRows,
        reorderSuggestions = reorderForSup,
      )
    }

    // Price Comparison per product across suppliers
    val supplierNameMap = suppliers.associate { it.id to it.name }
    val priceComparisons = purchaseInvoiceItems
      .mapNotNull { item ->
        val inv = invToSupplier[item.invoiceId] ?: return@mapNotNull null
        if (inv.isReturn) return@mapNotNull null
        Triple(item, inv.supplierId, inv.createdAt)
      }
      .groupBy { it.first.productId }
      .mapNotNull { (prodId, entries) ->
        val latestBySup = entries
          .groupBy { it.second }
          .map { (supId, supEntries) ->
            val latest = supEntries.maxBy { it.third }
            Triple(supId, latest.first.unitCostPaise, latest.third)
          }
        if (latestBySup.isEmpty()) return@mapNotNull null
        val minCost = latestBySup.minOf { it.second }
        val quotes = latestBySup.map { (supId, cost, ts) ->
          SupplierProductQuote(
            supplierId = supId,
            supplierName = supplierNameMap[supId] ?: "Supplier",
            latestUnitCostPaise = cost,
            lastPurchasedAt = ts,
            isBestPrice = cost == minCost,
          )
        }.sortedBy { it.latestUnitCostPaise }
        SupplierPriceComparison(
          productId = prodId,
          productName = entries.first().first.productName,
          quotes = quotes,
        )
      }
      .sortedBy { it.productName }

    return reports to priceComparisons
  }

  private fun startOfLocalDay(nowMillis: Long): Long {
    val cal = java.util.Calendar.getInstance().apply {
      timeInMillis = nowMillis
      set(java.util.Calendar.HOUR_OF_DAY, 0)
      set(java.util.Calendar.MINUTE, 0)
      set(java.util.Calendar.SECOND, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
  }
}
