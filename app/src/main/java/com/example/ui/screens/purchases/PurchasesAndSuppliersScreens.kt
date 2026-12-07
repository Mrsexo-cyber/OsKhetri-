package com.example.ui.screens.purchases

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.money.KiranaMoney
import com.example.data.local.PurchaseOrderEntity
import com.example.data.local.PurchaseOrderStatus
import com.example.data.repository.PurchaseLineInput
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData

@Composable
fun PurchasesScreen(
  workspaceData: TenantWorkspaceData,
  onCreatePurchaseOrder: (supplierId: String, lines: List<PurchaseLineInput>, notes: String) -> Unit,
  onReceivePurchaseOrder: (po: PurchaseOrderEntity, invoiceNumber: String, paidPaise: Long, paymentMode: String) -> Unit,
  onRecordPurchaseInvoiceOrReturn: (
    supplierId: String,
    invoiceNumber: String,
    lines: List<PurchaseLineInput>,
    paidRupees: String,
    paymentMode: String,
    isReturn: Boolean,
    poId: String?,
    notes: String,
  ) -> Unit,
  onNavigateToSuppliers: () -> Unit,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  var activeTab by rememberSaveable { mutableStateOf("RECEIVE") }
  var selectedSupplierId by rememberSaveable { mutableStateOf(workspaceData.suppliers.firstOrNull()?.id.orEmpty()) }
  var invoiceNo by rememberSaveable { mutableStateOf("") }
  var isReturn by rememberSaveable { mutableStateOf(false) }
  var paidRupees by rememberSaveable { mutableStateOf("") }
  var paymentMode by rememberSaveable { mutableStateOf("BANK") }
  var notes by rememberSaveable { mutableStateOf("") }

  val draftLines = remember { mutableStateListOf<PurchaseLineInput>() }
  var pickedProductId by rememberSaveable { mutableStateOf(workspaceData.products.firstOrNull()?.id.orEmpty()) }
  var lineQtyText by rememberSaveable { mutableStateOf("10") }
  var lineCostText by rememberSaveable { mutableStateOf("") }
  var lineBatchText by rememberSaveable { mutableStateOf("") }

  val effectiveSupplierId = selectedSupplierId.ifEmpty { workspaceData.suppliers.firstOrNull()?.id.orEmpty() }
  val effectiveProduct = workspaceData.products.firstOrNull { it.id == pickedProductId } ?: workspaceData.products.firstOrNull()

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(
        listOf(
          "RECEIVE" to "Receive / Return",
          "PO" to "Purchase Orders (${workspaceData.purchaseOrders.size})",
          "HISTORY" to "History (${workspaceData.purchaseInvoices.size})",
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

    if (workspaceData.suppliers.isEmpty()) {
      OskhetriEmptyState(
        title = "Add a Supplier first",
        subtitle = "Create distributor / wholesaler accounts to record Purchase Orders, GST invoices, and supplier dues.",
        icon = Icons.Outlined.LocalShipping,
        actionLabel = "Go to Suppliers",
        onAction = onNavigateToSuppliers,
      )
    } else if (workspaceData.products.isEmpty()) {
      OskhetriEmptyState(
        title = "Add catalog products first",
        subtitle = "Purchase receiving updates product stock, cost prices, and FEFO batches.",
        icon = Icons.Outlined.ShoppingCart,
      )
    } else {
      when (activeTab) {
        "RECEIVE", "PO" -> {
          OskhetriCard {
            Text(
              if (activeTab == "PO") "Create Purchase Order (PO)"
              else if (isReturn) "Record Purchase Return"
              else "Receive Purchase Invoice",
              style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))

            if (activeTab == "RECEIVE") {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isReturn, onClick = { isReturn = false }, label = { Text("Purchase Receiving (+Stock)") })
                FilterChip(selected = isReturn, onClick = { isReturn = true }, label = { Text("Purchase Return (-Stock)") })
              }
              Spacer(Modifier.height(8.dp))
            }

            Text("Supplier", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(workspaceData.suppliers, key = { it.id }) { s ->
                FilterChip(
                  selected = effectiveSupplierId == s.id,
                  onClick = { selectedSupplierId = s.id },
                  label = { Text("${s.name} (Due ${formatInr(s.outstandingDuePaise)})") },
                )
              }
            }

            Spacer(Modifier.height(8.dp))
            Text("Add Line Item", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(workspaceData.products, key = { it.id }) { p ->
                FilterChip(
                  selected = effectiveProduct?.id == p.id,
                  onClick = {
                    pickedProductId = p.id
                    lineCostText = (p.purchaseCostPaise / 100.0).toString()
                  },
                  label = { Text(p.name) },
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Box(Modifier.weight(1f)) {
                OskhetriTextField(
                  value = lineQtyText,
                  onValueChange = { lineQtyText = it },
                  label = "Qty (${effectiveProduct?.unit ?: "pcs"})",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
              }
              Box(Modifier.weight(1f)) {
                OskhetriTextField(
                  value = lineCostText.ifBlank { (effectiveProduct?.purchaseCostPaise?.div(100.0) ?: 0.0).toString() },
                  onValueChange = { lineCostText = it },
                  label = "Unit Cost (₹)",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
              }
            }
            if (activeTab == "RECEIVE") {
              Spacer(Modifier.height(6.dp))
              OskhetriTextField(value = lineBatchText, onValueChange = { lineBatchText = it }, label = "Batch # (optional)")
            }
            Spacer(Modifier.height(8.dp))
            OskhetriButton(
              text = "Add Item to Draft (${draftLines.size})",
              onClick = {
                val prod = effectiveProduct ?: return@OskhetriButton
                val qtyMilli = KiranaMoney.parseQuantityToMilli(lineQtyText) ?: run {
                  onShowNotice("Enter positive quantity.", NoticeTone.ERROR)
                  return@OskhetriButton
                }
                val costPaise = KiranaMoney.parseRupeesToPaise(
                  lineCostText.ifBlank { (prod.purchaseCostPaise / 100.0).toString() },
                ) ?: prod.purchaseCostPaise
                draftLines += PurchaseLineInput(
                  productId = prod.id,
                  productName = prod.name,
                  unit = prod.unit,
                  qtyMilli = qtyMilli,
                  unitCostPaise = costPaise,
                  gstBps = prod.gstBps,
                  batchNumber = lineBatchText,
                )
                lineBatchText = ""
              },
              variant = OskhetriButtonVariant.OUTLINE,
              leadingIcon = Icons.Outlined.Add,
              modifier = Modifier.fillMaxWidth(),
            )

            if (draftLines.isNotEmpty()) {
              Spacer(Modifier.height(10.dp))
              draftLines.forEachIndexed { idx, line ->
                val lineEst = KiranaMoney.calculateLine(
                  line.unitCostPaise,
                  line.qtyMilli,
                  line.gstBps,
                  0L,
                  com.example.core.money.TaxMode.EXCLUSIVE,
                ).totalPaise
                Row(
                  Modifier.fillMaxWidth().padding(vertical = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(Modifier.weight(1f)) {
                    Text("${line.productName} • ${KiranaMoney.formatMilli(line.qtyMilli, line.unit)}", style = MaterialTheme.typography.titleSmall)
                    Text("Cost ${formatInr(line.unitCostPaise)} • +GST ${line.gstBps / 100}% = ${formatInr(lineEst)}", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
                  }
                  IconButton(onClick = { draftLines.removeAt(idx) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove line")
                  }
                }
              }

              Spacer(Modifier.height(8.dp))
              if (activeTab == "RECEIVE") {
                OskhetriTextField(value = invoiceNo, onValueChange = { invoiceNo = it }, label = "Supplier Invoice Number")
                Spacer(Modifier.height(8.dp))
                OskhetriTextField(
                  value = paidRupees,
                  onValueChange = { paidRupees = it },
                  label = "Paid Now (₹) — Remainder stays Supplier Due",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf("BANK", "UPI", "CASH", "CREDIT").forEach { m ->
                    FilterChip(selected = paymentMode == m, onClick = { paymentMode = m }, label = { Text(m) })
                  }
                }
              }
              OskhetriTextField(value = notes, onValueChange = { notes = it }, label = "Notes")
              Spacer(Modifier.height(10.dp))
              OskhetriButton(
                text = when {
                  activeTab == "PO" -> "Create Purchase Order"
                  isReturn -> "Save Purchase Return"
                  else -> "Receive Purchase & Update Stock"
                },
                onClick = {
                  if (activeTab == "PO") {
                    onCreatePurchaseOrder(effectiveSupplierId, draftLines.toList(), notes)
                  } else {
                    onRecordPurchaseInvoiceOrReturn(effectiveSupplierId, invoiceNo, draftLines.toList(), paidRupees, paymentMode, isReturn, null, notes)
                  }
                  draftLines.clear()
                  invoiceNo = ""
                  paidRupees = ""
                  notes = ""
                },
                leadingIcon = Icons.Outlined.ShoppingCart,
                modifier = Modifier.fillMaxWidth(),
                testTag = "purchase_submit_button",
              )
            }
          }

          if (activeTab == "PO" && workspaceData.purchaseOrders.isNotEmpty()) {
            Text("Purchase Orders", style = MaterialTheme.typography.titleMedium)
            workspaceData.purchaseOrders.forEach { po ->
              OskhetriCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                  Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      Text(po.poNumber, style = MaterialTheme.typography.titleMedium)
                      OskhetriStatusBadge(text = po.status, highlighted = po.status == PurchaseOrderStatus.RECEIVED.name)
                    }
                    Text(
                      "${po.supplierName} • Expected ${formatInr(po.expectedTotalPaise)} • ${formatTimestamp(po.createdAt)}",
                      style = MaterialTheme.typography.bodySmall,
                      color = OskhetriColors.NeutralGrey,
                    )
                  }
                  if (po.status != PurchaseOrderStatus.RECEIVED.name) {
                    OskhetriButton(
                      text = "Receive Stock",
                      onClick = { onReceivePurchaseOrder(po, "", 0L, "CREDIT") },
                      variant = OskhetriButtonVariant.OUTLINE,
                    )
                  }
                }
              }
            }
          }
        }
        "HISTORY" -> {
          if (workspaceData.purchaseInvoices.isEmpty()) {
            OskhetriEmptyState(title = "No purchase invoices yet", subtitle = "Received distributor invoices and returns appear here.")
          } else {
            OskhetriDataTable(
              columns = listOf(
                TableColumn("Invoice", 1.2f),
                TableColumn("Supplier", 1.4f),
                TableColumn("Total", 1f),
                TableColumn("Due", 0.9f),
              ),
              rows = workspaceData.purchaseInvoices,
              rowCells = { inv ->
                val due = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
                listOf(
                  inv.invoiceNumber + if (inv.isReturn) " (RET)" else "",
                  inv.supplierName,
                  formatInr(inv.totalPaise),
                  if (inv.isReturn) "CREDIT" else formatInr(due),
                )
              },
            )
          }
        }
      }
    }
  }
}
