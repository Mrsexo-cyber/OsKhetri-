package com.example.ui.screens.khata

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.money.KiranaMoney
import com.example.core.printing.KiranaPdfExporter
import com.example.data.local.CustomerEntity
import com.example.data.local.KhataEntryType
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.ShopEntity
import com.example.data.repository.KhataReconciliationReport
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData

private const val DAY_MS = 24L * 60L * 60L * 1000L

@Composable
fun KhataScreen(
  workspaceData: TenantWorkspaceData,
  onRecordKhataEntry: (
    customerId: String,
    entryType: KhataEntryType,
    amountPaise: Long,
    paymentMode: String,
    itemsSummary: String,
    dueDateMillis: Long?,
    notes: String,
    enforceCreditLimit: Boolean,
  ) -> Unit,
  loadCustomerLedger: suspend (String) -> List<KhataLedgerEntryEntity>,
  verifyReconciliation: suspend (String) -> Result<KhataReconciliationReport>,
  onNavigateToCustomers: () -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  val context = LocalContext.current
  var selectedCustomerId by rememberSaveable { mutableStateOf(workspaceData.customers.firstOrNull()?.id.orEmpty()) }
  var entryType by rememberSaveable { mutableStateOf(KhataEntryType.CREDIT) }
  var amountText by rememberSaveable { mutableStateOf("") }
  var paymentMode by rememberSaveable { mutableStateOf("CASH") }
  var itemsSummary by rememberSaveable { mutableStateOf("") }
  var notes by rememberSaveable { mutableStateOf("") }
  var enforceLimit by rememberSaveable { mutableStateOf(true) }
  var selectedDueOffsetDays by rememberSaveable { mutableStateOf<Int?>(null) }
  var filterMode by rememberSaveable { mutableStateOf("ALL") }

  var statementCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

  val activeCustomerId = selectedCustomerId.ifEmpty { workspaceData.customers.firstOrNull()?.id.orEmpty() }
  val activeCustomer = workspaceData.customers.firstOrNull { it.id == activeCustomerId }
  val now = System.currentTimeMillis()
  val overdueCustomers = workspaceData.customers.filter {
    it.khataBalancePaise > 0L && it.dueDateMillis != null && it.dueDateMillis < now
  }
  val totalReceivable = workspaceData.customers.sumOf { it.khataBalancePaise }

  val filteredCustomers = remember(workspaceData.customers, filterMode) {
    when (filterMode) {
      "DUE" -> workspaceData.customers.filter { it.khataBalancePaise > 0L }
      "OVERDUE" -> overdueCustomers
      else -> workspaceData.customers
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "KHATA RECEIVABLE",
        value = formatInr(totalReceivable),
        caption = "${workspaceData.customers.count { it.khataBalancePaise > 0L }} account(s) with due",
        icon = Icons.Outlined.Book,
        modifier = Modifier.weight(1f),
        accent = true,
      )
      OskhetriMetricTile(
        label = "OVERDUE ACCOUNTS",
        value = overdueCustomers.size.toString(),
        caption = if (overdueCustomers.isEmpty()) "All within due date" else "Needs follow-up",
        icon = Icons.Outlined.WarningAmber,
        modifier = Modifier.weight(1f),
      )
    }

    if (workspaceData.customers.isEmpty()) {
      OskhetriEmptyState(
        title = "Add a Khata customer first",
        subtitle = "Create customer accounts with credit limits and opening balances before recording Udhaar.",
        icon = Icons.Outlined.Group,
        actionLabel = "Go to Customers",
        onAction = onNavigateToCustomers,
      )
    } else {
      OskhetriCard {
        Text("Digital Khata Ledger & Settlement", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = entryType == KhataEntryType.CREDIT,
            onClick = { entryType = KhataEntryType.CREDIT },
            label = { Text("Give Credit (Udhaar)") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
          FilterChip(
            selected = entryType == KhataEntryType.PAYMENT,
            onClick = { entryType = KhataEntryType.PAYMENT },
            label = { Text("Receive Settlement") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = OskhetriColors.EmeraldSubtle,
              selectedLabelColor = OskhetriColors.Emerald,
            ),
          )
        }

        Spacer(Modifier.height(8.dp))
        Text("Customer Account", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(workspaceData.customers, key = { it.id }) { cust ->
            FilterChip(
              selected = activeCustomerId == cust.id,
              onClick = { selectedCustomerId = cust.id },
              label = { Text("${cust.name} (${formatInr(cust.khataBalancePaise)})") },
            )
          }
        }

        activeCustomer?.let { c ->
          val isOver = c.khataBalancePaise > 0L && c.dueDateMillis != null && c.dueDateMillis < now
          Spacer(Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OskhetriStatusBadge(text = "Due: ${formatInr(c.khataBalancePaise)}", highlighted = c.khataBalancePaise > 0L)
            OskhetriStatusBadge(text = "Limit: ${formatInr(c.creditLimitPaise)}")
            if (isOver) OskhetriStatusBadge(text = "OVERDUE", highlighted = true)
          }
        }

        Spacer(Modifier.height(10.dp))
        OskhetriTextField(
          value = amountText,
          onValueChange = { amountText = it },
          label = "Amount (INR ₹)",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          testTag = "khata_amount_input",
        )

        if (entryType == KhataEntryType.PAYMENT && (activeCustomer?.khataBalancePaise ?: 0L) > 0L) {
          Spacer(Modifier.height(6.dp))
          val bal = activeCustomer!!.khataBalancePaise
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = false,
              onClick = { amountText = (bal / 100.0).toString() },
              label = { Text("Full Settle (${formatInr(bal)})") },
            )
            FilterChip(
              selected = false,
              onClick = { amountText = ((bal / 2) / 100.0).toString() },
              label = { Text("50% Partial") },
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("CASH", "UPI", "BANK").forEach { mode ->
              FilterChip(selected = paymentMode == mode, onClick = { paymentMode = mode }, label = { Text(mode) })
            }
          }
        }

        if (entryType == KhataEntryType.CREDIT) {
          Spacer(Modifier.height(8.dp))
          Text("Set / Update Due Date", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "+7d", 15 to "+15d", 30 to "+30d", null to "Keep").forEach { (days, lbl) ->
              FilterChip(
                selected = selectedDueOffsetDays == days,
                onClick = { selectedDueOffsetDays = days },
                label = { Text(lbl) },
              )
            }
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = enforceLimit, onCheckedChange = { enforceLimit = it })
            Text("Enforce customer credit limit", style = MaterialTheme.typography.bodySmall)
          }
        }

        Spacer(Modifier.height(8.dp))
        OskhetriTextField(
          value = itemsSummary,
          onValueChange = { itemsSummary = it },
          label = if (entryType == KhataEntryType.CREDIT) "Items / Ration Summary" else "Settlement Notes",
          placeholder = "Atta 5kg, Oil 1L / Partial cash paid",
        )
        Spacer(Modifier.height(10.dp))
        OskhetriButton(
          text = if (entryType == KhataEntryType.CREDIT) "Record Khata Credit" else "Record Settlement",
          onClick = {
            val paise = KiranaMoney.parseRupeesToPaise(amountText) ?: 0L
            val dueMillis = selectedDueOffsetDays?.let { System.currentTimeMillis() + it * DAY_MS }
            onRecordKhataEntry(
              activeCustomerId,
              entryType,
              paise,
              if (entryType == KhataEntryType.CREDIT) "KHATA" else paymentMode,
              itemsSummary,
              dueMillis,
              notes,
              enforceLimit,
            )
            amountText = ""
            itemsSummary = ""
            notes = ""
          },
          modifier = Modifier.fillMaxWidth(),
          testTag = "khata_submit_button",
        )
      }

      // Customer Accounts & Statements
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = filterMode == "ALL", onClick = { filterMode = "ALL" }, label = { Text("All (${workspaceData.customers.size})") })
        FilterChip(selected = filterMode == "DUE", onClick = { filterMode = "DUE" }, label = { Text("With Due") })
        FilterChip(selected = filterMode == "OVERDUE", onClick = { filterMode = "OVERDUE" }, label = { Text("Overdue (${overdueCustomers.size})") })
      }

      filteredCustomers.forEach { cust ->
        val isOver = cust.khataBalancePaise > 0L && cust.dueDateMillis != null && cust.dueDateMillis < now
        OskhetriCard(onClick = { statementCustomer = cust }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cust.name, style = MaterialTheme.typography.titleMedium)
                if (isOver) OskhetriStatusBadge(text = "OVERDUE", highlighted = true)
              }
              Text(
                "+91 ${cust.phone} • Limit: ${formatInr(cust.creditLimitPaise)}" +
                  (cust.dueDateMillis?.let { " • Due ${formatTimestamp(it)}" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(formatInr(cust.khataBalancePaise), style = MaterialTheme.typography.titleMedium, color = OskhetriColors.Emerald)
              Text("Tap for Statement", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
            }
          }
        }
      }
    }
  }

  statementCustomer?.let { cust ->
    CustomerLedgerDialog(
      shop = workspaceData.activeShop,
      customer = cust,
      loadLedger = loadCustomerLedger,
      verifyReconciliation = verifyReconciliation,
      onShareReminder = {
        val msg = "Namaste ${cust.name}, reminder from ${workspaceData.activeShop?.name ?: "OSKHETRI"}: " +
          "Your Khata balance is ${formatInr(cust.khataBalancePaise)}."
        val intent = Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, msg)
        }
        context.startActivity(Intent.createChooser(intent, "Send Khata Reminder"))
      },
      onShowNotice = onShowNotice,
      onDismiss = { statementCustomer = null },
    )
  }
}

