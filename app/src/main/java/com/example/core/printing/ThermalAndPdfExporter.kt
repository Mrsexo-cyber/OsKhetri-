package com.example.core.printing

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.OskhetriI18n
import com.example.core.money.KiranaMoney
import com.example.data.local.CustomerEntity
import com.example.data.local.KhataLedgerEntryEntity
import com.example.data.local.SaleBillEntity
import com.example.data.local.SaleBillItemEntity
import com.example.data.local.ShopEntity
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ThermalWidth(val charsPerLine: Int, val label: String) {
  MM_58(32, "58mm Roll"),
  MM_80(48, "80mm Roll"),
}

object EscPosTicketFormatter {
  private val dateFormat = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault())

  fun formatMoneyAscii(paise: Long): String {
    val bd = BigDecimal(paise).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
    return "Rs.${bd.toPlainString()}"
  }

  fun buildReadableTicket(
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    width: ThermalWidth = ThermalWidth.MM_58,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ): String {
    val copy = OskhetriI18n.forLanguage(receiptLanguage)
    val w = width.charsPerLine
    val divider = "-".repeat(w)
    val sb = StringBuilder()

    fun center(text: String): String {
      val trimmed = text.take(w)
      val left = ((w - trimmed.length) / 2).coerceAtLeast(0)
      return " ".repeat(left) + trimmed
    }

    fun leftRight(left: String, right: String): String {
      val maxLeft = (w - right.length - 1).coerceAtLeast(4)
      val l = left.take(maxLeft)
      val spaces = (w - l.length - right.length).coerceAtLeast(1)
      return l + " ".repeat(spaces) + right
    }

    sb.appendLine(center(shop?.name?.uppercase() ?: "OSKHETRI KIRANA"))
    if (!shop?.city.isNullOrBlank()) {
      sb.appendLine(center("${shop?.city}, ${shop?.state}"))
    }
    if (!shop?.gstin.isNullOrBlank()) {
      sb.appendLine(center("GSTIN: ${shop?.gstin}"))
    }
    sb.appendLine(center(copy.receiptBillTitle))
    sb.appendLine(divider)
    sb.appendLine(leftRight("Bill: ${bill.billNumber}", bill.paymentMode))
    sb.appendLine(leftRight("${copy.receiptDate}:", dateFormat.format(Date(bill.createdAt))))
    sb.appendLine("${copy.receiptCustomer}: ${bill.customerName}".take(w))
    sb.appendLine(divider)

    for (item in items) {
      sb.appendLine(item.productName.take(w))
      val qtyStr = "${KiranaMoney.formatMilli(item.qtyMilli, item.unit)} x ${formatMoneyAscii(item.unitPricePaise)}"
      val amtStr = formatMoneyAscii(item.lineTotalPaise)
      sb.appendLine(leftRight("  $qtyStr", amtStr))
    }

    sb.appendLine(divider)
    sb.appendLine(leftRight(copy.receiptSubtotal, formatMoneyAscii(bill.subtotalPaise)))
    if (bill.discountPaise > 0L) {
      sb.appendLine(leftRight(copy.receiptDiscount, "-${formatMoneyAscii(bill.discountPaise)}"))
    }
    sb.appendLine(leftRight("Taxable", formatMoneyAscii(bill.taxablePaise)))
    sb.appendLine(leftRight(copy.receiptTax, formatMoneyAscii(bill.totalGstPaise)))
    sb.appendLine(divider)
    sb.appendLine(leftRight(copy.receiptTotal, formatMoneyAscii(bill.grandTotalPaise)))
    if (bill.cashTenderedPaise > 0L) {
      sb.appendLine(leftRight(copy.receiptPaid, formatMoneyAscii(bill.cashTenderedPaise)))
      sb.appendLine(leftRight("Change", formatMoneyAscii(bill.cashChangePaise)))
    }
    if (bill.khataAmountPaise > 0L) {
      sb.appendLine(leftRight(copy.receiptKhataAdded, formatMoneyAscii(bill.khataAmountPaise)))
    }
    sb.appendLine(divider)
    sb.appendLine(center(copy.receiptThankYou))
    sb.appendLine(center("Powered by OSKHETRI"))
    return sb.toString()
  }

  /**
   * Produces standard ESC/POS binary bytes (ESC @ init, left align, ticket text, feed & GS V partial cut).
   */
  fun buildEscPosBytes(
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    width: ThermalWidth = ThermalWidth.MM_58,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ): ByteArray {
    val init = byteArrayOf(0x1B, 0x40) // ESC @
    val alignLeft = byteArrayOf(0x1B, 0x61, 0x00)
    val charset = if (receiptLanguage == AppLanguage.EN) Charsets.US_ASCII else Charsets.UTF_8
    val body = buildReadableTicket(shop, bill, items, width, receiptLanguage).toByteArray(charset)
    val feedAndCut = byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00) // 3 feeds + GS V B 0
    return init + alignLeft + body + feedAndCut
  }
}

