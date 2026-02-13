// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LifecycleTest {

    // ── fromCode ─────────────────────────────────────────────────────

    @Test
    fun `fromCode 0 returns Unknown`() {
        assertEquals(Lifecycle.Unknown, Lifecycle.fromCode(0))
    }

    @Test
    fun `fromCode 1 returns Production`() {
        assertEquals(Lifecycle.Production, Lifecycle.fromCode(1))
    }

    @Test
    fun `fromCode 2 returns Nrnd`() {
        assertEquals(Lifecycle.Nrnd, Lifecycle.fromCode(2))
    }

    @Test
    fun `fromCode 3 returns LastTimeBuy`() {
        assertEquals(Lifecycle.LastTimeBuy, Lifecycle.fromCode(3))
    }

    @Test
    fun `fromCode 4 returns Obsolete`() {
        assertEquals(Lifecycle.Obsolete, Lifecycle.fromCode(4))
    }

    @Test
    fun `fromCode with invalid code returns Unknown`() {
        assertEquals(Lifecycle.Unknown, Lifecycle.fromCode(-1))
        assertEquals(Lifecycle.Unknown, Lifecycle.fromCode(5))
        assertEquals(Lifecycle.Unknown, Lifecycle.fromCode(999))
    }

    // ── displayName ──────────────────────────────────────────────────

    @Test
    fun `displayName for Unknown`() {
        assertEquals("Unknown", Lifecycle.Unknown.displayName())
    }

    @Test
    fun `displayName for Production`() {
        assertEquals("Production", Lifecycle.Production.displayName())
    }

    @Test
    fun `displayName for Nrnd`() {
        assertEquals("NRND", Lifecycle.Nrnd.displayName())
    }

    @Test
    fun `displayName for LastTimeBuy`() {
        assertEquals("Last Time Buy", Lifecycle.LastTimeBuy.displayName())
    }

    @Test
    fun `displayName for Obsolete`() {
        assertEquals("Obsolete", Lifecycle.Obsolete.displayName())
    }

    // ── Round-trip: code → enum → displayName ────────────────────────

    @Test
    fun `all valid codes round-trip correctly`() {
        val expected = mapOf(
            0 to "Unknown",
            1 to "Production",
            2 to "NRND",
            3 to "Last Time Buy",
            4 to "Obsolete"
        )
        expected.forEach { (code, name) ->
            assertEquals(name, Lifecycle.fromCode(code).displayName())
        }
    }
}