@Composable
private fun CustomerLedgerDialog(
  shop: ShopEntity?,
  customer: CustomerEntity,
  loadLedger: suspend (String) -> List<KhataLedgerEntryEntity>,
  verifyReconciliation: suspend (String) -> Result<KhataReconciliationReport>,
  onShareReminder: () -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var ledger by remember(customer.id) { mutableStateOf<List<KhataLedgerEntryEntity>>(emptyList()) }
  var report by remember(customer.id) { mutableStateOf<KhataReconciliationReport?>(null) }

  LaunchedEffect(customer.id) {
    ledger = loadLedger(customer.id)
    report = verifyReconciliation(customer.id).getOrNull()
  }

  val pdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          KiranaPdfExporter.writeKhataStatementPdf(stream, shop, customer, ledger)
        }
      }.onSuccess {
        onShowNotice("Exported Khata statement PDF for ${customer.name}.", NoticeTone.SUCCESS)
      }.onFailure {
        onShowNotice(it.message ?: "PDF export failed.", NoticeTone.ERROR)
      }
    }
  }

  OskhetriDialog(
    title = "${customer.name} — Khata Ledger",
    onDismiss = onDismiss,
    confirmLabel = "Close",
    onConfirm = onDismiss,
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      report?.let { r ->
        OskhetriNotificationBanner(
          message = if (r.isReconciled) {
            "Reconciled (${r.entryCount} entries): Credits ${formatInr(r.totalCreditsPaise)} - Settled ${formatInr(r.totalPaymentsPaise)} = ${formatInr(r.storedBalancePaise)}"
          } else {
            "Discrepancy detected: Ledger ${formatInr(r.ledgerCalculatedPaise)} vs Balance ${formatInr(r.storedBalancePaise)}"
          },
          tone = if (r.isReconciled) NoticeTone.SUCCESS else NoticeTone.WARNING,
        )
      }

      if (ledger.isEmpty()) {
        Text("No itemized Khata entries recorded yet.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      } else {
        ledger.forEach { entry ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "${entry.entryType} • ${entry.billNumber ?: "Ledger"}",
                style = MaterialTheme.typography.labelMedium,
              )
              Text(
                text = entry.itemsSummary.ifBlank { entry.notes },
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              Text(
                text = formatTimestamp(entry.createdAt),
                style = MaterialTheme.typography.labelSmall,
                color = OskhetriColors.NeutralGrey,
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(formatInr(entry.amountPaise), style = MaterialTheme.typography.titleSmall)
              Text("Bal ${formatInr(entry.balanceAfterPaise)}", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.Emerald)
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Export PDF",
          onClick = { pdfLauncher.launch("khata-${customer.name.replace(" ", "_")}.pdf") },
          leadingIcon = Icons.Outlined.Download,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
        OskhetriButton(
          text = "Remind",
          onClick = onShareReminder,
          leadingIcon = Icons.Outlined.Share,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}
