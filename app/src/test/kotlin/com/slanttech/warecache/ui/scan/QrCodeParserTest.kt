// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.ui.scan

import com.slanttech.warecache.data.model.QrScanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeParserTest {

    // ── Empty / whitespace ───────────────────────────────────────────

    @Test
    fun `empty string returns Custom`() {
        val result = QrCodeParser.parse("")
        assertTrue(result is QrScanResult.Custom)
        assertEquals("", (result as QrScanResult.Custom).rawText)
    }

    @Test
    fun `whitespace-only string returns Custom with empty rawText`() {
        val result = QrCodeParser.parse("   ")
        assertTrue(result is QrScanResult.Custom)
        assertEquals("", (result as QrScanResult.Custom).rawText)
    }

    // ── DigiKey URL parsing ──────────────────────────────────────────

    @Test
    fun `digikey product-detail URL extracts part number`() {
        val url = "https://www.digikey.com/product-detail/en/texas-instruments/LM358DR/296-1395-1-ND"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("296-1395-1-ND", (result as QrScanResult.DigiKey).partNumber)
        assertEquals(url, result.rawText)
    }

    @Test
    fun `digikey URL with query params extracts part number`() {
        val url = "https://www.digikey.com/product-detail/en/yageo/RC0402FR-07100KL/311-100KLRCT-ND?itemSeq=123"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("311-100KLRCT-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `digikey URL with fragment extracts part number`() {
        val url = "https://digikey.com/product-detail/en/murata/GRM155R71C104KA88D/490-1318-1-ND#details"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("490-1318-1-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `digikey URL without www`() {
        val url = "https://digikey.com/product-detail/en/te/1-1462037-0/A100043CT-ND"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("A100043CT-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `digikey URL with http (not https)`() {
        val url = "http://www.digikey.com/product-detail/en/vishay/CRCW04021K00FKED/541-1.00KLCT-ND"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("541-1.00KLCT-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `digikey URL case insensitive`() {
        val url = "HTTPS://WWW.DIGIKEY.COM/product-detail/en/test/mfg/MY-PART-ND"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("MY-PART-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `digikey non-product-detail URL falls back to last path segment`() {
        val url = "https://www.digikey.com/en/products/some-other-page"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("some-other-page", (result as QrScanResult.DigiKey).partNumber)
    }

    // ── DigiKey prefix parsing ───────────────────────────────────────

    @Test
    fun `DK prefix extracts part number`() {
        val result = QrCodeParser.parse("DK: 296-1395-1-ND")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("296-1395-1-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `DIGIKEY prefix extracts part number`() {
        val result = QrCodeParser.parse("DIGIKEY: ABC-123")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("ABC-123", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `DIGI-KEY prefix with hyphen`() {
        val result = QrCodeParser.parse("DIGI-KEY: XYZ-456")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("XYZ-456", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `DK prefix case insensitive`() {
        val result = QrCodeParser.parse("dk: mypart123")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("mypart123", (result as QrScanResult.DigiKey).partNumber)
    }

    @Test
    fun `DK prefix with dash separator`() {
        val result = QrCodeParser.parse("DK-ABC-789")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("ABC-789", (result as QrScanResult.DigiKey).partNumber)
    }

    // ── Mouser URL parsing ───────────────────────────────────────────

    @Test
    fun `mouser ProductDetail URL extracts part number`() {
        val url = "https://www.mouser.com/ProductDetail/Texas-Instruments/LM358DR"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.Mouser)
        assertEquals("LM358DR", (result as QrScanResult.Mouser).partNumber)
    }

    @Test
    fun `mouser URL with query params`() {
        val url = "https://mouser.com/ProductDetail/Yageo/RC0402FR?qs=abc123"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.Mouser)
        assertEquals("RC0402FR", (result as QrScanResult.Mouser).partNumber)
    }

    @Test
    fun `mouser URL without www`() {
        val url = "https://mouser.com/ProductDetail/SomePartNumber"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.Mouser)
        assertEquals("SomePartNumber", (result as QrScanResult.Mouser).partNumber)
    }

    @Test
    fun `mouser URL case insensitive`() {
        val url = "HTTPS://WWW.MOUSER.COM/ProductDetail/SomeMfg/MyPart"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.Mouser)
        assertEquals("MyPart", (result as QrScanResult.Mouser).partNumber)
    }

    @Test
    fun `mouser non-ProductDetail URL falls back to last path segment`() {
        val url = "https://www.mouser.com/some/other/path"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.Mouser)
        assertEquals("path", (result as QrScanResult.Mouser).partNumber)
    }

    // ── McMaster URL parsing ─────────────────────────────────────────

    @Test
    fun `mcmaster URL with catalog number extracts it`() {
        val url = "https://www.mcmaster.com/91290A113"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.McMaster)
        assertEquals("91290A113", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster URL without www`() {
        val url = "https://mcmaster.com/97395A430"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.McMaster)
        assertEquals("97395A430", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster URL case insensitive`() {
        val url = "HTTPS://MCMASTER.COM/91290a113"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.McMaster)
        assertEquals("91290a113", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster URL with non-catalog path falls back to last segment`() {
        val url = "https://www.mcmaster.com/some-product"
        val result = QrCodeParser.parse(url)

        assertTrue(result is QrScanResult.McMaster)
        assertEquals("some-product", (result as QrScanResult.McMaster).catalogNumber)
    }

    // ── McMaster catalog number (plain text) ─────────────────────────

    @Test
    fun `mcmaster catalog number plain text`() {
        val result = QrCodeParser.parse("91290A113")
        assertTrue(result is QrScanResult.McMaster)
        assertEquals("91290A113", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster catalog number with two letter-digit groups`() {
        val result = QrCodeParser.parse("97395A430")
        assertTrue(result is QrScanResult.McMaster)
        assertEquals("97395A430", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster catalog number lowercase`() {
        val result = QrCodeParser.parse("91290a113")
        assertTrue(result is QrScanResult.McMaster)
        assertEquals("91290a113", (result as QrScanResult.McMaster).catalogNumber)
    }

    @Test
    fun `mcmaster catalog number with extended format`() {
        val result = QrCodeParser.parse("9714K52")
        assertTrue(result is QrScanResult.McMaster)
        assertEquals("9714K52", (result as QrScanResult.McMaster).catalogNumber)
    }

    // ── Custom fallback ──────────────────────────────────────────────

    @Test
    fun `plain text returns Custom`() {
        val result = QrCodeParser.parse("some random barcode data")
        assertTrue(result is QrScanResult.Custom)
        assertEquals("some random barcode data", (result as QrScanResult.Custom).rawText)
    }

    @Test
    fun `numeric string that does not match McMaster returns Custom`() {
        val result = QrCodeParser.parse("123456")
        assertTrue(result is QrScanResult.Custom)
    }

    @Test
    fun `unrelated URL returns Custom`() {
        val result = QrCodeParser.parse("https://www.google.com/search?q=test")
        assertTrue(result is QrScanResult.Custom)
    }

    // ── Whitespace trimming ──────────────────────────────────────────

    @Test
    fun `input with leading and trailing whitespace is trimmed`() {
        val result = QrCodeParser.parse("  DK: 296-1395-1-ND  ")
        assertTrue(result is QrScanResult.DigiKey)
        assertEquals("296-1395-1-ND", (result as QrScanResult.DigiKey).partNumber)
    }

    // ── Priority ordering ────────────────────────────────────────────

    @Test
    fun `digikey URL takes priority over any other pattern`() {
        // A URL that contains "digikey.com" should be parsed as DigiKey
        // even if it also contained text matching other patterns
        val url = "https://www.digikey.com/product-detail/en/test/mfg/PART-ND"
        val result = QrCodeParser.parse(url)
        assertTrue(result is QrScanResult.DigiKey)
    }

    // ── getDistributorDisplayName ────────────────────────────────────

    @Test
    fun `display name for DigiKey`() {
        val result = QrScanResult.DigiKey(partNumber = "X", rawText = "X")
        assertEquals("DigiKey", QrCodeParser.getDistributorDisplayName(result))
    }

    @Test
    fun `display name for Mouser`() {
        val result = QrScanResult.Mouser(partNumber = "X", rawText = "X")
        assertEquals("Mouser", QrCodeParser.getDistributorDisplayName(result))
    }

    @Test
    fun `display name for McMaster`() {
        val result = QrScanResult.McMaster(catalogNumber = "X", rawText = "X")
        assertEquals("McMaster-Carr", QrCodeParser.getDistributorDisplayName(result))
    }

    @Test
    fun `display name for Custom`() {
        val result = QrScanResult.Custom(rawText = "X")
        assertEquals("Custom", QrCodeParser.getDistributorDisplayName(result))
    }

    // ── getSearchQuery ───────────────────────────────────────────────

    @Test
    fun `search query for DigiKey returns partNumber`() {
        val result = QrScanResult.DigiKey(partNumber = "296-1395-1-ND", rawText = "raw")
        assertEquals("296-1395-1-ND", QrCodeParser.getSearchQuery(result))
    }

    @Test
    fun `search query for Mouser returns partNumber`() {
        val result = QrScanResult.Mouser(partNumber = "LM358DR", rawText = "raw")
        assertEquals("LM358DR", QrCodeParser.getSearchQuery(result))
    }

    @Test
    fun `search query for McMaster returns catalogNumber`() {
        val result = QrScanResult.McMaster(catalogNumber = "91290A113", rawText = "raw")
        assertEquals("91290A113", QrCodeParser.getSearchQuery(result))
    }

    @Test
    fun `search query for Custom returns rawText`() {
        val result = QrScanResult.Custom(rawText = "custom data")
        assertEquals("custom data", QrCodeParser.getSearchQuery(result))
    }
}
