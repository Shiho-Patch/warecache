// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.scan

import com.slanttech.warecache.data.model.BarcodeFields
import com.slanttech.warecache.data.model.QrScanResult

object QrCodeParser {

    private val DIGIKEY_URL_PATTERN = Regex(
        """https?://(?:www\.)?digikey\.com\S*""",
        RegexOption.IGNORE_CASE
    )
    private val DIGIKEY_PN_FROM_URL = Regex(
        """/product-detail/[^/]*/[^/]*/[^/]*/([^/?#]+)""",
        RegexOption.IGNORE_CASE
    )
    private val DIGIKEY_PREFIX_PATTERN = Regex(
        """^(?:DK|DIGI[- ]?KEY)[:\s-]+(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val MOUSER_URL_PATTERN = Regex(
        """https?://(?:www\.)?mouser\.com\S*""",
        RegexOption.IGNORE_CASE
    )
    private val MOUSER_PN_FROM_URL = Regex(
        """/ProductDetail/[^/]*/([^/?#]+)""",
        RegexOption.IGNORE_CASE
    )

    private val MCMASTER_URL_PATTERN = Regex(
        """https?://(?:www\.)?mcmaster\.com\S*""",
        RegexOption.IGNORE_CASE
    )
    private val MCMASTER_CATALOG_PATTERN = Regex(
        """^(\d{3,5}[A-Z]\d{1,4}(?:[A-Z]\d{0,4})?)$""",
        RegexOption.IGNORE_CASE
    )
    private val MCMASTER_CATALOG_FROM_URL = Regex(
        """/(\d{3,5}[A-Z]\d{1,4}(?:[A-Z]\d{0,4})?)""",
        RegexOption.IGNORE_CASE
    )

    fun parse(rawText: String): QrScanResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return QrScanResult.Custom(rawText = trimmed)
        }

        parseDigiKey(trimmed)?.let { return it }
        parseMouser(trimmed)?.let { return it }
        parseMcMaster(trimmed)?.let { return it }

        // Try parsing structured 2D barcode data (GS1 / distributor format)
        BarcodeFieldParser.parse(trimmed)?.let { fields ->
            return QrScanResult.Structured(fields = fields, rawText = trimmed)
        }

        return QrScanResult.Custom(rawText = trimmed)
    }

    private fun parseDigiKey(text: String): QrScanResult.DigiKey? {
        val urlMatch = DIGIKEY_URL_PATTERN.find(text)
        if (urlMatch != null) {
            val pnMatch = DIGIKEY_PN_FROM_URL.find(urlMatch.value)
            val partNumber = pnMatch?.groupValues?.get(1) ?: extractLastPathSegment(urlMatch.value)
            return QrScanResult.DigiKey(
                partNumber = partNumber,
                rawText = text
            )
        }

        val prefixMatch = DIGIKEY_PREFIX_PATTERN.find(text)
        if (prefixMatch != null) {
            return QrScanResult.DigiKey(
                partNumber = prefixMatch.groupValues[1].trim(),
                rawText = text
            )
        }

        return null
    }

    private fun parseMouser(text: String): QrScanResult.Mouser? {
        val urlMatch = MOUSER_URL_PATTERN.find(text)
        if (urlMatch != null) {
            val pnMatch = MOUSER_PN_FROM_URL.find(urlMatch.value)
            val partNumber = pnMatch?.groupValues?.get(1) ?: extractLastPathSegment(urlMatch.value)
            return QrScanResult.Mouser(
                partNumber = partNumber,
                rawText = text
            )
        }

        return null
    }

    private fun parseMcMaster(text: String): QrScanResult.McMaster? {
        val urlMatch = MCMASTER_URL_PATTERN.find(text)
        if (urlMatch != null) {
            val catalogMatch = MCMASTER_CATALOG_FROM_URL.find(urlMatch.value)
            val catalogNumber = catalogMatch?.groupValues?.get(1)
                ?: extractLastPathSegment(urlMatch.value)
            return QrScanResult.McMaster(
                catalogNumber = catalogNumber,
                rawText = text
            )
        }

        val catalogMatch = MCMASTER_CATALOG_PATTERN.find(text)
        if (catalogMatch != null) {
            return QrScanResult.McMaster(
                catalogNumber = catalogMatch.groupValues[1],
                rawText = text
            )
        }

        return null
    }

    private fun extractLastPathSegment(url: String): String {
        val withoutQuery = url.split("?").first().split("#").first()
        val segments = withoutQuery.split("/").filter { it.isNotEmpty() }
        return segments.lastOrNull() ?: url
    }

    fun getDistributorDisplayName(result: QrScanResult): String = when (result) {
        is QrScanResult.DigiKey -> "DigiKey"
        is QrScanResult.Mouser -> "Mouser"
        is QrScanResult.McMaster -> "McMaster-Carr"
        is QrScanResult.Structured -> "2D Barcode"
        is QrScanResult.Custom -> "Custom"
    }

    fun getSearchQuery(result: QrScanResult): String = when (result) {
        is QrScanResult.DigiKey -> result.partNumber
        is QrScanResult.Mouser -> result.partNumber
        is QrScanResult.McMaster -> result.catalogNumber
        is QrScanResult.Structured -> {
            // Prefer MPN, then supplier PN, then raw text
            result.fields.mpn
                ?: result.fields.supplierPartNumber
                ?: result.rawText
        }
        is QrScanResult.Custom -> result.rawText
    }
}