object KiranaPdfExporter {
  private val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

  fun writeBillInvoicePdf(
    outputStream: OutputStream,
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ) {
    val doc = PdfDocument()
    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = doc.startPage(pageInfo)
    val canvas = page.canvas
    drawBillInvoiceOnCanvas(canvas, shop, bill, items, receiptLanguage)
    doc.finishPage(page)
    doc.writeTo(outputStream)
    doc.close()
  }

  fun createTempBillPdfFile(
    context: Context,
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ): java.io.File {
    val dir = java.io.File(context.cacheDir, "shared_pdfs").apply { if (!exists()) mkdirs() }
    val outFile = java.io.File(dir, "${bill.billNumber}.pdf")
    outFile.outputStream().use { writeBillInvoicePdf(it, shop, bill, items, receiptLanguage) }
    return outFile
  }

  fun createTempKhataPdfFile(
    context: Context,
    shop: ShopEntity?,
    customer: CustomerEntity,
    entries: List<KhataLedgerEntryEntity>,
  ): java.io.File {
    val dir = java.io.File(context.cacheDir, "shared_pdfs").apply { if (!exists()) mkdirs() }
    val safeName = customer.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "customer" }
    val outFile = java.io.File(dir, "khata_$safeName.pdf")
    outFile.outputStream().use { writeKhataStatementPdf(it, shop, customer, entries) }
    return outFile
  }

  fun writeKhataStatementPdf(
    outputStream: OutputStream,
    shop: ShopEntity?,
    customer: CustomerEntity,
    entries: List<KhataLedgerEntryEntity>,
  ) {
    val doc = PdfDocument()
    var pageNumber = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
    var canvas = page.canvas

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(0x20, 0x25, 0x22)
      textSize = 18f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(0x77, 0x7F, 0x79)
      textSize = 11f
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(0x20, 0x25, 0x22)
      textSize = 10.5f
    }
    val boldPaint = Paint(bodyPaint).apply {
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val linePaint = Paint().apply {
      color = Color.rgb(0xE5, 0xE8, 0xE4)
      strokeWidth = 1f
    }

    var y = 48f
    canvas.drawText("${shop?.name ?: "OSKHETRI Kirana"} — Digital Khata Statement", 36f, y, titlePaint)
    y += 18f
    canvas.drawText("Store: ${shop?.shopCode ?: "--"} • ${shop?.city ?: ""}, ${shop?.state ?: ""}", 36f, y, subPaint)
    y += 16f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 20f

    canvas.drawText("Customer: ${customer.name} (+91 ${customer.phone})", 36f, y, boldPaint)
    y += 16f
    canvas.drawText(
      "Outstanding Due: ${EscPosTicketFormatter.formatMoneyAscii(customer.khataBalancePaise)}   |   " +
        "Credit Limit: ${EscPosTicketFormatter.formatMoneyAscii(customer.creditLimitPaise)}",
      36f,
      y,
      bodyPaint,
    )
    y += 15f
    val dueStr = customer.dueDateMillis?.let { dateFormat.format(Date(it)) } ?: "Not set"
    canvas.drawText("Due Date: $dueStr   |   Generated: ${dateFormat.format(Date())}", 36f, y, subPaint)
    y += 16f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 18f

    canvas.drawText("Date", 36f, y, boldPaint)
    canvas.drawText("Type / Ref", 150f, y, boldPaint)
    canvas.drawText("Items / Notes", 265f, y, boldPaint)
    canvas.drawText("Amount", 435f, y, boldPaint)
    canvas.drawText("Balance", 505f, y, boldPaint)
    y += 10f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 16f

    for (entry in entries) {
      if (y > 790f) {
        doc.finishPage(page)
        pageNumber++
        page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNumber).create())
        canvas = page.canvas
        y = 48f
      }
      canvas.drawText(dateFormat.format(Date(entry.createdAt)).take(18), 36f, y, bodyPaint)
      canvas.drawText((entry.billNumber ?: entry.entryType).take(16), 150f, y, bodyPaint)
      canvas.drawText(entry.itemsSummary.ifBlank { entry.notes }.take(28), 265f, y, bodyPaint)
      canvas.drawText(EscPosTicketFormatter.formatMoneyAscii(entry.amountPaise), 435f, y, bodyPaint)
      canvas.drawText(EscPosTicketFormatter.formatMoneyAscii(entry.balanceAfterPaise), 505f, y, bodyPaint)
      y += 18f
    }

    doc.finishPage(page)
    doc.writeTo(outputStream)
    doc.close()
  }

  fun printBillViaSystem(
    context: Context,
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter = object : PrintDocumentAdapter() {
      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?,
      ) {
        if (cancellationSignal?.isCanceled == true) {
          callback?.onLayoutCancelled()
          return
        }
        val info = PrintDocumentInfo.Builder("${bill.billNumber}.pdf")
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .setPageCount(1)
          .build()
        callback?.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?,
      ) {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        drawBillInvoiceOnCanvas(page.canvas, shop, bill, items, receiptLanguage)
        doc.finishPage(page)
        try {
          destination?.fileDescriptor?.let { fd ->
            FileOutputStream(fd).use { out -> doc.writeTo(out) }
          }
          callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
          callback?.onWriteFailed(e.message)
        } finally {
          doc.close()
        }
      }
    }
    printManager.print("OSKHETRI_${bill.billNumber}", adapter, PrintAttributes.Builder().build())
  }

  private fun drawBillInvoiceOnCanvas(
    canvas: Canvas,
    shop: ShopEntity?,
    bill: SaleBillEntity,
    items: List<SaleBillItemEntity>,
    receiptLanguage: AppLanguage = AppLanguage.EN,
  ) {
    val copy = OskhetriI18n.forLanguage(receiptLanguage)
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(0x20, 0x25, 0x22)
      textSize = 18f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.rgb(0x20, 0x25, 0x22)
      textSize = 11f
    }
    val boldPaint = Paint(bodyPaint).apply {
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = Paint(bodyPaint).apply { color = Color.rgb(0x77, 0x7F, 0x79) }
    val linePaint = Paint().apply { color = Color.rgb(0xE5, 0xE8, 0xE4); strokeWidth = 1f }

    var y = 48f
    canvas.drawText(shop?.name ?: "OSKHETRI Kirana Store", 36f, y, titlePaint)
    y += 18f
    canvas.drawText("${copy.receiptBillTitle} • ${bill.billNumber}", 36f, y, boldPaint)
    y += 15f
    if (!shop?.gstin.isNullOrBlank()) {
      canvas.drawText("GSTIN: ${shop?.gstin}", 36f, y, subPaint)
      y += 15f
    }
    canvas.drawText("${copy.receiptDate}: ${dateFormat.format(Date(bill.createdAt))}   |   ${copy.receiptCustomer}: ${bill.customerName}", 36f, y, subPaint)
    y += 14f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 18f

    canvas.drawText("Item", 36f, y, boldPaint)
    canvas.drawText("Qty", 260f, y, boldPaint)
    canvas.drawText("Rate", 340f, y, boldPaint)
    canvas.drawText("GST", 420f, y, boldPaint)
    canvas.drawText("Total", 495f, y, boldPaint)
    y += 10f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 16f

    for (item in items) {
      canvas.drawText(item.productName.take(32), 36f, y, bodyPaint)
      canvas.drawText(KiranaMoney.formatMilli(item.qtyMilli, item.unit), 260f, y, bodyPaint)
      canvas.drawText(EscPosTicketFormatter.formatMoneyAscii(item.unitPricePaise), 340f, y, bodyPaint)
      canvas.drawText("${item.gstBps / 100}%", 420f, y, bodyPaint)
      canvas.drawText(EscPosTicketFormatter.formatMoneyAscii(item.lineTotalPaise), 495f, y, bodyPaint)
      y += 18f
    }

    y += 6f
    canvas.drawLine(36f, y, 559f, y, linePaint)
    y += 18f
    canvas.drawText("${copy.receiptSubtotal}: ${EscPosTicketFormatter.formatMoneyAscii(bill.subtotalPaise)}", 340f, y, bodyPaint); y += 16f
    canvas.drawText("${copy.receiptDiscount}: -${EscPosTicketFormatter.formatMoneyAscii(bill.discountPaise)}", 340f, y, bodyPaint); y += 16f
    canvas.drawText("${copy.receiptTax}: ${EscPosTicketFormatter.formatMoneyAscii(bill.totalGstPaise)}", 340f, y, bodyPaint); y += 18f
    canvas.drawText("${copy.receiptTotal}: ${EscPosTicketFormatter.formatMoneyAscii(bill.grandTotalPaise)}", 340f, y, titlePaint); y += 18f
    canvas.drawText("${bill.paymentMode}   |   ${copy.receiptPaid}: ${EscPosTicketFormatter.formatMoneyAscii(bill.paidAmountPaise)}", 36f, y, boldPaint)
  }
}
