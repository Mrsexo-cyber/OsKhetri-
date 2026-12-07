package com.example.ui.screens.purchases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payment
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
import com.example.data.analytics.AnalyticsAndGrowthEngine
import com.example.data.analytics.SupplierIntelligenceReport
import com.example.data.local.SupplierDeliveryStatus
import com.example.data.local.SupplierEntity
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriSearchBar
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import java.util.Locale

@Composable
fun SuppliersScreen(
  workspaceData: TenantWorkspaceData,
  onSaveSupplier: (name: String, phone: String, gstin: String, city: String, termsDays: String, notes: String, existingId: String?) -> Unit,
  onRecordSupplierPayment: (supplierId: String, amountRupees: String, paymentMode: String, invoiceId: String?, notes: String) -> Unit,
  onUpdatePoDeliveryStatus: (poId: String, status: SupplierDeliveryStatus) -> Unit,
  onOpenWhatsAppForSupplier: (String) -> Unit,
) {
  var activeTab by rememberSaveable { mutableStateOf("DIRECTORY") }
  var query by rememberSaveable { mutableStateOf("") }
  var showSupplierDialog by remember { mutableStateOf(false) }
  var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
  var payingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
  var inspectingReport by remember { mutableStateOf<SupplierIntelligenceReport?>(null) }

  val (reports, priceComparisons) = remember(
    workspaceData.suppliers,
    workspaceData.purchaseOrders,
    workspaceData.purchaseInvoices,
    workspaceData.supplierPayments,
    workspaceData.products,
    workspaceData.purchaseInvoiceItems,
  ) {
    AnalyticsAndGrowthEngine.computeSupplierReports(
      suppliers = workspaceData.suppliers,
      purchaseOrders = workspaceData.purchaseOrders,
      purchaseInvoices = workspaceData.purchaseInvoices,
      supplierPayments = workspaceData.supplierPayments,
      products = workspaceData.products,
      purchaseInvoiceItems = workspaceData.purchaseInvoiceItems,
    )
  }

  val filteredReports = remember(reports, query) {
    reports.filter {
      query.isBlank() ||
        it.supplier.name.contains(query, ignoreCase = true) ||
        it.supplier.city.contains(query, ignoreCase = true) ||
        it.supplier.phone.contains(query)
    }
  }
  val totalDues = workspaceData.suppliers.sumOf { it.outstandingDuePaise }
  val activeInspected = inspectingReport?.let { cur ->
    reports.firstOrNull { it.supplier.id == cur.supplier.id }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "SUPPLIERS",
        value = workspaceData.suppliers.size.toString(),
        caption = "${workspaceData.purchaseOrders.size} POs tracked",
        icon = Icons.Outlined.LocalShipping,
        modifier = Modifier.weight(1f),
      )
      OskhetriMetricTile(
        label = "OUTSTANDING DUES",
        value = formatInr(totalDues),
        caption = "Payable ledger",
        icon = Icons.Outlined.Payment,
        modifier = Modifier.weight(1f),
        accent = true,
      )
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(
        listOf(
          "DIRECTORY" to "Directory & Ledgers",
          "PRICES" to "Price Compare (${priceComparisons.size})",
          "DELIVERIES" to "Deliveries (${workspaceData.purchaseOrders.size})",
        ),
      ) { (key, lbl) ->
        FilterChip(
          selected = activeTab == key,
          onClick = { activeTab = key },
          label = { Text(lbl) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OskhetriColors.EmeraldSubtle,
            selectedLabelColor = OskhetriColors.Emerald,
          ),
        )
      }
    }

    when (activeTab) {
      "DIRECTORY" -> {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Suppliers Directory", style = MaterialTheme.typography.titleLarge)
          OskhetriButton(
            text = "Add Supplier",
            onClick = {
              editingSupplier = null
              showSupplierDialog = true
            },
            leadingIcon = Icons.Outlined.Add,
            testTag = "add_supplier_button",
          )
        }

        OskhetriSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search supplier name, mobile, or city")

        if (filteredReports.isEmpty()) {
          OskhetriEmptyState(
            title = "No suppliers registered",
            subtitle = "Add distributors to track ledgers, performance, price comparison, and WhatsApp POs.",
            icon = Icons.Outlined.LocalShipping,
            actionLabel = "Add Supplier",
            onAction = {
              editingSupplier = null
              showSupplierDialog = true
            },
          )
        } else {
          filteredReports.forEach { rep ->
            val sup = rep.supplier
            OskhetriCard(onClick = { inspectingReport = rep }) {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                  Text(sup.name, style = MaterialTheme.typography.titleMedium)
                  Text(
                    "+91 ${sup.phone} • ${sup.city.ifBlank { "India" }} • Terms: ${sup.paymentTermsDays}d",
                    style = MaterialTheme.typography.bodySmall,
                    color = OskhetriColors.NeutralGrey,
                  )
                  Text(
                    "Bought: ${formatInr(rep.totalPurchasesPaise)} • Delivery Rate: ${String.format(Locale.US, "%.0f", rep.onTimeDeliveryRatePercent)}% • Reorder Items: ${rep.reorderSuggestions.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = OskhetriColors.NeutralGrey,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(formatInr(sup.outstandingDuePaise), style = MaterialTheme.typography.titleMedium, color = OskhetriColors.Emerald)
                  if (sup.outstandingDuePaise > 0L) {
                    OskhetriButton(
                      text = "Pay Due",
                      onClick = { payingSupplier = sup },
                      variant = OskhetriButtonVariant.OUTLINE,
                    )
                  } else {
                    Text("Tap for Ledger", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
                  }
                }
              }
            }
          }
        }
      }

      "PRICES" -> {
        if (priceComparisons.isEmpty()) {
          OskhetriEmptyState(
            title = "No purchase quotes yet",
            subtitle = "Receive supplier invoices to compare wholesale unit prices across distributors.",
          )
        } else {
          priceComparisons.forEach { comp ->
            OskhetriCard {
              Text(comp.productName, style = MaterialTheme.typography.titleMedium)
              Spacer(Modifier.height(6.dp))
              comp.quotes.forEach { q ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(q.supplierName, style = MaterialTheme.typography.bodySmall)
                    if (q.isBestPrice) OskhetriStatusBadge(text = "BEST PRICE", highlighted = true)
                  }
                  Text("${formatInr(q.latestUnitCostPaise)} / unit", style = MaterialTheme.typography.titleSmall)
                }
              }
            }
          }
        }
      }

      "DELIVERIES" -> {
        if (workspaceData.purchaseOrders.isEmpty()) {
          OskhetriEmptyState(title = "No Purchase Orders", subtitle = "Create POs in Purchases to track dispatch and delivery status.")
        } else {
          workspaceData.purchaseOrders.forEach { po ->
            OskhetriCard {
              Text("${po.poNumber} — ${po.supplierName}", style = MaterialTheme.typography.titleMedium)
              Text(
                "PO Status: ${po.status} • Delivery: ${po.deliveryStatus} • Est: ${formatInr(po.expectedTotalPaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              Spacer(Modifier.height(8.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SupplierDeliveryStatus.entries) { st ->
                  FilterChip(
                    selected = po.deliveryStatus == st.name,
                    onClick = { onUpdatePoDeliveryStatus(po.id, st) },
                    label = { Text(st.label) },
                  )
                }
              }
            }
          }
        }
        if (workspaceData.supplierPayments.isNotEmpty()) {
          Text("Recent Supplier Payments", style = MaterialTheme.typography.titleMedium)
          OskhetriDataTable(
            columns = listOf(TableColumn("Ref", 1.1f), TableColumn("Supplier", 1.5f), TableColumn("Mode", 0.8f), TableColumn("Amount", 1f)),
            rows = workspaceData.supplierPayments,
            rowCells = { p -> listOf(p.referenceNumber, p.supplierName, p.paymentMode, formatInr(p.amountPaise)) },
          )
        }
      }
    }
  }

  activeInspected?.let { rep ->
    val sup = rep.supplier
    OskhetriDialog(
      title = "${sup.name} — Supplier Ledger & Insights",
      onDismiss = { inspectingReport = null },
      confirmLabel = "Close",
      onConfirm = { inspectingReport = null },
    ) {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("+91 ${sup.phone} • GSTIN: ${sup.gstin.ifBlank { "N/A" }} • Terms: ${sup.paymentTermsDays} days", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text("Performance: ${rep.invoiceCount} invoice(s), ${rep.deliveredPoCount}/${rep.poCount} POs delivered (${String.format(Locale.US, "%.0f", rep.onTimeDeliveryRatePercent)}%)", style = MaterialTheme.typography.bodySmall)
        Text("Outstanding Payable: ${formatInr(sup.outstandingDuePaise)}", style = MaterialTheme.typography.titleMedium, color = OskhetriColors.Emerald)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OskhetriButton(
            text = "Edit Supplier",
            onClick = {
              editingSupplier = sup
              inspectingReport = null
              showSupplierDialog = true
            },
            variant = OskhetriButtonVariant.OUTLINE,
            modifier = Modifier.weight(1f),
          )
          OskhetriButton(
            text = "WhatsApp PO/Pay",
            onClick = {
              inspectingReport = null
              onOpenWhatsAppForSupplier(sup.id)
            },
            variant = OskhetriButtonVariant.OUTLINE,
            leadingIcon = Icons.Outlined.ChatBubbleOutline,
            modifier = Modifier.weight(1f),
          )
        }

        if (rep.reorderSuggestions.isNotEmpty()) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Text("Reorder List for ${sup.name}", style = MaterialTheme.typography.titleSmall)
          rep.reorderSuggestions.forEach { prod ->
            Text("• ${prod.name} (On hand: ${prod.stockQty} ${prod.unit})", style = MaterialTheme.typography.bodySmall)
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Text("Supplier Ledger (${rep.ledgerRows.size})", style = MaterialTheme.typography.titleSmall)
        if (rep.ledgerRows.isEmpty()) {
          Text("No purchase invoices or payments recorded yet.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        } else {
          rep.ledgerRows.take(12).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Column(Modifier.weight(1f)) {
                Text("${row.reference} • ${row.creditOrDebitLabel}", style = MaterialTheme.typography.labelMedium)
                Text(formatTimestamp(row.dateMillis), style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
              }
              Text(formatInr(row.amountPaise), style = MaterialTheme.typography.titleSmall)
            }
          }
        }
      }
    }
  }

  if (showSupplierDialog) {
    var sName by remember { mutableStateOf(editingSupplier?.name ?: "") }
    var sPhone by remember { mutableStateOf(editingSupplier?.phone ?: "") }
    var sGstin by remember { mutableStateOf(editingSupplier?.gstin ?: "") }
    var sCity by remember { mutableStateOf(editingSupplier?.city ?: "") }
    var sTerms by remember { mutableStateOf(editingSupplier?.paymentTermsDays?.toString() ?: "15") }
    var sNotes by remember { mutableStateOf(editingSupplier?.notes ?: "") }

    OskhetriDialog(
      title = if (editingSupplier == null) "Add Supplier" else "Edit ${editingSupplier?.name}",
      onDismiss = { showSupplierDialog = false },
      confirmLabel = "Save Supplier",
      onConfirm = {
        onSaveSupplier(sName, sPhone, sGstin, sCity, sTerms, sNotes, editingSupplier?.id)
        showSupplierDialog = false
      },
    ) {
      OskhetriTextField(value = sName, onValueChange = { sName = it }, label = "Supplier / Agency Name", testTag = "supplier_name_input")
      OskhetriTextField(value = sPhone, onValueChange = { sPhone = it }, label = "10-Digit Mobile", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), testTag = "supplier_phone_input")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = sCity, onValueChange = { sCity = it }, label = "City") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = sTerms, onValueChange = { sTerms = it }, label = "Credit Terms (days)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)) }
      }
      OskhetriTextField(value = sGstin, onValueChange = { sGstin = it }, label = "GSTIN (optional)")
      OskhetriTextField(value = sNotes, onValueChange = { sNotes = it }, label = "Notes")
    }
  }

  payingSupplier?.let { sup ->
    var payAmt by remember { mutableStateOf((sup.outstandingDuePaise / 100.0).toString()) }
    var payMode by remember { mutableStateOf("BANK") }
    var payNotes by remember { mutableStateOf("") }

    OskhetriDialog(
      title = "Pay ${sup.name}",
      onDismiss = { payingSupplier = null },
      confirmLabel = "Record Payment",
      onConfirm = {
        onRecordSupplierPayment(sup.id, payAmt, payMode, null, payNotes)
        payingSupplier = null
      },
    ) {
      Text("Outstanding Due: ${formatInr(sup.outstandingDuePaise)}", style = MaterialTheme.typography.titleSmall)
      OskhetriTextField(value = payAmt, onValueChange = { payAmt = it }, label = "Payment Amount (₹)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("BANK", "UPI", "CASH").forEach { m ->
          FilterChip(selected = payMode == m, onClick = { payMode = m }, label = { Text(m) })
        }
      }
      OskhetriTextField(value = payNotes, onValueChange = { payNotes = it }, label = "UTR / Cheque / Notes")
    }
  }
}
