package com.example.ui.screens.comms

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.comms.WhatsAppIntentHelper
import com.example.core.money.KiranaMoney
import com.example.core.printing.KiranaPdfExporter
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.WhatsAppDeliveryStatus
import com.example.data.local.WhatsAppDispatchChannel
import com.example.data.local.WhatsAppMessageCategory
import com.example.data.local.WhatsAppTemplateEntity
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
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors
import com.example.ui.viewmodel.TenantWorkspaceData
import kotlinx.coroutines.launch

@Composable
fun WhatsAppCommandCenterScreen(
  workspaceData: TenantWorkspaceData,
  initialCustomerId: String? = null,
  initialSupplierId: String? = null,
  loadBillItems: suspend (String) -> List<SaleBillItemEntity>,
  loadCustomerLedger: suspend (String) -> List<KhataLedgerEntryEntity>,
  onSaveTemplate: (
    category: WhatsAppMessageCategory,
    title: String,
    bodyTemplate: String,
    isQuickReply: Boolean,
    existingId: String?,
  ) -> Unit,
  onDeleteTemplate: (String) -> Unit,
  onDispatchMessage: suspend (
    recipientType: String,
    recipientId: String?,
    recipientName: String,
    recipientPhone: String,
    consentVerified: Boolean,
    merchantApproved: Boolean,
    category: WhatsAppMessageCategory,
    messageBody: String,
    channel: WhatsAppDispatchChannel,
    attachmentLabel: String,
  ) -> Result<com.example.data.local.WhatsAppMessageLogEntity>,
  onShowNotice: (String, NoticeTone) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val shop = workspaceData.activeShop
  val shopName = shop?.name ?: "OSKHETRI Kirana"

  var activeTab by rememberSaveable { mutableStateOf("COMPOSE") }
  var targetType by rememberSaveable { mutableStateOf(if (initialSupplierId != null) "SUPPLIER" else "CUSTOMER") }
  var selectedCategory by rememberSaveable { mutableStateOf(WhatsAppMessageCategory.PAYMENT_REMINDER) }
  var selectedCustomerId by rememberSaveable { mutableStateOf(initialCustomerId ?: workspaceData.customers.firstOrNull()?.id.orEmpty()) }
  var selectedSupplierId by rememberSaveable { mutableStateOf(initialSupplierId ?: workspaceData.suppliers.firstOrNull()?.id.orEmpty()) }
  var selectedBillId by rememberSaveable { mutableStateOf(workspaceData.saleBills.firstOrNull()?.id.orEmpty()) }
  var selectedPoId by rememberSaveable { mutableStateOf(workspaceData.purchaseOrders.firstOrNull()?.id.orEmpty()) }
  var draftMessage by rememberSaveable { mutableStateOf("") }
  var merchantApproved by remember { mutableStateOf(false) }
  var showTemplateDialog by remember { mutableStateOf(false) }

  LaunchedEffect(initialCustomerId, initialSupplierId) {
    if (!initialSupplierId.isNullOrBlank()) {
      targetType = "SUPPLIER"
      selectedSupplierId = initialSupplierId
      if (selectedCategory.isCustomerTarget) {
        selectedCategory = WhatsAppMessageCategory.SUPPLIER_PO
      }
    } else if (!initialCustomerId.isNullOrBlank()) {
      targetType = "CUSTOMER"
      selectedCustomerId = initialCustomerId
      if (!selectedCategory.isCustomerTarget) {
        selectedCategory = WhatsAppMessageCategory.PAYMENT_REMINDER
      }
    }
  }

  val effectiveCustomer = workspaceData.customers.firstOrNull { it.id == selectedCustomerId }
    ?: workspaceData.customers.firstOrNull()
  val effectiveSupplier = workspaceData.suppliers.firstOrNull { it.id == selectedSupplierId }
    ?: workspaceData.suppliers.firstOrNull()
  val effectiveBill = workspaceData.saleBills.firstOrNull {
    it.id == selectedBillId || (effectiveCustomer != null && it.customerId == effectiveCustomer.id)
  } ?: workspaceData.saleBills.firstOrNull()
  val effectivePo = workspaceData.purchaseOrders.firstOrNull {
    it.id == selectedPoId || (effectiveSupplier != null && it.supplierId == effectiveSupplier.id)
  } ?: workspaceData.purchaseOrders.firstOrNull()

  val customerCategories = remember { WhatsAppMessageCategory.entries.filter { it.isCustomerTarget } }
  val supplierCategories = remember { WhatsAppMessageCategory.entries.filter { !it.isCustomerTarget || it == WhatsAppMessageCategory.QUICK_REPLY } }
  val visibleCategories = if (targetType == "CUSTOMER") customerCategories else supplierCategories

  val matchingTemplate = remember(workspaceData.whatsappTemplates, selectedCategory) {
    workspaceData.whatsappTemplates.firstOrNull { it.category == selectedCategory.name }
  }

  fun rebuildDraft(tplBody: String? = matchingTemplate?.bodyTemplate) {
    val raw = tplBody ?: when (selectedCategory) {
      WhatsAppMessageCategory.DIGITAL_BILL -> "Namaste {{customer_name}}, thank you for shopping at {{shop_name}}. Bill {{bill_number}} Total: {{bill_total}}."
      WhatsAppMessageCategory.PDF_INVOICE -> "Namaste {{customer_name}}, attached is your PDF invoice {{bill_number}} ({{bill_total}}) from {{shop_name}}."
      WhatsAppMessageCategory.KHATA_STATEMENT -> "Namaste {{customer_name}}, your Digital Khata balance at {{shop_name}} is {{balance}}. Statement attached."
      WhatsAppMessageCategory.PAYMENT_REMINDER -> "Namaste {{customer_name}}, polite reminder from {{shop_name}}: Khata balance {{balance}} is due."
      WhatsAppMessageCategory.SUPPLIER_PO -> "Namaste {{supplier_name}}, Purchase Order {{po_number}} from {{shop_name}} ({{bill_total}})."
      else -> "Namaste from {{shop_name}}!"
    }
    if (targetType == "CUSTOMER" && effectiveCustomer != null) {
      val billItemsText = effectiveBill?.let { b ->
        workspaceData.saleBillItems.filter { it.billId == b.id }
          .joinToString(", ") { "${it.productName} ${KiranaMoney.formatMilli(it.qtyMilli, it.unit)}" }
      }.orEmpty().ifBlank { "your regular groceries" }
      val offerCode = workspaceData.customerRewards
        .firstOrNull { it.customerId == effectiveCustomer.id && it.entryKind == "OFFER" && !it.isRedeemed }
        ?.offerCode.orEmpty().ifBlank { "KIRANA5" }
      draftMessage = raw
        .replace("{{customer_name}}", effectiveCustomer.name)
        .replace("{{shop_name}}", shopName)
        .replace("{{balance}}", formatRupeesAscii(effectiveCustomer.khataBalancePaise))
        .replace("{{upi_id}}", shop?.upiId?.ifBlank { "store counter" } ?: "store counter")
        .replace("{{bill_number}}", effectiveBill?.billNumber ?: "Recent Bill")
        .replace("{{bill_total}}", effectiveBill?.let { formatRupeesAscii(it.grandTotalPaise) } ?: "Rs.0.00")
        .replace("{{items}}", billItemsText)
        .replace("{{offer_code}}", offerCode)
    } else if (targetType == "SUPPLIER" && effectiveSupplier != null) {
      val poItemsText = effectivePo?.let { p ->
        workspaceData.purchaseOrderItems.filter { it.poId == p.id }
          .joinToString(", ") { "${it.productName} ${KiranaMoney.formatMilli(it.orderedQtyMilli, it.unit)}" }
      }.orEmpty().ifBlank { "assorted Kirana items" }
      val amt = effectivePo?.expectedTotalPaise ?: effectiveSupplier.outstandingDuePaise
      draftMessage = raw
        .replace("{{supplier_name}}", effectiveSupplier.name)
        .replace("{{shop_name}}", shopName)
        .replace("{{po_number}}", effectivePo?.poNumber ?: "PO-NEW")
        .replace("{{bill_total}}", formatRupeesAscii(amt))
        .replace("{{balance}}", formatRupeesAscii(effectiveSupplier.outstandingDuePaise))
        .replace("{{items}}", poItemsText)
    }
    merchantApproved = false
  }

  LaunchedEffect(targetType, selectedCategory, effectiveCustomer?.id, effectiveSupplier?.id, effectiveBill?.id, effectivePo?.id, workspaceData.whatsappTemplates.size) {
    rebuildDraft()
  }

  val optedInCount = workspaceData.customers.count { it.whatsappOptIn }
  val blockedOptOutCount = workspaceData.whatsappLogs.count { it.deliveryStatus == WhatsAppDeliveryStatus.BLOCKED_OPT_OUT.name }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      OskhetriMetricTile(
        label = "CONSENT OPT-IN",
        value = "$optedInCount/${workspaceData.customers.size}",
        caption = "Respecting customer opt-outs",
        icon = Icons.Outlined.ChatBubbleOutline,
        modifier = Modifier.weight(1f),
        accent = true,
      )
      OskhetriMetricTile(
        label = "DISPATCH HISTORY",
        value = workspaceData.whatsappLogs.size.toString(),
        caption = "$blockedOptOutCount blocked opt-outs",
        icon = Icons.Outlined.Send,
        modifier = Modifier.weight(1f),
      )
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(listOf("COMPOSE" to "Command Center", "TEMPLATES" to "Templates (${workspaceData.whatsappTemplates.size})", "HISTORY" to "History (${workspaceData.whatsappLogs.size})")) { (key, lbl) ->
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
      "COMPOSE" -> {
        OskhetriCard {
          Text("WhatsApp Business Command Center", style = MaterialTheme.typography.titleLarge)
          Spacer(Modifier.height(6.dp))
          Text(
            "Uses official WhatsApp deep links & Android Share with mandatory merchant approval. Never fakes confirmed delivery.",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
          Spacer(Modifier.height(10.dp))

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = targetType == "CUSTOMER",
              onClick = {
                targetType = "CUSTOMER"
                if (!selectedCategory.isCustomerTarget) selectedCategory = WhatsAppMessageCategory.PAYMENT_REMINDER
              },
              label = { Text("Customers (${workspaceData.customers.size})") },
            )
            FilterChip(
              selected = targetType == "SUPPLIER",
              onClick = {
                targetType = "SUPPLIER"
                if (selectedCategory.isCustomerTarget) selectedCategory = WhatsAppMessageCategory.SUPPLIER_PO
              },
              label = { Text("Suppliers (${workspaceData.suppliers.size})") },
            )
          }

          Spacer(Modifier.height(8.dp))
          Text("Message Purpose", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(visibleCategories) { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = OskhetriColors.EmeraldSubtle,
                  selectedLabelColor = OskhetriColors.Emerald,
                ),
              )
            }
          }

          Spacer(Modifier.height(8.dp))
          if (targetType == "CUSTOMER") {
            if (workspaceData.customers.isEmpty()) {
              OskhetriNotificationBanner("Add customers in Customers module to compose messages.", NoticeTone.INFO)
            } else {
              Text("Select Customer", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(workspaceData.customers, key = { it.id }) { cust ->
                  FilterChip(
                    selected = effectiveCustomer?.id == cust.id,
                    onClick = { selectedCustomerId = cust.id },
                    label = { Text("${cust.name}${if (!cust.whatsappOptIn) " (Opt-Out)" else ""}") },
                  )
                }
              }
              effectiveCustomer?.let { c ->
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  OskhetriStatusBadge(
                    text = if (c.whatsappOptIn) "WHATSAPP OPTED IN" else "OPTED OUT — BLOCKED",
                    highlighted = c.whatsappOptIn,
                  )
                  Text("+91 ${c.phone}", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
                }
                if (!c.whatsappOptIn) {
                  Spacer(Modifier.height(6.dp))
                  OskhetriNotificationBanner(
                    "${c.name} has opted out of WhatsApp communication. Sending is disabled to respect customer consent.",
                    NoticeTone.WARNING,
                  )
                }
              }
              if ((selectedCategory == WhatsAppMessageCategory.DIGITAL_BILL || selectedCategory == WhatsAppMessageCategory.PDF_INVOICE) && workspaceData.saleBills.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Attach Bill / Invoice", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(workspaceData.saleBills.take(8), key = { it.id }) { b ->
                    FilterChip(
                      selected = effectiveBill?.id == b.id,
                      onClick = { selectedBillId = b.id },
                      label = { Text("${b.billNumber} (${formatRupeesAscii(b.grandTotalPaise)})") },
                    )
                  }
                }
              }
            }
          } else {
            if (workspaceData.suppliers.isEmpty()) {
              OskhetriNotificationBanner("Add suppliers first to send POs & payment confirmations.", NoticeTone.INFO)
            } else {
              Text("Select Supplier", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(workspaceData.suppliers, key = { it.id }) { sup ->
                  FilterChip(
                    selected = effectiveSupplier?.id == sup.id,
                    onClick = { selectedSupplierId = sup.id },
                    label = { Text(sup.name) },
                  )
                }
              }
              if (selectedCategory == WhatsAppMessageCategory.SUPPLIER_PO && workspaceData.purchaseOrders.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Select Purchase Order", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  items(workspaceData.purchaseOrders.take(8), key = { it.id }) { po ->
                    FilterChip(
                      selected = effectivePo?.id == po.id,
                      onClick = { selectedPoId = po.id },
                      label = { Text(po.poNumber) },
                    )
                  }
                }
              }
            }
          }

          val quickReplies = workspaceData.whatsappTemplates.filter { it.isQuickReply }
          if (quickReplies.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Quick Replies", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(quickReplies, key = { it.id }) { qr ->
                FilterChip(
                  selected = false,
                  onClick = { rebuildDraft(qr.bodyTemplate) },
                  label = { Text(qr.title) },
                )
              }
            }
          }

          Spacer(Modifier.height(10.dp))
          OskhetriTextField(
            value = draftMessage,
            onValueChange = {
              draftMessage = it
              merchantApproved = false
            },
            label = "Editable Message Draft",
            singleLine = false,
            testTag = "whatsapp_draft_input",
          )

          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = merchantApproved,
              onCheckedChange = { merchantApproved = it },
            )
            Text(
              "I have reviewed this message and approve manual sending",
              style = MaterialTheme.typography.bodySmall,
            )
          }

          val recipientName = if (targetType == "CUSTOMER") effectiveCustomer?.name.orEmpty() else effectiveSupplier?.name.orEmpty()
          val recipientPhone = if (targetType == "CUSTOMER") effectiveCustomer?.phone.orEmpty() else effectiveSupplier?.phone.orEmpty()
          val recipientId = if (targetType == "CUSTOMER") effectiveCustomer?.id else effectiveSupplier?.id
          val consentOk = if (targetType == "CUSTOMER") (effectiveCustomer?.whatsappOptIn == true) else true
          val canDispatch = merchantApproved && draftMessage.isNotBlank() && recipientPhone.isNotBlank() && consentOk

          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OskhetriButton(
              text = "Open WhatsApp",
              onClick = {
                scope.launch {
                  onDispatchMessage(
                    targetType, recipientId, recipientName, recipientPhone, consentOk, merchantApproved,
                    selectedCategory, draftMessage, WhatsAppDispatchChannel.WHATSAPP_DEEP_LINK, "",
                  ).onSuccess {
                    runCatching {
                      context.startActivity(WhatsAppIntentHelper.buildWhatsAppDeepLinkIntent(recipientPhone, draftMessage))
                    }.onFailure {
                      context.startActivity(Intent.createChooser(WhatsAppIntentHelper.buildShareTextIntent(selectedCategory.label, draftMessage), "Share via WhatsApp"))
                    }
                    onShowNotice("Handed off to WhatsApp (delivery status: Unverified until confirmed).", NoticeTone.INFO)
                  }.onFailure {
                    onShowNotice(it.message ?: "Blocked.", NoticeTone.WARNING)
                  }
                }
              },
              enabled = canDispatch,
              leadingIcon = Icons.Outlined.Send,
              modifier = Modifier.weight(1f),
              testTag = "whatsapp_open_button",
            )
            val isPdfCategory = selectedCategory == WhatsAppMessageCategory.PDF_INVOICE || selectedCategory == WhatsAppMessageCategory.KHATA_STATEMENT
            OskhetriButton(
              text = if (isPdfCategory) "Share PDF" else "Share Text",
              onClick = {
                scope.launch {
                  val attachLabel = if (isPdfCategory) "${selectedCategory.label}.pdf" else ""
                  onDispatchMessage(
                    targetType, recipientId, recipientName, recipientPhone, consentOk, merchantApproved,
                    selectedCategory, draftMessage, WhatsAppDispatchChannel.ANDROID_SHARE_SHEET, attachLabel,
                  ).onSuccess {
                    if (selectedCategory == WhatsAppMessageCategory.PDF_INVOICE && effectiveBill != null) {
                      val items = loadBillItems(effectiveBill.id)
                      val pdf = KiranaPdfExporter.createTempBillPdfFile(context, shop, effectiveBill, items)
                      val share = WhatsAppIntentHelper.buildSharePdfIntent(context, pdf, "Invoice ${effectiveBill.billNumber}", draftMessage)
                      context.startActivity(Intent.createChooser(share, "Share PDF Invoice"))
                    } else if (selectedCategory == WhatsAppMessageCategory.KHATA_STATEMENT && effectiveCustomer != null) {
                      val ledger = loadCustomerLedger(effectiveCustomer.id)
                      val pdf = KiranaPdfExporter.createTempKhataPdfFile(context, shop, effectiveCustomer, ledger)
                      val share = WhatsAppIntentHelper.buildSharePdfIntent(context, pdf, "Khata ${effectiveCustomer.name}", draftMessage)
                      context.startActivity(Intent.createChooser(share, "Share Khata PDF"))
                    } else {
                      context.startActivity(Intent.createChooser(WhatsAppIntentHelper.buildShareTextIntent(selectedCategory.label, draftMessage), "Share Message"))
                    }
                    onShowNotice("Opened share sheet (delivery recorded as Unverified).", NoticeTone.INFO)
                  }.onFailure {
                    onShowNotice(it.message ?: "Share failed.", NoticeTone.WARNING)
                  }
                }
              },
              enabled = canDispatch,
              variant = OskhetriButtonVariant.OUTLINE,
              leadingIcon = if (isPdfCategory) Icons.Outlined.PictureAsPdf else Icons.Outlined.Share,
              modifier = Modifier.weight(1f),
            )
          }
        }

        OskhetriCard {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("WhatsApp Business Platform API Adapter", style = MaterialTheme.typography.titleSmall)
            OskhetriStatusBadge(text = "ADAPTER READY (OFFLINE)")
          }
          Spacer(Modifier.height(4.dp))
          Text(
            "Dedicated Business Cloud API adapter interface is decoupled from deep links so official webhook delivery confirmations can plug in without rewriting workflows.",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
      }

      "TEMPLATES" -> {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Message Templates & Quick Replies", style = MaterialTheme.typography.titleMedium)
          OskhetriButton(text = "New Template", onClick = { showTemplateDialog = true }, leadingIcon = Icons.Outlined.Add)
        }
        workspaceData.whatsappTemplates.forEach { tpl ->
          OskhetriCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(tpl.title, style = MaterialTheme.typography.titleSmall)
                  OskhetriStatusBadge(text = if (tpl.isQuickReply) "QUICK REPLY" else tpl.category, highlighted = tpl.isQuickReply)
                }
                Spacer(Modifier.height(4.dp))
                Text(tpl.bodyTemplate, style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
              }
              IconButton(onClick = { onDeleteTemplate(tpl.id) }) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete template")
              }
            }
          }
        }
      }

      "HISTORY" -> {
        if (workspaceData.whatsappLogs.isEmpty()) {
          OskhetriEmptyState(
            title = "No messages dispatched yet",
            subtitle = "Approved WhatsApp deep-links and PDF shares appear here with truthful delivery status.",
            icon = Icons.Outlined.ChatBubbleOutline,
          )
        } else {
          workspaceData.whatsappLogs.forEach { log ->
            OskhetriCard {
              Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${log.recipientName} (${log.recipientType})", style = MaterialTheme.typography.titleSmall)
                OskhetriStatusBadge(
                  text = when (log.deliveryStatus) {
                    WhatsAppDeliveryStatus.PROVIDER_CONFIRMED.name -> "DELIVERED (VERIFIED)"
                    WhatsAppDeliveryStatus.BLOCKED_OPT_OUT.name -> "BLOCKED OPT-OUT"
                    else -> "SENT TO APP (UNVERIFIED)"
                  },
                  highlighted = log.deliveryStatus == WhatsAppDeliveryStatus.PROVIDER_CONFIRMED.name,
                )
              }
              Text(
                "${log.category} • +91 ${log.recipientPhone} • ${formatTimestamp(log.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = OskhetriColors.NeutralGrey,
              )
              Spacer(Modifier.height(4.dp))
              HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              Spacer(Modifier.height(4.dp))
              Text(log.messageBody, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }
  }

  if (showTemplateDialog) {
    var tTitle by remember { mutableStateOf("") }
    var tBody by remember { mutableStateOf("") }
    var tCat by remember { mutableStateOf(WhatsAppMessageCategory.PROMOTION) }
    var tQuick by remember { mutableStateOf(false) }

    OskhetriDialog(
      title = "Create WhatsApp Template",
      onDismiss = { showTemplateDialog = false },
      confirmLabel = "Save Template",
      onConfirm = {
        onSaveTemplate(tCat, tTitle, tBody, tQuick, null)
        showTemplateDialog = false
      },
    ) {
      OskhetriTextField(value = tTitle, onValueChange = { tTitle = it }, label = "Template Title")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(WhatsAppMessageCategory.entries) { c ->
          FilterChip(selected = tCat == c, onClick = { tCat = c }, label = { Text(c.label) })
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = tQuick, onCheckedChange = { tQuick = it })
        Text("Pin as 1-Tap Quick Reply", style = MaterialTheme.typography.bodySmall)
      }
      OskhetriTextField(
        value = tBody,
        onValueChange = { tBody = it },
        label = "Body ({{customer_name}}, {{shop_name}}, {{balance}}, {{items}})",
        singleLine = false,
      )
    }
  }
}

private fun formatRupeesAscii(paise: Long): String {
  val bd = java.math.BigDecimal(paise).divide(java.math.BigDecimal(100), 2, java.math.RoundingMode.HALF_UP)
  return "Rs.${bd.toPlainString()}"
}
