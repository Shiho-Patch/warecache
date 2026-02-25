// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.data

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WcNative @Inject constructor() {

    companion object {
        init {
            System.loadLibrary("warecache_jni")
        }
    }

    /* ── Cache lifecycle ─────────────────────────────────── */

    external fun newCache(
        https: Boolean,
        baseUrl: String,
        port: Int,
        version: String,
        maxPrjs: Long,
        maxBoms: Long,
        maxPtypes: Long
    ): Long

    external fun initCache(cachePtr: Long): Boolean

    external fun freeCache(cachePtr: Long): Boolean

    /* ── Authentication ──────────────────────────────────── */

    external fun cacheLogin(cachePtr: Long, user: String, pass: String): Boolean

    external fun cacheLoginWithTtl(
        cachePtr: Long,
        user: String,
        pass: String,
        ttlSeconds: Long
    ): Boolean

    external fun cacheIsTokenExpired(cachePtr: Long): Boolean

    external fun cacheGetTokenRemainingSeconds(cachePtr: Long): Long

    /* ── Cache status & sync ─────────────────────────────── */

    external fun cacheGetStatus(cachePtr: Long): Boolean

    external fun cacheUpdateLocal(cachePtr: Long)

    external fun cacheDumpToFile(cachePtr: Long, filepath: String): Boolean

    external fun cacheLoadFromFile(cachePtr: Long, filepath: String): Boolean

    external fun cacheCheckSyncNeeded(cachePtr: Long): Boolean

    external fun cacheSyncIncremental(cachePtr: Long): Boolean

    external fun cacheGetLastSyncTime(cachePtr: Long): Long

    external fun apiCheckServer(
        https: Boolean,
        baseUrl: String,
        port: Int,
        version: String
    ): Boolean

    /* ── Search ──────────────────────────────────────────── */

    external fun cacheSearchPtypePartMpn(
        cachePtr: Long,
        ptype: String,
        query: String
    ): LongArray

    external fun cacheSearchAllPartMpn(
        cachePtr: Long,
        query: String
    ): LongArray

    external fun cacheSearchPtype(cachePtr: Long, query: String): Array<String>

    external fun cacheGetPartTypeNames(cachePtr: Long): Array<String>

    /* ── Part getters ────────────────────────────────────── */

    external fun partGetIpn(partPtr: Long): Long

    external fun partGetMpn(partPtr: Long): String

    external fun partGetMfg(partPtr: Long): String

    external fun partGetPtype(partPtr: Long): String

    external fun partGetStatus(partPtr: Long): Int

    external fun partGetQ(partPtr: Long): Long

    external fun partGetTimeCreated(partPtr: Long): Long

    external fun partGetTimeModified(partPtr: Long): Long

    external fun partDistGetLen(partPtr: Long): Int

    external fun partDistGetNames(partPtr: Long): Array<String>

    external fun partGetDistPn(partPtr: Long, distName: String): String

    external fun partGetDistPbLen(partPtr: Long, distName: String): Int

    external fun partDistGetPbQuantities(partPtr: Long, distName: String): LongArray

    external fun partDistGetPb(partPtr: Long, distName: String, quantity: Long): Double

    external fun partGetInfoKeys(partPtr: Long): Array<String>

    external fun partGetInfoVal(partPtr: Long, key: String): String

    external fun freePart(partPtr: Long): Boolean

    /* ── Sensors ─────────────────────────────────────────── */

    external fun cachePartGetAllSensor(
        cachePtr: Long,
        ptype: String,
        ipn: Long
    ): LongArray

    external fun sensorGetSerial(sensorPtr: Long): String

    external fun sensorGetQuantity(sensorPtr: Long): Long

    external fun sensorGetSensorType(sensorPtr: Long): String

    external fun sensorGetPartType(sensorPtr: Long): String

    external fun sensorGetPartIpn(sensorPtr: Long): Long

    external fun sensorGetLastUpdated(sensorPtr: Long): Long

    external fun freeSensor(sensorPtr: Long): Boolean

    external fun freeSensorVec(basePtr: Long, len: Long): Boolean

    /* ── Containers ──────────────────────────────────────── */

    external fun cacheGetAllContainers(cachePtr: Long): LongArray

    external fun containerGetIpn(containerPtr: Long): Long

    external fun containerGetSerial(containerPtr: Long): String

    external fun containerGetLocation(containerPtr: Long): String

    external fun containerGetContainerType(containerPtr: Long): String

    external fun containerGetDimensionX(containerPtr: Long): Int

    external fun containerGetDimensionY(containerPtr: Long): Int

    external fun cacheContainerGetAllSensors(
        cachePtr: Long,
        containerIpn: Long
    ): LongArray

    external fun freeContainer(containerPtr: Long): Boolean

    external fun freeContainerVec(basePtr: Long, len: Long): Boolean

    /* ── Sensor operations ──────────────────────────────── */

    external fun cacheSensorRegisterPart(
        cachePtr: Long,
        serial: String,
        partType: String,
        partIpn: Long,
        quantity: Long
    ): Boolean

    external fun cacheSensorUnregisterPart(cachePtr: Long, serial: String): Boolean

    external fun cacheSensorReset(cachePtr: Long, serial: String): Boolean

    external fun cacheGetAllSensors(cachePtr: Long): LongArray

    external fun cachePtypeGetAllParts(cachePtr: Long, partType: String): LongArray

    external fun cacheGetPartAllSensorQuantity(cachePtr: Long, partType: String, ipn: Long): Long
}
