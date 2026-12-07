package com.example.ui.screens.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.money.KiranaMoney
import com.example.data.analytics.AnalyticsAndGrowthEngine
import com.example.data.local.CashMovementKind
import com.example.data.repository.DailyCashSummary
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriErrorState
import com.example.ui.components.OskhetriLoadingState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.AiScreenState
import com.example.ui.viewmodel.TenantWorkspaceData
import java.util.Locale

@Composable
fun CashExpensesScreen(
  workspaceData: TenantWorkspaceData,
  dailyCashSummary: DailyCashSummary,
  onOpenCashDrawer: (openingCashRupees: String, notes: String) -> Unit,
  onCloseAndReconcileDrawer: (sessionId: String, countedClosingRupees: String, expectedClosingPaise: Long, notes: String) -> Unit,
  onRecordCashMovement: (kind: CashMovementKind, category: String, paymentMode: String, amountRupees: String, notes: String) -> Unit,
) {
  val todaySession = remember(workspaceData.cashDrawerSessions, dailyCashSummary.businessDate) {
    workspaceData.cashDrawerSessions.firstOrNull { it.businessDate == dailyCashSummary.businessDate }
  }

  var moveKind by rememberSaveable { mutableStateOf(CashMovementKind.EXPENSE) }
  var category by rememberSaveable { mutableStateOf("") }
  var paymentMode by rememberSaveable { mutableStateOf("CASH") }
  var amount by rememberSaveable { mutableStateOf("") }
  var notes by rememberSaveable { mutableStateOf("") }

  var showOpenDrawerDialog by remember { mutableStateOf(false) }
  var showCloseDrawerDialog by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "EXPECTED DRAWER CASH",
        value = formatInr(dailyCashSummary.expectedClosingCashPaise),
        caption = "Opening: ${formatInr(dailyCashSummary.openingCashPaise)} • ${todaySession?.status ?: "NOT OPENED"}",
        icon = Icons.Outlined.AccountBalanceWallet,
        modifier = Modifier.weight(1f),
        accent = true,
      )
      OskhetriMetricTile(
        label = "EXPENSES & DRAWINGS",
        value = formatInr(dailyCashSummary.cashExpensesPaise + dailyCashSummary.ownerWithdrawalsPaise),
        caption = "Exp ${formatInr(dailyCashSummary.cashExpensesPaise)} • Owner ${formatInr(dailyCashSummary.ownerWithdrawalsPaise)}",
        icon = Icons.Outlined.AccountBalanceWallet,
        modifier = Modifier.weight(1f),
      )
    }

    // Daily Cash Drawer Open / Close Reconciliation Card
    OskhetriCard {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
          Text("Daily Cash Reconciliation (${dailyCashSummary.businessDate})", style = MaterialTheme.typography.titleMedium)
          Text(
            "Cash Sales +${formatInr(dailyCashSummary.cashSalesInPaise)} • Khata Cash +${formatInr(dailyCashSummary.cashKhataCollectionsPaise)} • Cash In +${formatInr(dailyCashSummary.cashReceivedManualPaise)}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
          Text(
            "Cash Paid -${formatInr(dailyCashSummary.cashPaidManualPaise)} • Expenses -${formatInr(dailyCashSummary.cashExpensesPaise)} • Withdrawals -${formatInr(dailyCashSummary.ownerWithdrawalsPaise)} • Supplier -${formatInr(dailyCashSummary.supplierCashPaidPaise)}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = if (todaySession == null) "Open Drawer" else "Edit Opening",
          onClick = { showOpenDrawerDialog = true },
          variant = OskhetriButtonVariant.OUTLINE,
          enabled = todaySession?.status != "CLOSED",
          modifier = Modifier.weight(1f),
          testTag = "cash_open_drawer_button",
        )
        OskhetriButton(
          text = if (todaySession?.status == "CLOSED") "Drawer Closed" else "Close & Reconcile",
          onClick = { showCloseDrawerDialog = true },
          enabled = todaySession != null && todaySession.status != "CLOSED",
          leadingIcon = Icons.Outlined.Lock,
          modifier = Modifier.weight(1f),
          testTag = "cash_close_drawer_button",
        )
      }
      if (todaySession?.status == "CLOSED") {
        Spacer(Modifier.height(8.dp))
        val diff = todaySession.discrepancyPaise
        OskhetriNotificationBanner(
          message = "Closed Counted: ${formatInr(todaySession.countedClosingCashPaise ?: 0L)} vs Expected: ${formatInr(todaySession.expectedClosingCashPaise)} • Discrepancy: ${if (diff >= 0) "+" else ""}${formatInr(diff)}",
          tone = if (diff == 0L) NoticeTone.SUCCESS else NoticeTone.WARNING,
        )
      }
    }

    // Payment Method Breakdown Card
    OskhetriCard {
      Text("Payment Method Breakdown (Today)", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      if (dailyCashSummary.paymentMethodTotalsPaise.isEmpty()) {
        Text("No sales recorded today yet.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      } else {
        dailyCashSummary.paymentMethodTotalsPaise.forEach { (mode, total) ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(mode, style = MaterialTheme.typography.bodySmall)
            Text(formatInr(total), style = MaterialTheme.typography.titleSmall)
          }
        }
      }
    }

    // Cash Received / Paid / Expense / Owner Withdrawal Form
    OskhetriCard {
      Text("Record Cash Entry / Expense / Withdrawal", style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(CashMovementKind.entries) { kind ->
          FilterChip(
            selected = moveKind == kind,
            onClick = { moveKind = kind },
            label = { Text(kind.label) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(
        value = amount,
        onValueChange = { amount = it },
        label = "Amount (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        testTag = "cash_amount_input",
      )
      Spacer(Modifier.height(8.dp))
      OskhetriTextField(
        value = category,
        onValueChange = { category = it },
        label = "Category (Rent, Wages, Electricity, Owner Draw)",
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("CASH", "UPI", "BANK").forEach { m ->
          FilterChip(selected = paymentMode == m, onClick = { paymentMode = m }, label = { Text(m) })
        }
      }
      OskhetriTextField(value = notes, onValueChange = { notes = it }, label = "Notes / Voucher Ref")
      Spacer(Modifier.height(10.dp))
      OskhetriButton(
        text = "Save ${moveKind.label}",
        onClick = {
          onRecordCashMovement(moveKind, category.ifBlank { moveKind.label }, paymentMode, amount, notes)
          amount = ""
          category = ""
          notes = ""
        },
        modifier = Modifier.fillMaxWidth(),
        testTag = "cash_submit_button",
      )
    }

    if (workspaceData.cashLedgerEntries.isNotEmpty()) {
      Text("Cash & Expense Ledger (${workspaceData.cashLedgerEntries.size})", style = MaterialTheme.typography.titleMedium)
      OskhetriDataTable(
        columns = listOf(TableColumn("Type", 1.1f), TableColumn("Category", 1.3f), TableColumn("Mode", 0.7f), TableColumn("Amount", 1f)),
        rows = workspaceData.cashLedgerEntries.take(20),
        rowCells = { e -> listOf(e.kind, e.category, e.paymentMode, formatInr(e.amountPaise)) },
      )
    } else if (workspaceData.transactions.none { it.txType == "EXPENSE" }) {
      OskhetriEmptyState(title = "No cash entries logged", subtitle = "Open your daily cash drawer and log expenses, cash inflows, or owner withdrawals.")
    }

    val closedSessions = workspaceData.cashDrawerSessions.filter { it.status == "CLOSED" }
    if (closedSessions.isNotEmpty()) {
      Text("Cash Discrepancy Reports", style = MaterialTheme.typography.titleMedium)
      closedSessions.forEach { s ->
        OskhetriCard {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
              Text("${s.businessDate} • Expected ${formatInr(s.expectedClosingCashPaise)}", style = MaterialTheme.typography.titleSmall)
              Text("Counted: ${formatInr(s.countedClosingCashPaise ?: 0L)}", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
            }
            OskhetriStatusBadge(
              text = if (s.discrepancyPaise == 0L) "BALANCED" else "DIFF ${formatInr(s.discrepancyPaise)}",
              highlighted = s.discrepancyPaise == 0L,
            )
          }
        }
      }
    }
  }

  if (showOpenDrawerDialog) {
    var openingText by remember { mutableStateOf(todaySession?.let { (it.openingCashPaise / 100.0).toString() } ?: "2000") }
    var openNotes by remember { mutableStateOf("") }
    OskhetriDialog(
      title = "Open Daily Cash Drawer",
      onDismiss = { showOpenDrawerDialog = false },
      confirmLabel = "Confirm Opening Cash",
      onConfirm = {
        onOpenCashDrawer(openingText, openNotes)
        showOpenDrawerDialog = false
      },
    ) {
      OskhetriTextField(
        value = openingText,
        onValueChange = { openingText = it },
        label = "Opening Cash in Counter (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      OskhetriTextField(value = openNotes, onValueChange = { openNotes = it }, label = "Shift Notes")
    }
  }

  if (showCloseDrawerDialog && todaySession != null) {
    var countedText by remember { mutableStateOf((dailyCashSummary.expectedClosingCashPaise / 100.0).toString()) }
    var closeNotes by remember { mutableStateOf("") }
    OskhetriDialog(
      title = "Close & Reconcile Cash Drawer",
      onDismiss = { showCloseDrawerDialog = false },
      confirmLabel = "Close Drawer",
      onConfirm = {
        onCloseAndReconcileDrawer(todaySession.id, countedText, dailyCashSummary.expectedClosingCashPaise, closeNotes)
        showCloseDrawerDialog = false
      },
    ) {
      Text("Expected Closing Cash: ${formatInr(dailyCashSummary.expectedClosingCashPaise)}", style = MaterialTheme.typography.titleSmall)
      OskhetriTextField(
        value = countedText,
        onValueChange = { countedText = it },
        label = "Actual Counted Cash (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      OskhetriTextField(value = closeNotes, onValueChange = { closeNotes = it }, label = "Discrepancy / Shift Notes")
    }
  }
}

@Composable
fun AnalyticsScreen(workspaceData: TenantWorkspaceData) {
  val report = remember(
    workspaceData.products,
    workspaceData.customers,
    workspaceData.saleBills,
    workspaceData.saleBillItems,
    workspaceData.suppliers,
    workspaceData.purchaseInvoices,
    workspaceData.transactions,
    workspaceData.cashLedgerEntries,
  ) {
    AnalyticsAndGrowthEngine.computeStoreAnalytics(
      products = workspaceData.products,
      customers = workspaceData.customers,
      saleBills = workspaceData.saleBills,
      saleBillItems = workspaceData.saleBillItems,
      suppliers = workspaceData.suppliers,
      purchaseInvoices = workspaceData.purchaseInvoices,
      transactions = workspaceData.transactions,
      cashEntries = workspaceData.cashLedgerEntries,
    )
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Store Analytics & Profitability (Verified DB)", style = MaterialTheme.typography.titleLarge)

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile("TODAY SALES", formatInr(report.dailyRevenuePaise), "${report.dailyBillCount} bills today", Icons.Outlined.Analytics, Modifier.weight(1f), accent = true)
      OskhetriMetricTile("WEEKLY SALES", formatInr(report.weeklyRevenuePaise), "Last 7 days", Icons.Outlined.Analytics, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile("MONTHLY SALES", formatInr(report.monthlyRevenuePaise), "Last 30 days", Icons.Outlined.Analytics, Modifier.weight(1f))
      OskhetriMetricTile("AVG BILL VALUE", formatInr(report.averageBillValuePaise), "${report.totalBillCount} total bills", Icons.Outlined.Analytics, Modifier.weight(1f), accent = true)
    }

    // Revenue vs Gross Margin vs Profit Estimate Card (Never confuse revenue with profit)
    OskhetriCard {
      Text("Revenue vs. Margin & Profit Estimate", style = MaterialTheme.typography.titleMedium)
      Spacer(Modifier.height(6.dp))
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Net Sales Revenue (after returns ${formatInr(report.totalReturnsPaise)})", style = MaterialTheme.typography.bodySmall)
        Text(formatInr(report.totalNetRevenuePaise), style = MaterialTheme.typography.titleSmall)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Less: Cost of Goods Sold (COGS)", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text("-${formatInr(report.totalCogsPaise)}", style = MaterialTheme.typography.bodySmall)
      }
      HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Gross Margin (${String.format(Locale.US, "%.1f", report.grossMarginPercent)}%)", style = MaterialTheme.typography.titleSmall)
        Text(formatInr(report.grossMarginPaise), style = MaterialTheme.typography.titleSmall, color = OskhetriColors.Emerald)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Less: Recorded Store Expenses", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text("-${formatInr(report.totalExpensesPaise)}", style = MaterialTheme.typography.bodySmall)
      }
      HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Estimated Net Profit", style = MaterialTheme.typography.titleMedium)
        Text(formatInr(report.estimatedNetProfitPaise), style = MaterialTheme.typography.titleMedium, color = OskhetriColors.Emerald)
      }
      Text(
        "Owner withdrawals (${formatInr(report.ownerWithdrawalsPaise)}) are equity drawings and are excluded from store operating expenses.",
        style = MaterialTheme.typography.labelSmall,
        color = OskhetriColors.NeutralGrey,
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile("KHATA RECEIVABLE", formatInr(report.outstandingCustomerBalancesPaise), "${report.overdueCustomers.size} overdue", Icons.Outlined.AccountBalanceWallet, Modifier.weight(1f))
      OskhetriMetricTile("SUPPLIER DUES", formatInr(report.supplierDuesPaise), "Net Purchases ${formatInr(report.purchaseTrends.netPurchasesPaise)}", Icons.Outlined.AccountBalanceWallet, Modifier.weight(1f))
    }

    OskhetriMetricTile(
      label = "INVENTORY VALUATION",
      value = formatInr(report.inventoryRetailValuationPaise),
      caption = "Cost Basis: ${formatInr(report.inventoryCostValuationPaise)} • Slow-moving SKUs: ${report.slowMovingProducts.size}",
      icon = Icons.Outlined.Storefront,
      modifier = Modifier.fillMaxWidth(),
      accent = true,
    )

    if (report.topSellingProducts.isNotEmpty()) {
      Text("Top-Selling Products", style = MaterialTheme.typography.titleMedium)
      OskhetriDataTable(
        columns = listOf(TableColumn("Product", 1.5f), TableColumn("Sold", 0.9f), TableColumn("Revenue", 1f), TableColumn("Margin", 1f)),
        rows = report.topSellingProducts.take(10),
        rowCells = { p ->
          listOf(
            p.productName,
            KiranaMoney.formatMilli(p.soldQtyMilli, p.unit),
            formatInr(p.revenuePaise),
            formatInr(p.revenuePaise - p.cogsPaise),
          )
        },
      )
    }

    if (report.slowMovingProducts.isNotEmpty()) {
      OskhetriCard {
        Text("Slow-Moving Inventory (${report.slowMovingProducts.size})", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        report.slowMovingProducts.take(6).forEach { prod ->
          Text("• ${prod.name}: ${prod.stockQty} ${prod.unit} on hand (Cost ${formatInr(prod.purchaseCostPaise)})", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        }
      }
    }

    if (report.expenseCategoriesPaise.isNotEmpty()) {
      OskhetriCard {
        Text("Expense Breakdown & Purchase Trends", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        report.expenseCategoriesPaise.entries.sortedByDescending { it.value }.forEach { (cat, amt) ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(cat, style = MaterialTheme.typography.bodySmall)
            Text(formatInr(amt), style = MaterialTheme.typography.titleSmall)
          }
        }
        Spacer(Modifier.height(6.dp))
        Text(
          "30-Day Purchases: ${formatInr(report.purchaseTrends.last30DaysPurchasesPaise)} (${report.purchaseTrends.invoiceCount} invoices, Returns ${formatInr(report.purchaseTrends.totalPurchaseReturnsPaise)})",
          style = MaterialTheme.typography.labelSmall,
          color = OskhetriColors.NeutralGrey,
        )
      }
    }
  }
}

@Composable
fun AiAssistantScreen(
  aiState: AiScreenState,
  onAsk: (String) -> Unit,
) {
  var prompt by rememberSaveable { mutableStateOf("") }
  val coreQuestions = remember {
    listOf(
      "What were today's sales?",
      "Which products need restocking?",
      "Who has overdue payments?",
      "Which products are selling fastest?",
      "What are my major expenses?",
      "Which customers have become inactive?",
      "Which suppliers have outstanding dues?",
    )
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    OskhetriNotificationBanner(
      message = "AI Kirana Assistant answers directly from verified local SQLite store records. It never fabricates metrics or executes financial transactions without your approval.",
      tone = NoticeTone.INFO,
    )

    OskhetriCard {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Kirana AI Assistant", style = MaterialTheme.typography.titleLarge)
        OskhetriStatusBadge(text = "VERIFIED RECORDS", highlighted = true)
      }
      Spacer(Modifier.height(10.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(coreQuestions) { q ->
          FilterChip(
            selected = prompt.equals(q, ignoreCase = true),
            onClick = {
              prompt = q
              onAsk(q)
            },
            label = { Text(q) },
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      OskhetriTextField(
        value = prompt,
        onValueChange = { prompt = it },
        label = "Ask about sales, restock, Khata overdue, expenses, or suppliers",
        placeholder = "What were today's sales?",
        singleLine = false,
        testTag = "ai_prompt_input",
      )
      Spacer(Modifier.height(10.dp))
      OskhetriButton(
        text = "Ask Verified Assistant",
        onClick = { onAsk(prompt) },
        leadingIcon = Icons.Outlined.AutoAwesome,
        modifier = Modifier.fillMaxWidth(),
        testTag = "ai_submit_button",
      )
    }

    when (aiState) {
      AiScreenState.Idle -> OskhetriEmptyState(
        title = "Ask a Store Intelligence Question",
        subtitle = "Tap any quick question above to inspect live verified sales, restock alerts, overdue Khata, inactive customers, expenses, and supplier dues.",
        icon = Icons.Outlined.AutoAwesome,
      )
      AiScreenState.Loading -> OskhetriLoadingState("Analyzing verified store records...")
      is AiScreenState.Error -> OskhetriErrorState("Assistant Input Needed", aiState.message)
      is AiScreenState.Success -> OskhetriCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Verified Assistant Insight", style = MaterialTheme.typography.titleMedium)
          OskhetriStatusBadge(text = "VERIFIED DB", highlighted = true)
        }
        Spacer(Modifier.height(8.dp))
        Text(aiState.reply.answer, style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}
