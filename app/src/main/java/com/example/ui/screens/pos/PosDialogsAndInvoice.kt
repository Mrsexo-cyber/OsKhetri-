package com.example.ui.screens.pos

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.money.KiranaMoney
import com.example.core.payments.UpiQrGenerator
import com.example.core.printing.EscPosTicketFormatter
import com.example.core.printing.KiranaPdfExporter
import com.example.core.printing.ThermalWidth
import com.example.data.local.BillStatus
import com.example.data.local.HeldBillEntity
import com.example.data.local.ProductEntity
import com.example.data.local.ProductVariantEntity
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.ShopEntity
import com.example.data.repository.PosCartLineInput
import com.example.ui.components.NoticeTone
import com.example.ui.components.OskhetriButton
import com.example.ui.components.OskhetriButtonVariant
import com.example.ui.components.OskhetriDialog
import com.example.ui.components.OskhetriNotificationBanner
import com.example.ui.components.OskhetriStatusBadge
import com.example.ui.components.OskhetriTextField
import com.example.ui.components.formatInr
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.OskhetriColors

@Composable
fun CartLineCustomizeDialog(
  line: PosCartLineInput,
  product: ProductEntity?,
  variants: List<ProductVariantEntity>,
  onDismiss: () -> Unit,
  onSave: (PosCartLineInput) -> Unit,
) {
  var selectedVariantId by remember { mutableStateOf(line.variantId) }
  var inputMode by remember {
    mutableStateOf(
      when {
        line.isRupeeMode -> "RUPEE"
        line.isLooseWeight -> "GRAMS"
        else -> "UNIT"
      },
    )
  }
  val activeVariant = variants.firstOrNull { it.id == selectedVariantId }
  val activeUnitPricePaise = activeVariant?.sellingPricePaise ?: product?.sellingPricePaise ?: line.unitPricePaise
  val activeCostPaise = activeVariant?.purchaseCostPaise ?: product?.purchaseCostPaise ?: line.purchaseCostPaise

  var qtyText by remember {
    mutableStateOf(
      when (inputMode) {
        "RUPEE" -> (KiranaMoney.lineGrossPaise(activeUnitPricePaise, line.qtyMilli) / 100.0).toString()
        "GRAMS" -> line.qtyMilli.toString()
        else -> (line.qtyMilli / 1000.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
      },
    )
  }
  var discountText by remember {
    mutableStateOf(if (line.discountPaise > 0L) (line.discountPaise / 100.0).toString() else "")
  }

  val computedMilli = when (inputMode) {
    "RUPEE" -> {
      val rupeePaise = KiranaMoney.parseRupeesToPaise(qtyText) ?: 0L
      KiranaMoney.quantityMilliForRupeeAmount(rupeePaise, activeUnitPricePaise)
    }
    "GRAMS" -> qtyText.trim().toLongOrNull()?.coerceAtLeast(1L) ?: 0L
    else -> KiranaMoney.parseQuantityToMilli(qtyText) ?: 0L
  }
  val discountPaise = KiranaMoney.parseRupeesToPaise(discountText) ?: 0L

  OskhetriDialog(
    title = "Configure ${line.productName}",
    onDismiss = onDismiss,
    confirmLabel = "Apply Line",
    confirmEnabled = computedMilli > 0L,
    onConfirm = {
      onSave(
        line.copy(
          variantId = activeVariant?.id,
          variantLabel = activeVariant?.variantName ?: line.variantLabel,
          unitPricePaise = activeUnitPricePaise,
          purchaseCostPaise = activeCostPaise,
          qtyMilli = computedMilli,
          discountPaise = discountPaise,
          isLooseWeight = inputMode == "GRAMS" || line.unit.lowercase() in setOf("kg", "l", "ltr"),
          isRupeeMode = inputMode == "RUPEE",
        ),
      )
    },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (variants.isNotEmpty()) {
        Text("Select Variant / Pack", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = selectedVariantId == null,
            onClick = { selectedVariantId = null },
            label = { Text("Base (${formatInr(product?.sellingPricePaise ?: line.unitPricePaise)})") },
          )
          variants.take(3).forEach { v ->
            FilterChip(
              selected = selectedVariantId == v.id,
              onClick = { selectedVariantId = v.id },
              label = { Text("${v.variantName} (${formatInr(v.sellingPricePaise)})") },
            )
          }
        }
      }

      Text("Quantity Entry Mode", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = inputMode == "UNIT", onClick = { inputMode = "UNIT" }, label = { Text("By ${line.unit}") })
        FilterChip(selected = inputMode == "GRAMS", onClick = { inputMode = "GRAMS" }, label = { Text("Grams / ml") })
        FilterChip(selected = inputMode == "RUPEE", onClick = { inputMode = "RUPEE" }, label = { Text("₹ Worth") })
      }

      OskhetriTextField(
        value = qtyText,
        onValueChange = { qtyText = it },
        label = when (inputMode) {
          "RUPEE" -> "Customer Asked For (₹ Amount)"
          "GRAMS" -> "Weight / Volume in Grams or ml (1000 = 1 ${line.unit})"
          else -> "Quantity (${line.unit})"
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        testTag = "pos_line_qty_input",
      )

      if (computedMilli > 0L) {
        OskhetriNotificationBanner(
          message = "Calculated: ${KiranaMoney.formatMilli(computedMilli, line.unit)} @ ${formatInr(activeUnitPricePaise)}/${line.unit} = ${formatInr(KiranaMoney.lineGrossPaise(activeUnitPricePaise, computedMilli))}",
          tone = NoticeTone.INFO,
        )
      }

      OskhetriTextField(
        value = discountText,
        onValueChange = { discountText = it },
        label = "Line Discount (₹)",
        placeholder = "0",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      )
    }
  }
}

