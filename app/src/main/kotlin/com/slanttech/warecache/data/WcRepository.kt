// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.data

import android.content.Context
import com.slanttech.warecache.data.model.ContainerWithSensors
import com.slanttech.warecache.data.model.DistributorListing
import com.slanttech.warecache.data.model.Lifecycle
import com.slanttech.warecache.data.model.PartLocation
import com.slanttech.warecache.data.model.PartSearchResult
import com.slanttech.warecache.data.model.PriceBreak
import com.slanttech.warecache.data.model.SensorLocation
import com.slanttech.warecache.data.model.ServerConfig
import com.slanttech.warecache.data.model.WcContainer
import com.slanttech.warecache.data.model.WcPart
import com.slanttech.warecache.data.model.WcSensor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WcRepository @Inject constructor(
    private val native: WcNative,
    @ApplicationContext private val context: Context
) {
    private var cachePtr: Long = 0L
    private val mutex = Mutex()
    private var currentConfig: ServerConfig? = null

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _lastCheckedEpoch = MutableStateFlow(0L)
    val lastCheckedEpoch: StateFlow<Long> = _lastCheckedEpoch.asStateFlow()

    private val _lastUpdatedEpoch = MutableStateFlow(0L)
    val lastUpdatedEpoch: StateFlow<Long> = _lastUpdatedEpoch.asStateFlow()

    private val cacheFilePath: String
        get() = File(context.cacheDir, "warecache_data.bin").absolutePath

    val isInitialized: Boolean
        get() = cachePtr != 0L

    /** Create the cache structure (no network). Must be followed by [login] then [initCache]. */
    suspend fun createCache(config: ServerConfig): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (cachePtr != 0L) {
                native.freeCache(cachePtr)
                cachePtr = 0L
            }

            val ptr = native.newCache(
                https = config.https,
                baseUrl = config.baseUrl,
                port = config.port,
                version = config.version,
                maxPrjs = 100,
                maxBoms = 100,
                maxPtypes = 200
            )

            if (ptr == 0L) return@withContext false

            cachePtr = ptr
            currentConfig = config
            true
        }
    }

    /** Sync all remote data into the cache. Requires a valid token from [login]. */
    suspend fun initCache(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()

            val initOk = native.initCache(cachePtr)
            if (!initOk) {
                native.freeCache(cachePtr)
                cachePtr = 0L
                return@withContext false
            }

            // Seed timestamps — full init is both a check and an update
            val now = System.currentTimeMillis() / 1000
            _lastCheckedEpoch.value = now
            _lastUpdatedEpoch.value = now
            true
        }
    }

    suspend fun checkServer(config: ServerConfig): Boolean = withContext(Dispatchers.IO) {
        native.apiCheckServer(
            https = config.https,
            baseUrl = config.baseUrl,
            port = config.port,
            version = config.version
        )
    }

    suspend fun login(username: String, password: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheLogin(cachePtr, username, password)
        }
    }

    suspend fun isTokenExpired(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheIsTokenExpired(cachePtr)
        }
    }

    suspend fun getTokenRemainingSeconds(): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheGetTokenRemainingSeconds(cachePtr)
        }
    }

    suspend fun getCacheStatus(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheGetStatus(cachePtr)
        }
    }

    suspend fun updateLocal() = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheUpdateLocal(cachePtr)
        }
    }

    suspend fun saveCacheToDisk(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheDumpToFile(cachePtr, cacheFilePath)
        }
    }

    suspend fun loadCacheFromDisk(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val cacheFile = File(cacheFilePath)
            if (!cacheFile.exists()) return@withContext false
            val loaded = native.cacheLoadFromFile(cachePtr, cacheFilePath)
            if (loaded) {
                // Seed "last updated" from the server-side sync time stored in cache
                val serverSyncTime = native.cacheGetLastSyncTime(cachePtr)
                if (serverSyncTime > 0) {
                    _lastUpdatedEpoch.value = serverSyncTime
                }
            }
            loaded
        }
    }

    suspend fun checkSyncNeeded(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheCheckSyncNeeded(cachePtr)
        }
    }

    suspend fun syncIncremental(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val result = native.cacheSyncIncremental(cachePtr)
            if (result) {
                native.cacheDumpToFile(cachePtr, cacheFilePath)
            }
            result
        }
    }

    suspend fun getLastSyncTime(): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheGetLastSyncTime(cachePtr)
        }
    }

    /** Check if server has changes and sync incrementally if needed.
     *  Returns true if new data was pulled, false if already up-to-date. */
    suspend fun syncIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        if (cachePtr == 0L) return@withContext false

        // Check token expiry before attempting any sync
        val expired = mutex.withLock {
            if (cachePtr == 0L) return@withLock true
            native.cacheIsTokenExpired(cachePtr)
        }
        if (expired) {
            _sessionExpired.value = true
            return@withContext false
        }

        val needed = mutex.withLock {
            if (cachePtr == 0L) return@withLock false
            native.cacheCheckSyncNeeded(cachePtr)
        }
        val now = System.currentTimeMillis() / 1000
        _lastCheckedEpoch.value = now
        if (!needed) return@withContext false
        val result = mutex.withLock {
            if (cachePtr == 0L) return@withLock false
            val synced = native.cacheSyncIncremental(cachePtr)
            if (synced) {
                native.cacheUpdateLocal(cachePtr)
                native.cacheDumpToFile(cachePtr, cacheFilePath)
            }
            synced
        }
        if (result) {
            _lastUpdatedEpoch.value = now
        } else {
            // Sync failed — check if token expired and trigger session expiry
            val expired = mutex.withLock {
                if (cachePtr == 0L) return@withLock true
                native.cacheIsTokenExpired(cachePtr)
            }
            if (expired) {
                _sessionExpired.value = true
            }
        }
        result
    }

    suspend fun getPartTypeNames(): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheGetPartTypeNames(cachePtr).toList()
        }
    }

    suspend fun searchPartTypes(query: String): List<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheSearchPtype(cachePtr, query).toList()
        }
    }

    suspend fun searchPartsByMpn(
        partType: String,
        query: String
    ): List<WcPart> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val raw = native.cachePtypeGetAllParts(cachePtr, partType)
            if (raw.isEmpty()) return@withContext emptyList()
            val basePtr = raw[0]
            val elementCount = raw.size - 1
            val parts = (1..elementCount).map { i -> extractPart(raw[i]) }
            native.freePartVec(basePtr, elementCount.toLong())
            if (query.isBlank()) parts
            else parts.filter { it.mpn.contains(query, ignoreCase = true) }
        }
    }

    suspend fun searchAllPartsByMpn(query: String): List<WcPart> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val raw = native.cacheSearchAllPartMpn(cachePtr, query)
            if (raw.isEmpty()) return@withContext emptyList()
            val basePtr = raw[0]
            val elementCount = raw.size - 1
            val parts = (1..elementCount).map { i -> extractPart(raw[i]) }
            native.freePartVec(basePtr, elementCount.toLong())
            parts
        }
    }

    suspend fun searchPartsByMpnWithSensors(
        partType: String?,
        query: String
    ): List<PartSearchResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val raw = if (partType.isNullOrBlank()) {
                native.cacheSearchAllPartMpn(cachePtr, query)
            } else {
                native.cachePtypeGetAllParts(cachePtr, partType)
            }
            if (raw.isEmpty()) return@withContext emptyList()
            val basePtr = raw[0]
            val elementCount = raw.size - 1
            val results = (1..elementCount).map { i ->
                val part = extractPart(raw[i])
                val sensors = loadSensorsForPart(part.partType, part.ipn)
                PartSearchResult(part = part, sensors = sensors)
            }
            native.freePartVec(basePtr, elementCount.toLong())
            if (partType.isNullOrBlank() || query.isBlank()) results
            else results.filter { it.part.mpn.contains(query, ignoreCase = true) }
        }
    }

    suspend fun getPartWithLocations(
        partType: String,
        ipn: Long,
        part: WcPart
    ): PartLocation = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()

            val sensorRaw = native.cachePartGetAllSensor(cachePtr, partType, ipn)
            val sensors = if (sensorRaw.isEmpty()) {
                emptyList()
            } else {
                val basePtr = sensorRaw[0]
                val elementCount = sensorRaw.size - 1
                val result = (1..elementCount).map { i -> extractSensor(sensorRaw[i]) }
                native.freeSensorVec(basePtr, elementCount.toLong())
                result
            }

            val allContainers = loadAllContainers()

            val sensorLocations = sensors.map { sensor ->
                val matchingContainer = allContainers.find { container ->
                    val raw = native.cacheContainerGetAllSensors(
                        cachePtr,
                        container.ipn
                    )
                    if (raw.isEmpty()) {
                        false
                    } else {
                        val basePtr = raw[0]
                        val elementCount = raw.size - 1
                        val hasMatch = (1..elementCount).any { i ->
                            val serial = native.sensorGetSerial(raw[i])
                            serial == sensor.serial
                        }
                        native.freeSensorVec(basePtr, elementCount.toLong())
                        hasMatch
                    }
                }
                SensorLocation(sensor = sensor, container = matchingContainer)
            }

            PartLocation(part = part, sensorLocations = sensorLocations)
        }
    }

    suspend fun getAllContainers(): List<WcContainer> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            loadAllContainers()
        }
    }

    suspend fun registerPartToSensor(
        serial: String,
        partType: String,
        partIpn: Long,
        quantity: Long
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheSensorRegisterPart(cachePtr, serial, partType, partIpn, quantity)
        }
    }

    suspend fun unregisterPartFromSensor(serial: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheSensorUnregisterPart(cachePtr, serial)
        }
    }

    suspend fun resetSensor(serial: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheSensorReset(cachePtr, serial)
        }
    }

    suspend fun getAllSensors(): List<WcSensor> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val raw = native.cacheGetAllSensors(cachePtr)
            if (raw.isEmpty()) return@withContext emptyList()
            val basePtr = raw[0]
            val elementCount = raw.size - 1
            val sensors = (1..elementCount).map { i -> extractSensor(raw[i]) }
            native.freeSensorVec(basePtr, elementCount.toLong())
            sensors
        }
    }

    suspend fun getContainersWithSensors(): List<ContainerWithSensors> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val containers = loadAllContainers()
            containers.map { container ->
                val raw = native.cacheContainerGetAllSensors(cachePtr, container.ipn)
                val sensors = if (raw.isEmpty()) {
                    emptyList()
                } else {
                    val basePtr = raw[0]
                    val elementCount = raw.size - 1
                    val result = (1..elementCount).map { i -> extractSensor(raw[i]) }
                    native.freeSensorVec(basePtr, elementCount.toLong())
                    result
                }
                ContainerWithSensors(container = container, sensors = sensors)
            }
        }
    }

    /** Load every part across all part types, with their sensors.
     *  Uses cachePtypeGetAllParts (vec_to_tptr / Part***) which returns
     *  individually heap-allocated Part** safe for freePart().
     *  Uses extractPartBasic to skip distributor/info field extraction. */
    suspend fun getAllPartsWithSensors(): List<PartSearchResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val types = native.cacheGetPartTypeNames(cachePtr).toList()
            types.flatMap { type ->
                val raw = native.cachePtypeGetAllParts(cachePtr, type)
                if (raw.isEmpty()) {
                    emptyList()
                } else {
                    val basePtr = raw[0]
                    val elementCount = raw.size - 1
                    val results = (1..elementCount).map { i ->
                        val part = extractPartBasic(raw[i])
                        val sensors = loadSensorsForPart(part.partType, part.ipn)
                        PartSearchResult(part = part, sensors = sensors)
                    }
                    native.freePartVec(basePtr, elementCount.toLong())
                    results
                }
            }
        }
    }

    suspend fun getAllPartsForType(partType: String): List<WcPart> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val raw = native.cachePtypeGetAllParts(cachePtr, partType)
            if (raw.isEmpty()) return@withContext emptyList()
            val basePtr = raw[0]
            val elementCount = raw.size - 1
            val parts = (1..elementCount).map { i -> extractPart(raw[i]) }
            native.freePartVec(basePtr, elementCount.toLong())
            parts
        }
    }

    fun clearSessionExpired() {
        _sessionExpired.value = false
    }

    suspend fun destroy() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (cachePtr != 0L) {
                native.cacheDumpToFile(cachePtr, cacheFilePath)
                native.freeCache(cachePtr)
                cachePtr = 0L
            }
        }
    }

    /** Extract only the fields needed for browse/list cards — skips distributors and info
     *  fields which can trigger native crashes on certain parts. */
    private fun extractPartBasic(partPtr: Long): WcPart {
        val ipn = native.partGetIpn(partPtr)
        val ptype = native.partGetPtype(partPtr)
        return WcPart(
            ipn = ipn,
            mpn = native.partGetMpn(partPtr),
            manufacturer = native.partGetMfg(partPtr),
            partType = ptype,
            lifecycle = Lifecycle.fromCode(native.partGetStatus(partPtr)),
            quantity = native.cacheGetPartAllSensorQuantity(cachePtr, ptype, ipn),
            timeCreated = native.partGetTimeCreated(partPtr),
            timeModified = native.partGetTimeModified(partPtr),
            distributors = emptyList(),
            infoFields = emptyMap()
        )
    }

    private fun extractPart(partPtr: Long): WcPart {
        val ipn = native.partGetIpn(partPtr)
        val mpn = native.partGetMpn(partPtr)
        val mfg = native.partGetMfg(partPtr)
        val ptype = native.partGetPtype(partPtr)
        val status = native.partGetStatus(partPtr)
        val quantity = native.cacheGetPartAllSensorQuantity(cachePtr, ptype, ipn)
        val timeCreated = native.partGetTimeCreated(partPtr)
        val timeModified = native.partGetTimeModified(partPtr)

        val distributors = extractDistributors(partPtr)
        val infoFields = extractInfoFields(partPtr)

        return WcPart(
            ipn = ipn,
            mpn = mpn,
            manufacturer = mfg,
            partType = ptype,
            lifecycle = Lifecycle.fromCode(status),
            quantity = quantity,
            timeCreated = timeCreated,
            timeModified = timeModified,
            distributors = distributors,
            infoFields = infoFields
        )
    }

    private fun extractDistributors(partPtr: Long): List<DistributorListing> {
        val distLen = native.partDistGetLen(partPtr)
        if (distLen == 0) return emptyList()

        val namesRaw = native.partDistGetNames(partPtr)
        if (namesRaw.isEmpty()) return emptyList()

        val distNames = if (namesRaw.size == 1 && namesRaw[0].contains(",")) {
            namesRaw[0].split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            namesRaw.toList()
        }

        return distNames.map { name ->
            val partNumber = native.partGetDistPn(partPtr, name)
            val pbQuantities = native.partDistGetPbQuantities(partPtr, name)
            val priceBreaks = pbQuantities.map { qty ->
                val price = native.partDistGetPb(partPtr, name, qty)
                PriceBreak(quantity = qty, price = price)
            }
            DistributorListing(
                name = name,
                partNumber = partNumber,
                priceBreaks = priceBreaks
            )
        }
    }

    private fun extractInfoFields(partPtr: Long): Map<String, String> {
        val keys = native.partGetInfoKeys(partPtr)
        if (keys.isEmpty()) return emptyMap()

        return keys.associate { key ->
            key to native.partGetInfoVal(partPtr, key)
        }
    }

    private fun extractSensor(sensorPtr: Long): WcSensor {
        return WcSensor(
            serial = native.sensorGetSerial(sensorPtr),
            sensorType = native.sensorGetSensorType(sensorPtr),
            quantity = native.sensorGetQuantity(sensorPtr),
            partType = native.sensorGetPartType(sensorPtr),
            partIpn = native.sensorGetPartIpn(sensorPtr),
            lastUpdated = native.sensorGetLastUpdated(sensorPtr)
        )
    }

    private fun loadSensorsForPart(partType: String, ipn: Long): List<WcSensor> {
        val raw = native.cachePartGetAllSensor(cachePtr, partType, ipn)
        if (raw.isEmpty()) return emptyList()
        val basePtr = raw[0]
        val elementCount = raw.size - 1
        val sensors = (1..elementCount).map { i -> extractSensor(raw[i]) }
        native.freeSensorVec(basePtr, elementCount.toLong())
        return sensors
    }

    private fun loadAllContainers(): List<WcContainer> {
        val raw = native.cacheGetAllContainers(cachePtr)
        if (raw.isEmpty()) return emptyList()
        val basePtr = raw[0]
        val elementCount = raw.size - 1
        val containers = (1..elementCount).map { i -> extractContainer(raw[i]) }
        native.freeContainerVec(basePtr, elementCount.toLong())
        return containers
    }

    private fun extractContainer(containerPtr: Long): WcContainer {
        return WcContainer(
            ipn = native.containerGetIpn(containerPtr),
            serial = native.containerGetSerial(containerPtr),
            location = native.containerGetLocation(containerPtr),
            containerType = native.containerGetContainerType(containerPtr),
            dimensionX = native.containerGetDimensionX(containerPtr),
            dimensionY = native.containerGetDimensionY(containerPtr)
        )
    }

    private fun requireCache() {
        check(cachePtr != 0L) { "Cache not initialized. Call initialize() first." }
    }
}
