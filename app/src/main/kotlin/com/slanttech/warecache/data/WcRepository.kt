package com.slanttech.warecache.data

import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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

    private val syncScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var syncJob: Job? = null

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncEpoch = MutableStateFlow(0L)
    val lastSyncEpoch: StateFlow<Long> = _lastSyncEpoch.asStateFlow()

    private var consecutiveSyncFailures = 0
    private var syncCycleCount = 0

    companion object {
        private const val TAG = "WcRepository"
        private const val SYNC_INTERVAL_MS = 60_000L // 1 minute
        private const val HEALTHCHECK_EVERY_N_CYCLES = 5 // every 5 minutes
        private const val MAX_CONSECUTIVE_FAILURES = 3
    }

    private val cacheFilePath: String
        get() = File(context.filesDir, "warecache_data.bin").absolutePath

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

            // Fresh server data is authoritative — don't overwrite with stale disk cache.
            // Disk cache is only useful as a fallback before login (via loadCacheFromDisk).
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

    suspend fun loginWithTtl(
        username: String,
        password: String,
        ttlSeconds: Long
    ): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            native.cacheLoginWithTtl(cachePtr, username, password, ttlSeconds)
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
            native.cacheLoadFromFile(cachePtr, cacheFilePath)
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
            val partPtrs = native.cacheSearchPtypePartMpn(cachePtr, partType, query)
            val parts = partPtrs.map { ptr -> extractPart(ptr) }
            partPtrs.forEach { ptr -> native.freePart(ptr) }
            parts
        }
    }

    suspend fun searchAllPartsByMpn(query: String): List<WcPart> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val partPtrs = native.cacheSearchAllPartMpn(cachePtr, query)
            val parts = partPtrs.map { ptr -> extractPart(ptr) }
            partPtrs.forEach { ptr -> native.freePart(ptr) }
            parts
        }
    }

    suspend fun searchPartsByMpnWithSensors(
        partType: String?,
        query: String
    ): List<PartSearchResult> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val partPtrs = if (partType.isNullOrBlank()) {
                native.cacheSearchAllPartMpn(cachePtr, query)
            } else {
                native.cacheSearchPtypePartMpn(cachePtr, partType, query)
            }
            val results = partPtrs.map { ptr ->
                val part = extractPart(ptr)
                native.freePart(ptr)
                val sensors = loadSensorsForPart(part.partType, part.ipn)
                PartSearchResult(part = part, sensors = sensors)
            }
            results
        }
    }

    suspend fun getPartWithLocations(
        partType: String,
        ipn: Long,
        part: WcPart
    ): PartLocation = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()

            val sensorPtrs = native.cachePartGetAllSensor(cachePtr, partType, ipn)
            val sensors = sensorPtrs.map { ptr -> extractSensor(ptr) }
            sensorPtrs.forEach { ptr -> native.freeSensor(ptr) }

            val allContainers = loadAllContainers()

            val sensorLocations = sensors.map { sensor ->
                val matchingContainer = allContainers.find { container ->
                    val containerSensorPtrs = native.cacheContainerGetAllSensors(
                        cachePtr,
                        container.ipn
                    )
                    val hasMatch = containerSensorPtrs.any { sPtr ->
                        val serial = native.sensorGetSerial(sPtr)
                        val matches = serial == sensor.serial
                        native.freeSensor(sPtr)
                        matches
                    }
                    hasMatch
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
            val sensorPtrs = native.cacheGetAllSensors(cachePtr)
            val sensors = sensorPtrs.map { ptr -> extractSensor(ptr) }
            sensorPtrs.forEach { ptr -> native.freeSensor(ptr) }
            sensors
        }
    }

    suspend fun getContainersWithSensors(): List<ContainerWithSensors> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val containers = loadAllContainers()
            containers.map { container ->
                val sensorPtrs = native.cacheContainerGetAllSensors(cachePtr, container.ipn)
                val sensors = sensorPtrs.map { ptr -> extractSensor(ptr) }
                sensorPtrs.forEach { ptr -> native.freeSensor(ptr) }
                ContainerWithSensors(container = container, sensors = sensors)
            }
        }
    }

    suspend fun getAllPartsForType(partType: String): List<WcPart> = withContext(Dispatchers.IO) {
        mutex.withLock {
            requireCache()
            val partPtrs = native.cachePtypeGetAllParts(cachePtr, partType)
            val parts = partPtrs.map { ptr -> extractPart(ptr) }
            partPtrs.forEach { ptr -> native.freePart(ptr) }
            parts
        }
    }

    fun startBackgroundSync() {
        if (syncJob?.isActive == true) return
        _sessionExpired.value = false
        consecutiveSyncFailures = 0
        syncCycleCount = 0
        syncJob = syncScope.launch {
            Log.i(TAG, "Background sync started")
            while (isActive) {
                delay(SYNC_INTERVAL_MS)
                try {
                    if (cachePtr != 0L) {
                        _isSyncing.value = true
                        val synced = withContext(Dispatchers.IO) {
                            mutex.withLock {
                                if (cachePtr == 0L) return@withLock false
                                val result = native.cacheSyncIncremental(cachePtr)
                                if (result) {
                                    native.cacheUpdateLocal(cachePtr)
                                    native.cacheDumpToFile(cachePtr, cacheFilePath)
                                }
                                result
                            }
                        }
                        _isSyncing.value = false
                        if (synced) {
                            consecutiveSyncFailures = 0
                            _lastSyncEpoch.value = System.currentTimeMillis() / 1000
                            Log.d(TAG, "Background sync completed")
                        } else {
                            consecutiveSyncFailures++
                            if (consecutiveSyncFailures >= MAX_CONSECUTIVE_FAILURES) {
                                Log.w(TAG, "$MAX_CONSECUTIVE_FAILURES consecutive sync failures — forcing session expiry")
                                _sessionExpired.value = true
                                stopBackgroundSync()
                                return@launch
                            } else {
                                checkAndHandleAuthFailure()
                            }
                        }

                        // Periodic healthcheck
                        syncCycleCount++
                        if (syncCycleCount % HEALTHCHECK_EVERY_N_CYCLES == 0) {
                            runHealthcheck()
                        }
                    }
                } catch (e: Exception) {
                    _isSyncing.value = false
                    Log.w(TAG, "Background sync failed: ${e.message}")
                    consecutiveSyncFailures++
                    if (consecutiveSyncFailures >= MAX_CONSECUTIVE_FAILURES) {
                        Log.w(TAG, "$MAX_CONSECUTIVE_FAILURES consecutive sync failures — forcing session expiry")
                        _sessionExpired.value = true
                        stopBackgroundSync()
                        return@launch
                    } else {
                        checkAndHandleAuthFailure()
                    }
                }
            }
        }
    }

    private suspend fun checkAndHandleAuthFailure() {
        val expired = withContext(Dispatchers.IO) {
            mutex.withLock {
                if (cachePtr == 0L) return@withLock true
                native.cacheIsTokenExpired(cachePtr)
            }
        }
        if (expired) {
            Log.w(TAG, "Token expired — triggering auto-logout")
            stopBackgroundSync()
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (cachePtr != 0L) {
                        native.cacheDumpToFile(cachePtr, cacheFilePath)
                        native.freeCache(cachePtr)
                        cachePtr = 0L
                    }
                }
            }
            _sessionExpired.value = true
        }
    }

    private suspend fun runHealthcheck() {
        val config = currentConfig ?: return
        val reachable = withContext(Dispatchers.IO) {
            native.apiCheckServer(config.https, config.baseUrl, config.port, config.version)
        }
        if (!reachable) {
            Log.w(TAG, "Server unreachable during healthcheck")
        }
    }

    fun stopBackgroundSync() {
        syncJob?.cancel()
        syncJob = null
        Log.i(TAG, "Background sync stopped")
    }

    fun clearSessionExpired() {
        _sessionExpired.value = false
    }

    suspend fun destroy() = withContext(Dispatchers.IO) {
        stopBackgroundSync()
        mutex.withLock {
            if (cachePtr != 0L) {
                native.cacheDumpToFile(cachePtr, cacheFilePath)
                native.freeCache(cachePtr)
                cachePtr = 0L
            }
        }
    }

    private fun extractPart(partPtr: Long): WcPart {
        val ipn = native.partGetIpn(partPtr)
        val mpn = native.partGetMpn(partPtr)
        val mfg = native.partGetMfg(partPtr)
        val ptype = native.partGetPtype(partPtr)
        val status = native.partGetStatus(partPtr)
        val quantity = native.partGetQ(partPtr)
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
        val sensorPtrs = native.cachePartGetAllSensor(cachePtr, partType, ipn)
        val sensors = sensorPtrs.map { ptr -> extractSensor(ptr) }
        sensorPtrs.forEach { ptr -> native.freeSensor(ptr) }
        return sensors
    }

    private fun loadAllContainers(): List<WcContainer> {
        val containerPtrs = native.cacheGetAllContainers(cachePtr)
        val containers = containerPtrs.map { ptr -> extractContainer(ptr) }
        containerPtrs.forEach { ptr -> native.freeContainer(ptr) }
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
