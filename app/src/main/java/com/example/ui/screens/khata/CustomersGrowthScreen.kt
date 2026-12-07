package com.example.ui.screens.khata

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
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.example.core.i18n.AppLanguage
import com.example.core.money.KiranaMoney
import com.example.data.analytics.AnalyticsAndGrowthEngine
import com.example.data.analytics.CustomerGrowthProfile
import com.example.data.local.CustomerEntity
import com.example.data.local.CustomerRewardOfferEntity
import com.example.data.local.CustomerSegment
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriCard
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriEmptyState
import com.example.ui.components.OskhetriMetricTile
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriSearchBar
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import java.util.Locale

private const val DAY_MS = 24L * 60L * 60L * 1000L

@Composable
fun CustomersScreen(
  workspaceData: TenantWorkspaceData,
  onSaveCustomerAccount: (
    name: String,
    phone: String,
    openingBalanceRupees: String,
    creditLimitRupees: String,
    dueDateMillis: Long?,
    whatsappOptIn: Boolean,
    notes: String,
    existingId: String?,
    preferredReceiptLanguage: String,
  ) -> Unit,
  onAdjustLoyaltyPoints: (customerId: String, pointsDelta: Int, reason: String) -> Unit,
  onCreateOffer: (customerId: String, title: String, offerCode: String, discountPercent: String, minSpendRupees: String) -> Unit,
  onRedeemOffer: (CustomerRewardOfferEntity) -> Unit,
  onOpenWhatsAppForCustomer: (String) -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }
  var selectedSegment by rememberSaveable { mutableStateOf("ALL") }
  var showEditDialog by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<CustomerEntity?>(null) }
  var inspectingProfile by remember { mutableStateOf<CustomerGrowthProfile?>(null) }

  val retention = remember(
    workspaceData.customers,
    workspaceData.saleBills,
    workspaceData.saleBillItems,
    workspaceData.customerRewards,
  ) {
    AnalyticsAndGrowthEngine.computeCustomerGrowth(
      customers = workspaceData.customers,
      saleBills = workspaceData.saleBills,
      saleBillItems = workspaceData.saleBillItems,
      rewardsAndOffers = workspaceData.customerRewards,
    )
  }

  val filtered = remember(retention.profiles, query, selectedSegment) {
    retention.profiles
      .filter { selectedSegment == "ALL" || it.segment.name == selectedSegment }
      .filter {
        query.isBlank() ||
          it.customer.name.contains(query, ignoreCase = true) ||
          it.customer.phone.contains(query)
      }
  }

  // Keep inspecting profile synchronized if DB updates
  val activeInspected = inspectingProfile?.let { p ->
    retention.profiles.firstOrNull { it.customer.id == p.customer.id }
  }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "REPEAT RATE",
        value = "${String.format(Locale.US, "%.0f", retention.repeatRatePercent)}%",
        caption = "${retention.repeatCustomersCount}/${retention.totalCustomers} repeat buyers",
        icon = Icons.Outlined.Group,
        modifier = Modifier.weight(1f),
        accent = true,
      )
      OskhetriMetricTile(
        label = "INACTIVE / AT-RISK",
        value = retention.inactiveCustomersCount.toString(),
        caption = "Points bal: ${retention.totalLoyaltyPointsOutstanding}",
        icon = Icons.Outlined.StarOutline,
        modifier = Modifier.weight(1f),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("Customer Growth Engine", style = MaterialTheme.typography.titleLarge)
        Text("Segmentation, repeat patterns, offers & loyalty", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      }
      OskhetriButton(
        text = "Add Customer",
        onClick = {
          editing = null
          showEditDialog = true
        },
        leadingIcon = Icons.Outlined.Add,
        testTag = "add_customer_button",
      )
    }

    OskhetriSearchBar(query = query, onQueryChange = { query = it }, placeholder = "Search customer name or phone")

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        FilterChip(
          selected = selectedSegment == "ALL",
          onClick = { selectedSegment = "ALL" },
          label = { Text("All (${retention.profiles.size})") },
        )
      }
      items(CustomerSegment.entries) { seg ->
        val count = retention.profiles.count { it.segment == seg }
        FilterChip(
          selected = selectedSegment == seg.name,
          onClick = { selectedSegment = seg.name },
          label = { Text("${seg.label} ($count)") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = OskhetriColors.EmeraldSubtle,
            selectedLabelColor = OskhetriColors.Emerald,
          ),
        )
      }
    }

    if (filtered.isEmpty()) {
      OskhetriEmptyState(
        title = "No matching customers",
        subtitle = "Add customers to track repeat purchases, loyalty points, inactive alerts, and targeted offers.",
        icon = Icons.Outlined.Group,
        actionLabel = "Add Customer",
        onAction = {
          editing = null
          showEditDialog = true
        },
      )
    } else {
      filtered.forEach { profile ->
        val c = profile.customer
        OskhetriCard(onClick = { inspectingProfile = profile }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.name, style = MaterialTheme.typography.titleMedium)
                OskhetriStatusBadge(
                  text = profile.segment.label,
                  highlighted = profile.segment == CustomerSegment.VIP || profile.segment == CustomerSegment.REPEAT,
                )
              }
              Text(
                "+91 ${c.phone} • ${profile.orderCount} order(s) • Spend ${formatInr(profile.totalSpendPaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              Text(
                "Loyalty: ${c.loyaltyPoints} pts • Offers: ${profile.activeOffers.size} • Khata: ${formatInr(c.khataBalancePaise)}",
                style = MaterialTheme.typography.labelSmall,
                color = OskhetriColors.Emerald,
              )
              if (profile.reorderSuggestions.isNotEmpty()) {
                Text(
                  "Reorder cues: ${profile.reorderSuggestions.joinToString(", ")}",
                  style = MaterialTheme.typography.labelSmall,
                  color = OskhetriColors.NeutralGrey,
                )
              }
            }
          }
        }
      }
    }
  }

  activeInspected?.let { prof ->
    CustomerGrowthDetailDialog(
      profile = prof,
      rewardEntries = workspaceData.customerRewards.filter { it.customerId == prof.customer.id },
      onEditAccount = {
        editing = prof.customer
        inspectingProfile = null
        showEditDialog = true
      },
      onAdjustPoints = { delta, reason -> onAdjustLoyaltyPoints(prof.customer.id, delta, reason) },
      onCreateOffer = { title, code, pct, minSpend -> onCreateOffer(prof.customer.id, title, code, pct, minSpend) },
      onRedeemOffer = onRedeemOffer,
      onOpenWhatsApp = {
        inspectingProfile = null
        onOpenWhatsAppForCustomer(prof.customer.id)
      },
      onDismiss = { inspectingProfile = null },
    )
  }

  if (showEditDialog) {
    CustomerAccountEditorDialog(
      existing = editing,
      onDismiss = { showEditDialog = false },
      onSave = { name, phone, opening, limit, dueMillis, wa, notes, receiptLang ->
        onSaveCustomerAccount(name, phone, opening, limit, dueMillis, wa, notes, editing?.id, receiptLang)
        showEditDialog = false
      },
    )
  }
}