@Composable
fun HeldBillsDialog(
  heldBills: List<HeldBillEntity>,
  onDismiss: () -> Unit,
  onResume: (HeldBillEntity) -> Unit,
  onDiscard: (String) -> Unit,
) {
  OskhetriDialog(
    title = "Held Counter Bills (${heldBills.size})",
    onDismiss = onDismiss,
    confirmLabel = "Close",
    onConfirm = onDismiss,
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (heldBills.isEmpty()) {
        Text("No bills currently on hold.", style = MaterialTheme.typography.bodyMedium, color = OskhetriColors.NeutralGrey)
      } else {
        heldBills.forEach { held ->
          Surface(
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(held.label, style = MaterialTheme.typography.titleSmall)
                OskhetriStatusBadge(text = formatInr(held.totalPaise), highlighted = true)
              }
              Text(
                "${held.customerName} • ${held.itemCount} item(s) • ${formatTimestamp(held.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = OskhetriColors.NeutralGrey,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OskhetriButton(
                  text = "Resume",
                  onClick = { onResume(held) },
                  modifier = Modifier.weight(1f),
                )
                OskhetriButton(
                  text = "Discard",
                  onClick = { onDiscard(held.id) },
                  variant = OskhetriButtonVariant.OUTLINE,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun UpiQrPaymentDialog(
  shop: ShopEntity?,
  amountPaise: Long,
  referenceNumber: String,
  onDismiss: () -> Unit,
) {
  val upiId = shop?.upiId?.trim().orEmpty()
  val uriResult = remember(upiId, shop?.name, amountPaise, referenceNumber) {
    runCatching {
      UpiQrGenerator.buildUpiUri(
        upiId = upiId,
        payeeName = shop?.name ?: "OSKHETRI Kirana",
        amountPaise = amountPaise,
        transactionNote = "Bill $referenceNumber",
        transactionRef = referenceNumber,
      )
    }
  }
  val qrBitmap = remember(uriResult) {
    uriResult.getOrNull()?.let { uri -> UpiQrGenerator.renderQrBitmap(uri, 420) }
  }

  OskhetriDialog(
    title = "UPI Collect QR",
    onDismiss = onDismiss,
    confirmLabel = "Done",
    onConfirm = onDismiss,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      if (qrBitmap != null) {
        Box(
          modifier = Modifier
            .size(210.dp)
            .background(OskhetriColors.WarmWhite)
            .border(1.dp, OskhetriColors.Border, MaterialTheme.shapes.small)
            .padding(10.dp),
          contentAlignment = Alignment.Center,
        ) {
          Image(
            bitmap = qrBitmap.asImageBitmap(),
            contentDescription = "UPI QR code for ${formatInr(amountPaise)}",
            modifier = Modifier.size(190.dp),
          )
        }
        Text(formatInr(amountPaise), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Payee: ${shop?.name ?: "Kirana"} ($upiId)", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text("Ref: $referenceNumber", style = MaterialTheme.typography.labelSmall, color = OskhetriColors.NeutralGrey)
      } else {
        OskhetriNotificationBanner(
          message = uriResult.exceptionOrNull()?.message ?: "Configure your Store UPI ID in Settings to generate live UPI QR codes.",
          tone = NoticeTone.WARNING,
        )
      }
    }
  }
}

@Composable
fun DigitalInvoiceDialog(
  shop: ShopEntity?,
  bill: SaleBillEntity,
  initialReceiptLanguage: AppLanguage = AppLanguage.EN,
  loadItems: suspend (String) -> List<SaleBillItemEntity>,
  onShowNotice: (String, NoticeTone) -> Unit,
  onOpenReturnDialog: (List<SaleBillItemEntity>) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var items by remember(bill.id) { mutableStateOf<List<SaleBillItemEntity>>(emptyList()) }
  var thermalWidth by remember { mutableStateOf(ThermalWidth.MM_58) }
  var receiptLang by remember(bill.id, initialReceiptLanguage) { mutableStateOf(initialReceiptLanguage) }
  var showUpiQr by remember { mutableStateOf(false) }

  LaunchedEffect(bill.id) {
    items = loadItems(bill.id)
  }

  val pdfSaveLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf"),
  ) { uri ->
    if (uri != null) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          KiranaPdfExporter.writeBillInvoicePdf(stream, shop, bill, items, receiptLang)
        }
      }.onSuccess {
        onShowNotice("Saved digital invoice PDF (${bill.billNumber}).", NoticeTone.SUCCESS)
      }.onFailure {
        onShowNotice(it.message ?: "PDF export failed.", NoticeTone.ERROR)
      }
    }
  }

  val ticketPreview = remember(shop, bill, items, thermalWidth, receiptLang) {
    EscPosTicketFormatter.buildReadableTicket(shop, bill, items, thermalWidth, receiptLang)
  }
  val escPosBytes = remember(shop, bill, items, thermalWidth, receiptLang) {
    EscPosTicketFormatter.buildEscPosBytes(shop, bill, items, thermalWidth, receiptLang)
  }

  OskhetriDialog(
    title = "Invoice ${bill.billNumber}",
    onDismiss = onDismiss,
    confirmLabel = "Close",
    onConfirm = onDismiss,
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(bill.customerName, style = MaterialTheme.typography.titleMedium)
          Text(
            "${bill.paymentMode} • ${formatTimestamp(bill.createdAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
        OskhetriStatusBadge(
          text = bill.status,
          highlighted = bill.status == BillStatus.COMPLETED.name,
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      items.forEach { item ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.productName + if (item.variantLabel.isNotBlank()) " (${item.variantLabel})" else "",
              style = MaterialTheme.typography.bodyMedium,
            )
            Text(
              text = "${KiranaMoney.formatMilli(item.qtyMilli, item.unit)} @ ${formatInr(item.unitPricePaise)} • GST ${item.gstBps / 100}%",
              style = MaterialTheme.typography.labelSmall,
              color = OskhetriColors.NeutralGrey,
            )
            if (item.returnedQtyMilli > 0L) {
              Text(
                text = "Returned: ${KiranaMoney.formatMilli(item.returnedQtyMilli, item.unit)}",
                style = MaterialTheme.typography.labelSmall,
                color = OskhetriColors.Emerald,
              )
            }
          }
          Text(formatInr(item.lineTotalPaise), style = MaterialTheme.typography.titleSmall)
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Taxable Value", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text(formatInr(bill.taxablePaise), style = MaterialTheme.typography.bodySmall)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("CGST + SGST", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
        Text("${formatInr(bill.cgstPaise)} + ${formatInr(bill.sgstPaise)}", style = MaterialTheme.typography.bodySmall)
      }
      if (bill.discountPaise > 0L) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Discount", style = MaterialTheme.typography.bodySmall, color = OskhetriColors.NeutralGrey)
          Text("-${formatInr(bill.discountPaise)}", style = MaterialTheme.typography.bodySmall)
        }
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("GRAND TOTAL", style = MaterialTheme.typography.titleMedium)
        Text(formatInr(bill.grandTotalPaise), style = MaterialTheme.typography.titleMedium, color = OskhetriColors.Emerald)
      }
      if (bill.cashChangePaise > 0L) {
        Text(
          "Cash Tendered: ${formatInr(bill.cashTenderedPaise)} • Change: ${formatInr(bill.cashChangePaise)}",
          style = MaterialTheme.typography.bodySmall,
          color = OskhetriColors.NeutralGrey,
        )
      }

      // Receipt Language & Thermal Roll Preview + Actions
      Text("Receipt Language", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(AppLanguage.entries) { lang ->
          FilterChip(
            selected = receiptLang == lang,
            onClick = { receiptLang = lang },
            label = { Text(lang.displayName) },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThermalWidth.entries.forEach { w ->
          FilterChip(
            selected = thermalWidth == w,
            onClick = { thermalWidth = w },
            label = { Text(w.label) },
          )
        }
      }
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(10.dp)) {
          Text(
            text = ticketPreview,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          )
          Text(
            text = "ESC/POS payload (${escPosBytes.size} bytes • ${receiptLang.englishName})",
            style = MaterialTheme.typography.labelSmall,
            color = OskhetriColors.NeutralGrey,
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Print",
          onClick = { KiranaPdfExporter.printBillViaSystem(context, shop, bill, items, receiptLang) },
          leadingIcon = Icons.Outlined.Print,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
        OskhetriButton(
          text = "PDF",
          onClick = { pdfSaveLauncher.launch("${bill.billNumber}.pdf") },
          leadingIcon = Icons.Outlined.Download,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OskhetriButton(
          text = "Share Ticket",
          onClick = {
            val intent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, ticketPreview)
            }
            context.startActivity(Intent.createChooser(intent, "Share Invoice"))
          },
          leadingIcon = Icons.Outlined.Share,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
        OskhetriButton(
          text = "UPI QR",
          onClick = { showUpiQr = true },
          leadingIcon = Icons.Outlined.QrCode2,
          variant = OskhetriButtonVariant.OUTLINE,
          modifier = Modifier.weight(1f),
        )
      }

      if (bill.status != BillStatus.RETURNED.name && items.any { it.qtyMilli > it.returnedQtyMilli }) {
        OskhetriButton(
          text = "Process Return / Refund",
          onClick = { onOpenReturnDialog(items) },
          leadingIcon = Icons.Outlined.Replay,
          variant = OskhetriButtonVariant.SECONDARY,
          modifier = Modifier.fillMaxWidth(),
          testTag = "invoice_return_button",
        )
      }
    }
  }

  if (showUpiQr) {
    UpiQrPaymentDialog(
      shop = shop,
      amountPaise = bill.grandTotalPaise,
      referenceNumber = bill.billNumber,
      onDismiss = { showUpiQr = false },
    )
  }
}

