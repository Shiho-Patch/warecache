// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.jni

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.slanttech.warecache.data.WcNative
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Instrumented tests for the JNI bridge to libwarecache_jni.
 *
 * These tests exercise every JNI function category without requiring a
 * warecache server. They validate that the native library loads, functions
 * return gracefully on an empty/unconnected cache, and cleanup doesn't crash.
 */
@RunWith(AndroidJUnit4::class)
class JniBridgeTest {

    private lateinit var native: WcNative
    private var cachePtr: Long = 0L

    @Before
    fun setUp() {
        native = WcNative()
        cachePtr = native.newCache(
            https = false,
            baseUrl = "127.0.0.1",
            port = 0,
            version = "v1",
            maxPrjs = 1,
            maxBoms = 1,
            maxPtypes = 1
        )
    }

    @After
    fun tearDown() {
        if (cachePtr != 0L) {
            native.freeCache(cachePtr)
            cachePtr = 0L
        }
    }

    // ── Library loading ──────────────────────────────────────

    @Test
    fun libraryLoads() {
        // If we reach here, System.loadLibrary("warecache_jni") succeeded
        // in the WcNative companion object — no UnsatisfiedLinkError
        assertNotNull(native)
    }

    // ── Cache lifecycle ──────────────────────────────────────

    @Test
    fun newCacheReturnsNonZero() {
        assertTrue("newCache should return a non-zero pointer", cachePtr != 0L)
    }

    @Test
    fun freeCacheReturnsTrueOnValidPtr() {
        val ptr = native.newCache(false, "127.0.0.1", 0, "v1", 1, 1, 1)
        assertTrue("freeCache should return true for a valid pointer", native.freeCache(ptr))
    }

    @Test
    fun freeCacheReturnsFalseOnDoubleFree() {
        val ptr = native.newCache(false, "127.0.0.1", 0, "v1", 1, 1, 1)
        native.freeCache(ptr)
        // Double-free must return false, not crash
        assertFalse("freeCache double-free should return false", native.freeCache(ptr))
    }

    @Test
    fun initCacheDoesNotCrash() {
        // initCache on an unconnected cache — should return gracefully
        native.initCache(cachePtr)
    }

    // ── Auth without server ──────────────────────────────────

    @Test
    fun loginReturnsFalseWithoutServer() {
        assertFalse(native.cacheLogin(cachePtr, "user", "pass"))
    }

    @Test
    fun loginWithTtlReturnsFalseWithoutServer() {
        assertFalse(native.cacheLoginWithTtl(cachePtr, "user", "pass", 3600))
    }

    @Test
    fun tokenIsExpiredWithoutLogin() {
        assertTrue(native.cacheIsTokenExpired(cachePtr))
    }

    @Test
    fun tokenRemainingIsNonPositiveWithoutLogin() {
        assertTrue(native.cacheGetTokenRemainingSeconds(cachePtr) <= 0)
    }

    @Test
    fun getStatusReturnsFalseWithoutServer() {
        assertFalse(native.cacheGetStatus(cachePtr))
    }

    // ── Server check ─────────────────────────────────────────

    @Test
    fun apiCheckServerReturnsFalseForUnreachable() {
        assertFalse(native.apiCheckServer(false, "127.0.0.1", 0, "v1"))
    }

    // ── Search on empty cache ────────────────────────────────

    @Test
    fun getPartTypeNamesReturnsEmptyOnEmptyCache() {
        val names = native.cacheGetPartTypeNames(cachePtr)
        assertTrue("Part type names should be empty", names.isEmpty())
    }

    @Test
    fun searchPtypeReturnsEmptyOnEmptyCache() {
        val results = native.cacheSearchPtype(cachePtr, "resistor")
        assertTrue("searchPtype should return empty", results.isEmpty())
    }

    @Test
    fun searchAllPartMpnReturnsEmptyOnEmptyCache() {
        val results = native.cacheSearchAllPartMpn(cachePtr, "test")
        assertTrue("searchAllPartMpn should return empty", results.isEmpty())
    }

    @Test
    fun ptypeGetAllPartsReturnsEmptyOnEmptyCache() {
        val results = native.cachePtypeGetAllParts(cachePtr, "resistor")
        assertTrue("cachePtypeGetAllParts should return empty", results.isEmpty())
    }

    // ── Dump/load roundtrip ──────────────────────────────────

    @Test
    fun dumpAndLoadRoundtrip() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val tmpFile = File(ctx.cacheDir, "jni_test_dump.bin")
        try {
            native.cacheDumpToFile(cachePtr, tmpFile.absolutePath)
            native.cacheLoadFromFile(cachePtr, tmpFile.absolutePath)
        } finally {
            tmpFile.delete()
        }
    }

    // ── Sync on empty cache ──────────────────────────────────

    @Test
    fun checkSyncNeededDoesNotCrash() {
        native.cacheCheckSyncNeeded(cachePtr)
    }

    @Test
    fun syncIncrementalDoesNotCrash() {
        native.cacheSyncIncremental(cachePtr)
    }

    @Test
    fun getLastSyncTimeDoesNotCrash() {
        native.cacheGetLastSyncTime(cachePtr)
    }

    @Test
    fun updateLocalDoesNotCrash() {
        native.cacheUpdateLocal(cachePtr)
    }

    // ── Containers on empty cache ────────────────────────────

    @Test
    fun getAllContainersReturnsEmptyOnEmptyCache() {
        val containers = native.cacheGetAllContainers(cachePtr)
        assertTrue("Containers should be empty", containers.isEmpty())
    }

    // ── Sensors on empty cache ───────────────────────────────

    @Test
    fun getAllSensorsReturnsEmptyOnEmptyCache() {
        val sensors = native.cacheGetAllSensors(cachePtr)
        assertTrue("Sensors should be empty", sensors.isEmpty())
    }
}
