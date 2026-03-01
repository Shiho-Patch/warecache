// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.scanner

import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.slanttech.warecache.ui.scan.BarcodeFieldParser
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

private data class TimestampedBarcode(
    val barcode: DetectedBarcode,
    val firstSeenMs: Long,
    val lastSeenMs: Long
)

/** Format barcode data for display in the scanner overlay cards. */
fun formatBarcodeForDisplay(raw: String): String {
    // Try parsing as structured 2D barcode data
    val fields = BarcodeFieldParser.parse(raw)
    if (fields != null) {
        val parts = mutableListOf<String>()
        fields.mpn?.let { parts.add("MPN: $it") }
        fields.supplierPartNumber?.let { parts.add("PN: $it") }
        fields.quantity?.let { parts.add("Qty: $it") }
        fields.manufacturer?.let { parts.add("Mfg: $it") }
        fields.lotNumber?.let { parts.add("Lot: $it") }
        if (parts.isNotEmpty()) return parts.joinToString(" | ")
    }

    // Fall back to cleaning control characters
    return raw.replace('', ' ')
        .replace('', ' ')
        .replace('', ' ')
        .trim()
}

@Composable
fun CameraBarcodeScannerView(
    analyzer: BarcodeAnalyzer,
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    var barcodeMap by remember { mutableStateOf<Map<String, TimestampedBarcode>>(emptyMap()) }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            val now = SystemClock.elapsedRealtime()
            barcodeMap = barcodeMap.filterValues { now - it.lastSeenMs < 5000 }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(3840, 2160))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                analyzer.analyze(imageProxy) { barcodes ->
                                    if (barcodes.isNotEmpty()) {
                                        val now = SystemClock.elapsedRealtime()
                                        barcodeMap = barcodeMap.toMutableMap().apply {
                                            barcodes.forEach { bc ->
                                                val existing = get(bc.rawValue)
                                                put(bc.rawValue, TimestampedBarcode(
                                                    bc,
                                                    firstSeenMs = existing?.firstSeenMs ?: now,
                                                    lastSeenMs = now
                                                ))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                    try {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            cameraSelector,
                            preview,
                            imageAnalysis
                        )

                        // Enable continuous autofocus on the center of the frame
                        val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
                        val centerPoint = factory.createPoint(0.5f, 0.5f)
                        val focusAction = FocusMeteringAction.Builder(
                            centerPoint, FocusMeteringAction.FLAG_AF
                        )
                            .setAutoCancelDuration(0, TimeUnit.MILLISECONDS)
                            .build()
                        camera.cameraControl.startFocusAndMetering(focusAction)
                    } catch (_: Exception) {
                        // Camera binding failed
                    }
                }, ContextCompat.getMainExecutor(ctx))

                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top hint
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (barcodeMap.isEmpty()) "Point camera at a barcode"
                        else "Tap a barcode below to use it",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Bottom panel: show detected barcodes for the user to pick from
        if (barcodeMap.isNotEmpty()) {
            val now = SystemClock.elapsedRealtime()
            val visibleBarcodes = barcodeMap.values.sortedByDescending { it.firstSeenMs }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleBarcodes.forEach { entry ->
                    val age = now - entry.lastSeenMs
                    val alpha = if (age > 4800) ((5000 - age) / 200f).coerceIn(0f, 1f) else 1f
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(alpha)
                            .clickable { onBarcodeScanned(entry.barcode.rawValue) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatBarcodeForDisplay(entry.barcode.rawValue),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.barcode.formatName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Use",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
