package com.example.core.money

import java.math.BigDecimal
import java.math.RoundingMode

enum class DiscountType {
  FLAT_PAISE,
  PERCENT_BPS,
}

enum class TaxMode {
  EXCLUSIVE,
  INCLUSIVE,
}

data class MonetaryLineCalculation(
  val grossPaise: Long,
  val discountPaise: Long,
  val taxablePaise: Long,
  val gstPaise: Long,
  val cgstPaise: Long,
  val sgstPaise: Long,
  val totalPaise: Long,
)

data class BillTotalsCalculation(
  val subtotalBeforeDiscountPaise: Long,
  val lineDiscountsPaise: Long,
  val billDiscountPaise: Long,
  val totalTaxablePaise: Long,
  val totalGstPaise: Long,
  val totalCgstPaise: Long,
  val totalSgstPaise: Long,
  val grandTotalPaise: Long,
)

/**
 * Exact BigDecimal-backed integer money (paise) and loose-weight (milli-unit) arithmetic.
 * Zero IEEE-754 floating-point drift on billing, GST, discounts, change, and ledger balances.
 */
object KiranaMoney {
  const val MILLI_SCALE = 1000L
  private val HUNDRED = BigDecimal(100)
  private val MILLI_DEC = BigDecimal(MILLI_SCALE)
  private val TEN_THOUSAND = BigDecimal(10_000)

  fun parseRupeesToPaise(input: String): Long? {
    val clean = input.trim().replace(",", "").replace("₹", "")
    if (clean.isEmpty()) return null
    val bd = clean.toBigDecimalOrNull() ?: return null
    if (bd < BigDecimal.ZERO) return null
    return bd.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
  }

  fun parseSignedRupeesToPaise(input: String): Long? {
    val clean = input.trim().replace(",", "").replace("₹", "")
    if (clean.isEmpty()) return null
    val bd = clean.toBigDecimalOrNull() ?: return null
    return bd.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
  }

  fun parseQuantityToMilli(input: String): Long? {
    val clean = input.trim().replace(",", "")
    if (clean.isEmpty()) return null
    val bd = clean.toBigDecimalOrNull() ?: return null
    if (bd <= BigDecimal.ZERO) return null
    return bd.multiply(MILLI_DEC).setScale(0, RoundingMode.HALF_UP).longValueExact()
  }

  fun parseSignedQuantityToMilli(input: String): Long? {
    val clean = input.trim().replace(",", "")
    if (clean.isEmpty()) return null
    val bd = clean.toBigDecimalOrNull() ?: return null
    return bd.multiply(MILLI_DEC).setScale(0, RoundingMode.HALF_UP).longValueExact()
  }