@Composable
private fun CustomerGrowthDetailDialog(
  profile: CustomerGrowthProfile,
  rewardEntries: List<CustomerRewardOfferEntity>,
  onEditAccount: () -> Unit,
  onAdjustPoints: (Int, String) -> Unit,
  onCreateOffer: (String, String, String, String) -> Unit,
  onRedeemOffer: (CustomerRewardOfferEntity) -> Unit,
  onOpenWhatsApp: () -> Unit,
  onDismiss: () -> Unit,
) {
  val cust = profile.customer
  var offerTitle by remember { mutableStateOf("") }
  var offerCode by remember { mutableStateOf("") }
  var offerPct by remember { mutableStateOf("5") }
  var offerMin by remember { mutableStateOf("500") }

  OskhetriDialog(
    title = "${cust.name} — Customer 360",
    onDismiss = onDismiss,
    confirmLabel = "Done",
    onConfirm = onDismiss,
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        OskhetriStatusBadge(text = profile.segment.label, highlighted = true)
        Text("${cust.loyaltyPoints} Loyalty Pts", style = MaterialTheme.typography.titleSmall, color = OskhetriColors.Emerald)
      }
      Text(
        "Orders: ${profile.orderCount} • Spend: ${formatInr(profile.totalSpendPaise)} • Avg: ${formatInr(profile.averageBasketPaise)} • Receipt: ${AppLanguage.fromCode(cust.preferredReceiptLanguage).displayName}",
        style = MaterialTheme.typography.bodySmall,
      )
      if (profile.topPurchasedItems.isNotEmpty()) {
        Text("Repeat Favorites: ${profile.topPurchasedItems.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(text = "Edit Account", onClick = onEditAccount, variant = OskhetriButtonVariant.OUTLINE, leadingIcon = Icons.Outlined.Edit, modifier = Modifier.weight(1f))
        OskhetriButton(
          text = if (cust.whatsappOptIn) "WhatsApp" else "Opted Out",
          onClick = onOpenWhatsApp,
          enabled = cust.whatsappOptIn,
          variant = OskhetriButtonVariant.OUTLINE,
          leadingIcon = Icons.Outlined.ChatBubbleOutline,
          modifier = Modifier.weight(1f),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Text("Loyalty & Rewards", style = MaterialTheme.typography.titleSmall)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(text = "+10 Bonus Pts", onClick = { onAdjustPoints(10, "Merchant Appreciation Bonus") }, variant = OskhetriButtonVariant.OUTLINE, modifier = Modifier.weight(1f))
        OskhetriButton(text = "Redeem 10 Pts", onClick = { onAdjustPoints(-10, "Counter Loyalty Redemption") }, enabled = cust.loyaltyPoints >= 10, variant = OskhetriButtonVariant.OUTLINE, modifier = Modifier.weight(1f))
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Text("Create Customer-Specific Offer", style = MaterialTheme.typography.titleSmall)
      OskhetriTextField(value = offerTitle, onValueChange = { offerTitle = it }, label = "Offer Title", placeholder = "Monthly Ration 5% Off")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { OskhetriTextField(value = offerCode, onValueChange = { offerCode = it }, label = "Code (optional)") }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = offerPct, onValueChange = { offerPct = it }, label = "Discount %", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
        Box(Modifier.weight(1f)) { OskhetriTextField(value = offerMin, onValueChange = { offerMin = it }, label = "Min ₹", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
      }
      OskhetriButton(
        text = "Issue Personal Offer",
        onClick = {
          onCreateOffer(offerTitle.ifBlank { "VIP Member Discount" }, offerCode, offerPct, offerMin)
          offerTitle = ""
          offerCode = ""
        },
        leadingIcon = Icons.Outlined.CardGiftcard,
        modifier = Modifier.fillMaxWidth(),
      )

      val offers = rewardEntries.filter { it.entryKind == "OFFER" }
      if (offers.isNotEmpty()) {
        offers.forEach { off ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text("${off.offerCode}: ${off.title} (${off.discountPercentBps / 100}% off)", style = MaterialTheme.typography.bodySmall)
              Text("Min spend ${formatInr(off.minSpendPaise)}", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
            }
            if (off.isRedeemed) {
              OskhetriStatusBadge(text = "REDEEMED")
            } else {
              OskhetriButton(text = "Redeem", onClick = { onRedeemOffer(off) }, variant = OskhetriButtonVariant.GHOST)
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Text("Purchase History (${profile.purchaseBills.size})", style = MaterialTheme.typography.titleSmall)
      if (profile.purchaseBills.isEmpty()) {
        Text("No POS bills linked to this customer yet.", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
      } else {
        profile.purchaseBills.take(8).forEach { b ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${b.billNumber} (${b.paymentMode}) • ${formatTimestamp(b.createdAt)}", style = MaterialTheme.typography.bodySmall)
            Text(formatInr(b.grandTotalPaise), style = MaterialTheme.typography.titleSmall)
          }
        }
      }
    }
  }
}

@Composable
private fun CustomerAccountEditorDialog(
  existing: CustomerEntity?,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, Long?, Boolean, String, String) -> Unit,
) {
  var name by remember { mutableStateOf(existing?.name ?: "") }
  var phone by remember { mutableStateOf(existing?.phone ?: "") }
  var opening by remember { mutableStateOf(existing?.let { (it.openingBalancePaise / 100.0).toString() } ?: "0") }
  var limit by remember { mutableStateOf(existing?.let { (it.creditLimitPaise / 100.0).toString() } ?: "5000") }
  var dueDays by remember { mutableStateOf<Int?>(null) }
  var whatsappOptIn by remember { mutableStateOf(existing?.whatsappOptIn ?: true) }
  var receiptLang by remember { mutableStateOf(AppLanguage.fromCode(existing?.preferredReceiptLanguage)) }
  var notes by remember { mutableStateOf(existing?.notes ?: "") }

  OskhetriDialog(
    title = if (existing == null) "Add Khata Customer" else "Edit ${existing.name}",
    onDismiss = onDismiss,
    confirmLabel = "Save Customer",
    onConfirm = {
      val computedDue = dueDays?.let { System.currentTimeMillis() + it * DAY_MS } ?: existing?.dueDateMillis
      onSave(name, phone, opening, limit, computedDue, whatsappOptIn, notes, receiptLang.code)
    },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OskhetriTextField(value = name, onValueChange = { name = it }, label = "Full Name", testTag = "customer_name_input")
      OskhetriTextField(
        value = phone,
        onValueChange = { phone = it },
        label = "10-Digit Mobile",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        testTag = "customer_phone_input",
      )
      OskhetriTextField(
        value = opening,
        onValueChange = { opening = it },
        label = "Opening Carry-Forward Balance (₹)",
        enabled = existing == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      OskhetriTextField(
        value = limit,
        onValueChange = { limit = it },
        label = "Credit Limit (₹)",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
      Text("Payment Due Term", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(7 to "+7d", 15 to "+15d", 30 to "+30d", null to "None").forEach { (d, lbl) ->
          FilterChip(selected = dueDays == d, onClick = { dueDays = d }, label = { Text(lbl) })
        }
      }
      Text("Preferred Receipt Language", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AppLanguage.entries) { lang ->
          FilterChip(selected = receiptLang == lang, onClick = { receiptLang = lang }, label = { Text(lang.displayName) })
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("WhatsApp Opt-In Consent", style = MaterialTheme.typography.bodyMedium)
        Switch(checked = whatsappOptIn, onCheckedChange = { whatsappOptIn = it })
      }
      OskhetriTextField(value = notes, onValueChange = { notes = it }, label = "Notes / Address")
    }
  }
}
