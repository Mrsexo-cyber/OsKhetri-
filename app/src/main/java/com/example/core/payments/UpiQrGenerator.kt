package com.example.core.payments

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder

data class QrMatrix(
  val size: Int,
  val modules: BooleanArray,
)

object UpiQrGenerator {
  fun buildUpiUri(
    upiId: String,
    payeeName: String,
    amountPaise: Long,
    transactionNote: String,
    transactionRef: String,
  ): String {
    val cleanUpi = upiId.trim()
    require(cleanUpi.contains("@")) { "Configure Store UPI ID in Settings (e.g. kirana@okaxis)." }
    val rupees = BigDecimal(amountPaise.coerceAtLeast(0L))
      .divide(BigDecimal(100), 2, RoundingMode.HALF_UP)
      .toPlainString()
    val encName = URLEncoder.encode(payeeName.ifBlank { "OSKHETRI Store" }, "UTF-8")
    val encNote = URLEncoder.encode(transactionNote.ifBlank { "Kirana Bill Payment" }, "UTF-8")
    val encRef = URLEncoder.encode(transactionRef, "UTF-8")
    return "upi://pay?pa=$cleanUpi&pn=$encName&am=$rupees&cu=INR&tn=$encNote&tr=$encRef"
  }

  fun encodeQrMatrix(content: String, sizePx: Int = 256): QrMatrix {
    val hints = mapOf(
      EncodeHintType.MARGIN to 2,
      EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val w = bitMatrix.width
    val h = bitMatrix.height
    val modules = BooleanArray(w * h)
    for (y in 0 until h) {
      for (x in 0 until w) {
        modules[y * w + x] = bitMatrix.get(x, y)
      }
    }
    return QrMatrix(size = w, modules = modules)
  }

  fun renderQrBitmap(content: String, sizePx: Int = 420): Bitmap {
    val matrix = encodeQrMatrix(content, sizePx)
    val w = matrix.size
    val pixels = IntArray(w * w)
    val fg = Color.rgb(0x20, 0x25, 0x22) // OSKHETRI Graphite #202522
    val bg = Color.WHITE
    for (i in pixels.indices) {
      pixels[i] = if (matrix.modules[i]) fg else bg
    }
    return Bitmap.createBitmap(pixels, w, w, Bitmap.Config.ARGB_8888)
  }
}
