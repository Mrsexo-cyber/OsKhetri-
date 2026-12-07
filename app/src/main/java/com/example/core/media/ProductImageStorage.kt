package com.example.core.media

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

object ProductImageStorage {
  fun copyPickedImageToInternal(context: Context, sourceUri: Uri): Result<String> = runCatching {
    val dir = File(context.filesDir, "product_images").apply {
      if (!exists()) mkdirs()
    }
    val dest = File(dir, "prod_${UUID.randomUUID()}.jpg")
    context.contentResolver.openInputStream(sourceUri)?.use { input ->
      dest.outputStream().use { output ->
        input.copyTo(output)
      }
    } ?: throw IllegalStateException("Could not read selected image.")
    dest.absolutePath
  }
}
