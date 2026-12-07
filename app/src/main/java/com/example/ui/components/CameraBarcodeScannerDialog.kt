package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.OskhetriColors
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraBarcodeScannerDialog(
  title: String = "Scan Product Barcode",
  onBarcodeDetected: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }
  var manualCode by remember { mutableStateOf("") }
  var cameraError by remember { mutableStateOf<String?>(null) }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasPermission = granted
  }

  val handled = remember { AtomicBoolean(false) }
  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

  DisposableEffect(Unit) {
    onDispose { analysisExecutor.shutdown() }
  }

  OskhetriDialog(
    title = title,
    onDismiss = onDismiss,
    confirmLabel = "Use Code",
    confirmEnabled = manualCode.isNotBlank(),
    onConfirm = {
      if (manualCode.isNotBlank()) {
        onBarcodeDetected(manualCode.trim())
        onDismiss()
      }
    },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (!hasPermission) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.background,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().height(160.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              "Camera permission is required for live barcode scanning.",
              style = MaterialTheme.typography.bodySmall,
              color = OskhetriColors.NeutralGrey,
            )
            OskhetriButton(
              text = "Allow Camera",
              onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
              leadingIcon = Icons.Outlined.CameraAlt,
              variant = OskhetriButtonVariant.OUTLINE,
            )
          }
        }
      } else if (cameraError != null) {
        OskhetriNotificationBanner(
          message = "Camera preview unavailable ($cameraError). Use external HID scanner or type barcode below.",
          tone = NoticeTone.WARNING,
        )
      } else {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(MaterialTheme.shapes.small),
        ) {
          AndroidView(
            factory = { ctx ->
              val previewView = PreviewView(ctx)
              val providerFuture = ProcessCameraProvider.getInstance(ctx)
              providerFuture.addListener(
                {
                  runCatching {
                    val cameraProvider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                      it.surfaceProvider = previewView.surfaceProvider
                    }
                    val scanner = BarcodeScanning.getClient()
                    val analysis = ImageAnalysis.Builder()
                      .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                      .build()
                      .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                          val mediaImage = imageProxy.image
                          if (mediaImage != null && !handled.get()) {
                            val image = InputImage.fromMediaImage(
                              mediaImage,
                              imageProxy.imageInfo.rotationDegrees,
                            )
                            scanner.process(image)
                              .addOnSuccessListener { barcodes ->
                                val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                                if (!raw.isNullOrBlank() && handled.compareAndSet(false, true)) {
                                  onBarcodeDetected(raw.trim())
                                  onDismiss()
                                }
                              }
                              .addOnCompleteListener {
                                imageProxy.close()
                              }
                          } else {
                            imageProxy.close()
                          }
                        }
                      }
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                      lifecycleOwner,
                      CameraSelector.DEFAULT_BACK_CAMERA,
                      preview,
                      analysis,
                    )
                  }.onFailure { err ->
                    cameraError = err.message ?: "Camera unavailable"
                  }
                },
                ContextCompat.getMainExecutor(ctx),
              )
              previewView
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      OskhetriTextField(
        value = manualCode,
        onValueChange = { manualCode = it },
        label = "Manual / USB-HID Scanner Code",
        placeholder = "8901058852417",
        leadingIcon = Icons.Outlined.QrCodeScanner,
        testTag = "scanner_manual_input",
      )
    }
  }
}
