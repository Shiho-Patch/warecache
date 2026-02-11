package com.slanttech.warecache.scanner

import androidx.camera.core.ImageProxy

data class DetectedBarcode(
    val rawValue: String,
    val formatName: String
)

interface BarcodeAnalyzer {
    fun analyze(imageProxy: ImageProxy, onResult: (List<DetectedBarcode>) -> Unit)
    fun close()
}
