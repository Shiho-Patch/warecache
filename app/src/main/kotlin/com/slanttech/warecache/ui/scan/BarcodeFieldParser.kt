// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.scan

import com.slanttech.warecache.data.model.BarcodeFields

/**
 * Parses structured 2D barcode data (Data Matrix, PDF417) used by
 * electronics distributors. Supports both the ISO/IEC 15434 envelope
 * format (`[)>RS06GS...`) and plain GS1 AI-delimited data.
 *
 * Common field codes found on distributor labels:
 *  - P   : Supplier/distributor part number
 *  - 1P  : Manufacturer part number (MPN)
 *  - Q   : Quantity
 *  - 1T  : Lot/batch number (or 10 in GS1 AI)
 *  - 4L  : Country of origin
 *  - K   : Customer part number
 *  - 1K  : Customer PO number
 *  - 11K : Supplier order number
 *  - S   : Serial number (or 21 in GS1 AI)
 *  - 30  : Quantity (GS1 AI)
 *  - 240 : Additional product ID / MPN (GS1 AI)
 */
object BarcodeFieldParser {

    private const val GS = ''   // Group Separator
    private const val RS = ''   // Record Separator
    private const val EOT = ''  // End of Transmission

    /** Try to parse structured fields. Returns null if the data isn't structured. */
    fun parse(raw: String): BarcodeFields? {
        val cleaned = raw.trim().trimEnd(EOT)

        // Detect ISO/IEC 15434 envelope: [)>RS06GS...
        val fields = if (cleaned.startsWith("[)>")) {
            parseIso15434(cleaned)
        } else if (cleaned.contains(GS) || looksLikeDistributorFields(cleaned)) {
            parseGsDelimited(cleaned)
        } else {
            return null
        }

        // Only return if we actually found something useful
        return if (fields.supplierPartNumber != null || fields.mpn != null ||
            fields.quantity != null || fields.manufacturer != null
        ) fields else null
    }

    /** Parse ISO/IEC 15434 format: `[)>RS06GS field GS field ... RS EOT` */
    private fun parseIso15434(data: String): BarcodeFields {
        // Strip envelope: [)> RS 06 GS ... RS EOT
        val body = data
            .removePrefix("[)>")
            .trimStart(RS)
            .removePrefix("06")
            .trimStart(GS)
            .trimEnd(EOT)
            .trimEnd(RS)

        return parseGsDelimited(body)
    }

    /** Parse GS-delimited key-value fields. */
    private fun parseGsDelimited(data: String): BarcodeFields {
        val segments = data.split(GS).filter { it.isNotEmpty() }

        var supplierPn: String? = null
        var mpn: String? = null
        var mfg: String? = null
        var quantity: Long? = null
        var lot: String? = null
        var serial: String? = null
        var po: String? = null
        var customerPn: String? = null
        val extra = mutableMapOf<String, String>()

        for (segment in segments) {
            when {
                // Order matters: check longer prefixes first
                segment.startsWith("1P") -> mpn = segment.removePrefix("1P")
                segment.startsWith("1T") -> lot = segment.removePrefix("1T")
                segment.startsWith("1K") -> po = segment.removePrefix("1K")
                segment.startsWith("11K") -> extra["supplierOrder"] = segment.removePrefix("11K")
                segment.startsWith("P") -> supplierPn = segment.removePrefix("P")
                segment.startsWith("Q") -> quantity = segment.removePrefix("Q").toLongOrNull()
                segment.startsWith("K") -> customerPn = segment.removePrefix("K")
                segment.startsWith("S") -> serial = segment.removePrefix("S")
                segment.startsWith("4L") -> extra["countryOfOrigin"] = segment.removePrefix("4L")

                // GS1 Application Identifiers (numeric prefixes)
                segment.startsWith("240") -> mpn = mpn ?: segment.removePrefix("240")
                segment.startsWith("241") -> customerPn = customerPn ?: segment.removePrefix("241")
                segment.startsWith("30") -> quantity = quantity ?: segment.removePrefix("30").toLongOrNull()
                segment.startsWith("10") && !segment.startsWith("11K") ->
                    lot = lot ?: segment.removePrefix("10")
                segment.startsWith("21") -> serial = serial ?: segment.removePrefix("21")

                else -> {
                    // Store unrecognized fields by their raw prefix
                    val key = segment.takeWhile { it.isLetter() || it.isDigit() && segment.indexOf(it) < 3 }
                    if (key.isNotEmpty() && key.length < segment.length) {
                        extra[key] = segment.removePrefix(key)
                    }
                }
            }
        }

        return BarcodeFields(
            supplierPartNumber = supplierPn,
            mpn = mpn,
            manufacturer = mfg,
            quantity = quantity,
            lotNumber = lot,
            serialNumber = serial,
            poNumber = po,
            customerPartNumber = customerPn,
            extra = extra
        )
    }

    /** Heuristic: does this look like distributor field data without a GS1 envelope? */
    private fun looksLikeDistributorFields(data: String): Boolean {
        // Some labels use RS instead of GS, or have no envelope
        return data.contains(RS) ||
                (data.startsWith("P") && data.length > 2 && !data.startsWith("http"))
    }
}