  fun parsePercentToBps(input: String): Int {
    val clean = input.trim().replace("%", "")
    val bd = clean.toBigDecimalOrNull() ?: return 0
    return bd.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).toInt().coerceIn(0, 10_000)
  }

  fun milliToDouble(qtyMilli: Long): Double = qtyMilli.toDouble() / MILLI_SCALE.toDouble()

  fun doubleToMilli(qty: Double): Long =
    BigDecimal.valueOf(qty).multiply(MILLI_DEC).setScale(0, RoundingMode.HALF_UP).longValueExact()

  fun formatMilli(qtyMilli: Long, unit: String): String {
    val decimal = BigDecimal(qtyMilli).divide(MILLI_DEC, 3, RoundingMode.HALF_UP).stripTrailingZeros()
    val text = if (decimal.scale() <= 0) decimal.toPlainString() else decimal.toPlainString()
    return "$text $unit"
  }

  /**
   * Computes exact quantity in milli-units when a customer asks for "₹X worth" of a loose item.
   * Example: ₹50 Sugar @ ₹44/kg -> 1136 milli-kg (1.136 kg), exact payable 5000 paise.
   */
  fun quantityMilliForRupeeAmount(
    targetAmountPaise: Long,
    unitPricePaise: Long,
  ): Long {
    if (targetAmountPaise <= 0L || unitPricePaise <= 0L) return 0L
    return BigDecimal(targetAmountPaise)
      .multiply(MILLI_DEC)
      .divide(BigDecimal(unitPricePaise), 0, RoundingMode.HALF_UP)
      .longValueExact()
      .coerceAtLeast(1L)
  }

  /**
   * Gross line value in paise from unitPricePaise * (qtyMilli / 1000).
   */
  fun lineGrossPaise(unitPricePaise: Long, qtyMilli: Long): Long {
    if (unitPricePaise <= 0L || qtyMilli <= 0L) return 0L
    return BigDecimal(unitPricePaise)
      .multiply(BigDecimal(qtyMilli))
      .divide(MILLI_DEC, 0, RoundingMode.HALF_UP)
      .longValueExact()
  }

  /**
   * Calculates exact line breakdown for tax-exclusive or tax-inclusive pricing in integer paise.
   */
  fun calculateLine(
    unitPricePaise: Long,
    qtyMilli: Long,
    gstBps: Int,
    discountPaise: Long = 0L,
    taxMode: TaxMode = TaxMode.INCLUSIVE,
  ): MonetaryLineCalculation {
    val gross = lineGrossPaise(unitPricePaise, qtyMilli)
    val safeDiscount = discountPaise.coerceIn(0L, gross)
    val net = (gross - safeDiscount).coerceAtLeast(0L)
    val safeGstBps = gstBps.coerceIn(0, 5_000)

    if (safeGstBps == 0 || net == 0L) {
      return MonetaryLineCalculation(
        grossPaise = gross,
        discountPaise = safeDiscount,
        taxablePaise = net,
        gstPaise = 0L,
        cgstPaise = 0L,
        sgstPaise = 0L,
        totalPaise = net,
      )
    }

    val taxable: Long
    val gst: Long
    val total: Long

    when (taxMode) {
      TaxMode.EXCLUSIVE -> {
        taxable = net
        gst = BigDecimal(taxable)
          .multiply(BigDecimal(safeGstBps))
          .divide(TEN_THOUSAND, 0, RoundingMode.HALF_UP)
          .longValueExact()
        total = taxable + gst
      }
      TaxMode.INCLUSIVE -> {
        total = net
        val divisor = TEN_THOUSAND.add(BigDecimal(safeGstBps))
        taxable = BigDecimal(total)
          .multiply(TEN_THOUSAND)
          .divide(divisor, 0, RoundingMode.HALF_UP)
          .longValueExact()
        gst = total - taxable
      }
    }

    val cgst = gst / 2L
    val sgst = gst - cgst

    return MonetaryLineCalculation(
      grossPaise = gross,
      discountPaise = safeDiscount,
      taxablePaise = taxable,
      gstPaise = gst,
      cgstPaise = cgst,
      sgstPaise = sgst,
      totalPaise = total,
    )
  }

  fun calculateBillTotals(
    lines: List<MonetaryLineCalculation>,
    billDiscountType: DiscountType = DiscountType.FLAT_PAISE,
    billDiscountValue: Long = 0L,
  ): BillTotalsCalculation {
    val subtotal = lines.sumOf { it.grossPaise }
    val lineDiscounts = lines.sumOf { it.discountPaise }
    val rawAfterLineDiscount = lines.sumOf { it.totalPaise }
    val billDiscount = when (billDiscountType) {
      DiscountType.FLAT_PAISE -> billDiscountValue.coerceIn(0L, rawAfterLineDiscount)
      DiscountType.PERCENT_BPS -> BigDecimal(rawAfterLineDiscount)
        .multiply(BigDecimal(billDiscountValue.coerceIn(0L, 10_000L)))
        .divide(TEN_THOUSAND, 0, RoundingMode.HALF_UP)
        .longValueExact()
        .coerceIn(0L, rawAfterLineDiscount)
    }

    val grandTotal = (rawAfterLineDiscount - billDiscount).coerceAtLeast(0L)
    val totalGst = if (rawAfterLineDiscount == 0L) {
      0L
    } else if (billDiscount == 0L) {
      lines.sumOf { it.gstPaise }
    } else {
      BigDecimal(lines.sumOf { it.gstPaise })
        .multiply(BigDecimal(grandTotal))
        .divide(BigDecimal(rawAfterLineDiscount), 0, RoundingMode.HALF_UP)
        .longValueExact()
    }
    val cgst = totalGst / 2L
    val sgst = totalGst - cgst
    val taxable = (grandTotal - totalGst).coerceAtLeast(0L)

    return BillTotalsCalculation(
      subtotalBeforeDiscountPaise = subtotal,
      lineDiscountsPaise = lineDiscounts,
      billDiscountPaise = billDiscount,
      totalTaxablePaise = taxable,
      totalGstPaise = totalGst,
      totalCgstPaise = cgst,
      totalSgstPaise = sgst,
      grandTotalPaise = grandTotal,
    )
  }

  fun calculateCashChangePaise(totalPaise: Long, cashTenderedPaise: Long): Long =
    (cashTenderedPaise - totalPaise).coerceAtLeast(0L)
}
