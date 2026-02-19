// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.scanner

import androidx.camera.core.ImageProxy
import zxingcpp.BarcodeReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ZxingBarcodeAnalyzer @Inject constructor() : BarcodeAnalyzer {

    private val formats = setOf(
        BarcodeReader.Format.QR_CODE,
        BarcodeReader.Format.DATA_MATRIX,
        BarcodeReader.Format.PDF_417,
        BarcodeReader.Format.AZTEC,
        BarcodeReader.Format.CODE_128,
        BarcodeReader.Format.CODE_39,
        BarcodeReader.Format.CODE_93,
        BarcodeReader.Format.EAN_13,
        BarcodeReader.Format.EAN_8,
        BarcodeReader.Format.UPC_A,
        BarcodeReader.Format.UPC_E,
        BarcodeReader.Format.ITF,
        BarcodeReader.Format.CODABAR
    )

    private val reader = BarcodeReader().apply {
        options = BarcodeReader.Options(
            formats = formats,
            tryHarder = true,
            tryRotate = true,
            tryInvert = true,
            tryDenoise = true,
            textMode = BarcodeReader.TextMode.PLAIN,
            binarizer = BarcodeReader.Binarizer.LOCAL_AVERAGE
        )
    }

    private val fallbackOptions = BarcodeReader.Options(
        formats = formats,
        tryHarder = true,
        tryRotate = true,
        tryInvert = true,
        tryDenoise = true,
        textMode = BarcodeReader.TextMode.PLAIN,
        binarizer = BarcodeReader.Binarizer.GLOBAL_HISTOGRAM
    )

    override fun analyze(imageProxy: ImageProxy, onResult: (List<DetectedBarcode>) -> Unit) {
        try {
            // Save buffer position so we can retry with a different binarizer
            val yBuffer = imageProxy.planes[0].buffer
            val savedPosition = yBuffer.position()

            // Try LOCAL_AVERAGE binarizer first
            var results = try {
                reader.read(imageProxy)
            } catch (_: Exception) { emptyList() }

            // Fall back to GLOBAL_HISTOGRAM for low-contrast / faded barcodes
            if (results.isEmpty()) {
                yBuffer.position(savedPosition)
                reader.options = fallbackOptions
                results = try {
                    reader.read(imageProxy)
                } catch (_: Exception) { emptyList() }
                // Restore primary options for next frame
                reader.options = reader.options.copy(
                    binarizer = BarcodeReader.Binarizer.LOCAL_AVERAGE
                )
            }

            onResult(results.map { result ->
                DetectedBarcode(
                    rawValue = result.text ?: "",
                    formatName = formatName(result.format)
                )
            })
        } finally {
            imageProxy.close()
        }
    }

    override fun close() {
        // No cleanup needed
    }

    private fun formatName(format: BarcodeReader.Format?): String = when (format) {
        BarcodeReader.Format.QR_CODE -> "QR Code"
        BarcodeReader.Format.DATA_MATRIX -> "Data Matrix"
        BarcodeReader.Format.PDF_417 -> "PDF417"
        BarcodeReader.Format.AZTEC -> "Aztec"
        BarcodeReader.Format.CODE_128 -> "Code 128"
        BarcodeReader.Format.CODE_39 -> "Code 39"
        BarcodeReader.Format.CODE_93 -> "Code 93"
        BarcodeReader.Format.EAN_13 -> "EAN-13"
        BarcodeReader.Format.EAN_8 -> "EAN-8"
        BarcodeReader.Format.UPC_A -> "UPC-A"
        BarcodeReader.Format.UPC_E -> "UPC-E"
        BarcodeReader.Format.ITF -> "ITF"
        BarcodeReader.Format.CODABAR -> "Codabar"
        else -> "Barcode"
    }
}