@Composable
fun ReturnBillDialog(
  bill: SaleBillEntity,
  items: List<SaleBillItemEntity>,
  onDismiss: () -> Unit,
  onConfirmReturn: (itemIdToReturnMilli: Map<String, Long>, refundMode: String, reason: String) -> Unit,
) {
  val returnInputs = remember {
    mutableStateMapOf<String, String>().apply {
      items.forEach { item ->
        val avail = (item.qtyMilli - item.returnedQtyMilli).coerceAtLeast(0L)
        put(item.id, if (avail > 0L) (avail / 1000.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } else "0")
      }
    }
  }
  var refundMode by remember {
    mutableStateOf(if (bill.khataAmountPaise > 0L && bill.customerId != null) "KHATA_ADJUST" else "CASH")
  }
  var reason by remember { mutableStateOf("Customer return") }

  OskhetriDialog(
    title = "Return / Refund (${bill.billNumber})",
    onDismiss = onDismiss,
    confirmLabel = "Confirm Return",
    onConfirm = {
      val map = items.mapNotNull { item ->
        val qtyMilli = KiranaMoney.parseQuantityToMilli(returnInputs[item.id].orEmpty()) ?: 0L
        val maxMilli = (item.qtyMilli - item.returnedQtyMilli).coerceAtLeast(0L)
        val bounded = qtyMilli.coerceAtMost(maxMilli)
        if (bounded > 0L) item.id to bounded else null
      }.toMap()
      onConfirmReturn(map, refundMode, reason)
    },
  ) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items.forEach { item ->
        val avail = (item.qtyMilli - item.returnedQtyMilli).coerceAtLeast(0L)
        if (avail > 0L) {
          OskhetriTextField(
            value = returnInputs[item.id].orEmpty(),
            onValueChange = { returnInputs[item.id] = it },
            label = "${item.productName} (Max ${KiranaMoney.formatMilli(avail, item.unit)})",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          )
        }
      }

      Text("Refund Mode", style = MaterialTheme.typography.labelMedium, color = OskhetriColors.NeutralGrey)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val modes = buildList {
          add("CASH")
          add("UPI")
          if (bill.customerId != null) add("KHATA_ADJUST")
        }
        modes.forEach { m ->
          FilterChip(selected = refundMode == m, onClick = { refundMode = m }, label = { Text(m) })
        }
      }

      OskhetriTextField(value = reason, onValueChange = { reason = it }, label = "Return Reason")
    }
  }
}
