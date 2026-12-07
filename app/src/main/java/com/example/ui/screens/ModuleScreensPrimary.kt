package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.local.SyncStatus
import com.example.data.local.TransactionType
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDataTable
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.TableColumn
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.navigation.OskhetriRoute
import com.example.ui.theme.LayoutWidthClass
import com.example.ui.theme.LocalOskhetriTokens
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData

@Composable
fun HomeScreen(
  workspaceData: TenantWorkspaceData,
  isOnline: Boolean,
  onNavigate: (OskhetriRoute) -> Unit,
  onSyncNow: () -> Unit,
) {
  val tokens = LocalOskhetriTokens.current
  val netBillSales = workspaceData.saleBills.sumOf { (it.grandTotalPaise - it.returnedPaise).coerceAtLeast(0L) }
    .coerceAtLeast(workspaceData.transactions.filter { it.txType == TransactionType.SALE.name }.sumOf { it.amountPaise })
  val khataReceivable = workspaceData.customers.sumOf { it.khataBalancePaise }
  val now = System.currentTimeMillis()
  val overdueCount = workspaceData.customers.count { it.khataBalancePaise > 0L && it.dueDateMillis != null && it.dueDateMillis < now }
  val pendingSync = workspaceData.syncQueue.count {
    it.status == SyncStatus.PENDING.name || it.status == SyncStatus.FAILED.name || it.status == SyncStatus.CONFLICT.name
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(tokens.spaceLg),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = workspaceData.activeShop?.name ?: "Kirana Workspace",
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = "Store Code: ${workspaceData.activeShop?.shopCode ?: "--"} • ${workspaceData.activeShop?.city ?: ""}",
          style = MaterialTheme.typography.bodySmall,
          color = OskhetriColors.NeutralGrey,
        )
      }
      OskhetriStatusBadge(
        text = workspaceData.activeMembership?.roleName ?: "Owner",
        highlighted = true,
      )
    }

    val isWide = tokens.widthClass != LayoutWidthClass.COMPACT
    if (isWide) {
      Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
        OskhetriMetricTile(
          label = "COUNTER SALES",
          value = formatInr(netBillSales),
          caption = "${workspaceData.saleBills.size} POS bill(s)",
          icon = Icons.Outlined.ReceiptLong,
          modifier = Modifier.weight(1f),
          accent = true,
        )
        OskhetriMetricTile(
          label = "KHATA RECEIVABLE",
          value = formatInr(khataReceivable),
          caption = "${workspaceData.customers.size} accts • $overdueCount overdue",
          icon = Icons.Outlined.Book,
          modifier = Modifier.weight(1f),
        )
        OskhetriMetricTile(
          label = "ACTIVE SKUS",
          value = workspaceData.products.size.toString(),
          caption = "${workspaceData.products.count { it.stockQty <= it.reorderLevel }} low stock",
          icon = Icons.Outlined.Inventory2,
          modifier = Modifier.weight(1f),
        )
        OskhetriMetricTile(
          label = "OFFLINE QUEUE",
          value = pendingSync.toString(),
          caption = if (isOnline) "Ready to sync" else "Queued offline",
          icon = Icons.Outlined.CloudSync,
          modifier = Modifier.weight(1f),
          accent = pendingSync == 0,
        )
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
          OskhetriMetricTile(
            label = "COUNTER SALES",
            value = formatInr(netBillSales),
            caption = "${workspaceData.saleBills.size} POS bill(s)",
            icon = Icons.Outlined.ReceiptLong,
            modifier = Modifier.weight(1f),
            accent = true,
          )
          OskhetriMetricTile(
            label = "KHATA DUE",
            value = formatInr(khataReceivable),
            caption = "$overdueCount overdue",
            icon = Icons.Outlined.Book,
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spaceMd)) {
          OskhetriMetricTile(
            label = "PRODUCTS",
            value = workspaceData.products.size.toString(),
            caption = "${workspaceData.products.count { it.stockQty <= it.reorderLevel }} low stock",
            icon = Icons.Outlined.ShoppingBag,
            modifier = Modifier.weight(1f),
          )
          OskhetriMetricTile(
            label = "SYNC QUEUE",
            value = pendingSync.toString(),
            caption = if (isOnline) "Online" else "Offline",
            icon = Icons.Outlined.CloudSync,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    OskhetriCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Quick Counter Actions", style = MaterialTheme.typography.titleMedium)
          Text(
            "Jump directly into POS billing, Khata ledger, catalog, purchases, or queue sync.",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriButton(
          text = "Sync Queue",
          onClick = onSyncNow,
          variant = OskhetriButtonVariant.OUTLINE,
          leadingIcon = Icons.Outlined.CloudSync,
          testTag = "home_sync_button",
        )
      }
      Spacer(Modifier.height(12.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "POS Bill",
          onClick = { onNavigate(OskhetriRoute.BILLING) },
          modifier = Modifier.weight(1f),
          testTag = "home_quick_billing",
        )
        OskhetriButton(
          text = "Add Product",
          onClick = { onNavigate(OskhetriRoute.PRODUCTS) },
          variant = OskhetriButtonVariant.SECONDARY,
          modifier = Modifier.weight(1f),
          testTag = "home_quick_products",
        )
      }
      Spacer(Modifier.height(8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Digital Khata",
          onClick = { onNavigate(OskhetriRoute.KHATA) },
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
        OskhetriButton(
          text = "Purchases",
          onClick = { onNavigate(OskhetriRoute.PURCHASES) },
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }
    }

    if (workspaceData.auditEvents.isEmpty()) {
      OskhetriEmptyState(
        title = "No audit events yet",
        subtitle = "Store sign-ins, POS sales, Khata entries, stock movements, and purchases appear here.",
        icon = Icons.Outlined.Storefront,
      )
    } else {
      Text("Recent Audit Trail", style = MaterialTheme.typography.titleMedium)
      OskhetriDataTable(
        columns = listOf(
          TableColumn("Action", 1.2f),
          TableColumn("Summary", 2f),
          TableColumn("Time", 1f),
        ),
        rows = workspaceData.auditEvents.take(8),
        rowCells = { ev -> listOf(ev.action, ev.summary, formatTimestamp(ev.createdAt)) },
      )
    }
  }
}
