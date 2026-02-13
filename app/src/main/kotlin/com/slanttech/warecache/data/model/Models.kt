// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Slant Tech
package com.slanttech.warecache.data.model

enum class Lifecycle(val code: Int) {
    Unknown(0),
    Production(1),
    Nrnd(2),
    LastTimeBuy(3),
    Obsolete(4);

    companion object {
        fun fromCode(code: Int): Lifecycle =
            entries.firstOrNull { it.code == code } ?: Unknown
    }

    fun displayName(): String = when (this) {
        Unknown -> "Unknown"
        Production -> "Production"
        Nrnd -> "NRND"
        LastTimeBuy -> "Last Time Buy"
        Obsolete -> "Obsolete"
    }
}

data class PriceBreak(
    val quantity: Long,
    val price: Double
)

data class DistributorListing(
    val name: String,
    val partNumber: String,
    val priceBreaks: List<PriceBreak>
)

data class WcPart(
    val ipn: Long,
    val mpn: String,
    val manufacturer: String,
    val partType: String,
    val lifecycle: Lifecycle,
    val quantity: Long,
    val timeCreated: Long,
    val timeModified: Long,
    val distributors: List<DistributorListing>,
    val infoFields: Map<String, String>
)

data class WcSensor(
    val serial: String,
    val sensorType: String,
    val quantity: Long,
    val partType: String,
    val partIpn: Long,
    val lastUpdated: Long
)

data class WcContainer(
    val ipn: Long,
    val serial: String,
    val location: String,
    val containerType: String,
    val dimensionX: Int,
    val dimensionY: Int
)

data class SensorLocation(
    val sensor: WcSensor,
    val container: WcContainer?
)

data class PartLocation(
    val part: WcPart,
    val sensorLocations: List<SensorLocation>
)

sealed class QrScanResult {
    data class DigiKey(val partNumber: String, val rawText: String) : QrScanResult()
    data class Mouser(val partNumber: String, val rawText: String) : QrScanResult()
    data class McMaster(val catalogNumber: String, val rawText: String) : QrScanResult()
    data class Structured(val fields: BarcodeFields, val rawText: String) : QrScanResult()
    data class Custom(val rawText: String) : QrScanResult()
}

/** Parsed fields from a structured 2D barcode (GS1 / distributor format). */
data class BarcodeFields(
    val supplierPartNumber: String? = null,
    val mpn: String? = null,
    val manufacturer: String? = null,
    val quantity: Long? = null,
    val lotNumber: String? = null,
    val serialNumber: String? = null,
    val poNumber: String? = null,
    val customerPartNumber: String? = null,
    val extra: Map<String, String> = emptyMap()
)

data class ContainerWithSensors(
    val container: WcContainer,
    val sensors: List<WcSensor>
)

data class PartSearchResult(
    val part: WcPart,
    val sensors: List<WcSensor>
)

data class ServerConfig(
    val https: Boolean,
    val baseUrl: String,
    val port: Int,
    val version: String
)
