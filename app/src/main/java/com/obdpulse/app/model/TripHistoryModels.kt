package com.obdpulse.app.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class TripSessionRecord(
    val id: String,
    val title: String,
    val notes: String = "",
    val adapterType: AdapterType,
    val deviceLabel: String,
    val vin: String? = null,
    val protocolName: String = "Auto",
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val sampleCount: Int,
    val maxRpm: Double? = null,
    val avgRpm: Double? = null,
    val maxSpeedKmh: Double? = null,
    val avgSpeedKmh: Double? = null,
    val maxCoolantTempC: Double? = null,
    val maxOilTempC: Double? = null,
    val minBatteryVoltage: Double? = null,
    val maxBatteryVoltage: Double? = null,
    val maxEngineLoadPct: Double? = null,
    val startFuelPct: Double? = null,
    val endFuelPct: Double? = null,
    val evRegenLevel: EvRegenLevel? = null,
    val regenRecoveredKwh: Double? = null,
    val driveEnergyConsumedKwh: Double? = null,
    val peakRegenKw: Double? = null,
    val gpsDistanceKm: Double? = null,
    val elevationGainMeters: Double? = null,
    val alertCount: Int = 0,
    val dtcCodes: List<String> = emptyList(),
    val alerts: List<LiveAlertEvent> = emptyList(),
    val samples: List<TelemetrySample> = emptyList()
) {
    val durationMillis: Long
        get() = (endTimeMillis - startTimeMillis).coerceAtLeast(0L)

    val hasGpsRoute: Boolean
        get() = samples.any { it.latitude != null && it.longitude != null }
}

data class SavedVehicleMemory(
    val lastUpdatedMillis: Long = 0L,
    val lastDeviceLabel: String = "Not Connected",
    val lastAdapterType: AdapterType = AdapterType.SIMULATOR,
    val lastTelemetry: VehicleTelemetry = VehicleTelemetry(),
    val lastTelemetryHistory: List<TelemetrySample> = emptyList(),
    val lastDtcScanResult: DtcScanResult = DtcScanResult(),
    val savedAlertHistory: List<LiveAlertEvent> = emptyList()
) {
    val hasSavedData: Boolean
        get() = lastUpdatedMillis > 0L && (
            lastTelemetry.lastUpdatedMillis > 0L ||
                !lastTelemetry.vin.isNullOrBlank() ||
                lastDtcScanResult.lastScannedMillis > 0L
            )
}

data class LifetimeVehicleStats(
    val totalTrips: Int = 0,
    val totalDurationMillis: Long = 0L,
    val maxSpeedKmh: Double? = null,
    val maxRpm: Double? = null,
    val maxCoolantTempC: Double? = null,
    val minBatteryVoltage: Double? = null,
    val totalRegenRecoveredKwh: Double = 0.0,
    val totalAlerts: Int = 0,
    val distinctDtcsSeen: List<String> = emptyList()
)

/**
 * Accumulates live telemetry, alerts, and DTCs during an active connection into a [TripSessionRecord].
 * Bounds stored time-series samples to [maxSamples] by evenly downsampling when long drives exceed capacity.
 */
class TripSessionRecorder(
    val id: String = UUID.randomUUID().toString(),
    val adapterType: AdapterType,
    val deviceLabel: String,
    val startTimeMillis: Long = System.currentTimeMillis(),
    private val maxSamples: Int = 240
) {
    private var title: String = defaultTripTitle(startTimeMillis)
    private var notes: String = ""
    private var vin: String? = null
    private var protocolName: String = "Auto"
    private var endTimeMillis: Long = startTimeMillis

    private var sampleCount: Int = 0
    private var rpmSum: Double = 0.0
    private var rpmCount: Int = 0
    private var maxRpm: Double? = null

    private var speedSum: Double = 0.0
    private var speedCount: Int = 0
    private var maxSpeedKmh: Double? = null

    private var maxCoolantTempC: Double? = null
    private var maxOilTempC: Double? = null
    private var minBatteryVoltage: Double? = null
    private var maxBatteryVoltage: Double? = null
    private var maxEngineLoadPct: Double? = null
    private var startFuelPct: Double? = null
    private var endFuelPct: Double? = null

    private var evRegenLevel: EvRegenLevel? = null
    private var regenRecoveredKwh: Double? = null
    private var driveEnergyConsumedKwh: Double? = null
    private var peakRegenKw: Double? = null
    private var gpsDistanceKm: Double = 0.0
    private var elevationGainMeters: Double = 0.0
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastAlt: Double? = null

    private val dtcCodes = linkedSetOf<String>()
    private val recordedAlerts = linkedMapOf<String, LiveAlertEvent>()
    private val samples = mutableListOf<TelemetrySample>()

    fun updateMetadata(vin: String?, protocolName: String) {
        if (!vin.isNullOrBlank()) this.vin = vin
        if (protocolName.isNotBlank()) this.protocolName = protocolName
    }

    fun recordRegenMetrics(
        level: EvRegenLevel?,
        regenKwh: Double,
        consumedKwh: Double,
        peakRegen: Double
    ) {
        if (level != null) evRegenLevel = level
        if (regenKwh > 0.0 || peakRegen > 0.0) {
            regenRecoveredKwh = regenKwh
            peakRegenKw = maxOf(peakRegenKw ?: 0.0, peakRegen)
        }
        if (consumedKwh > 0.0) {
            driveEnergyConsumedKwh = consumedKwh
        }
    }

    fun recordSample(telemetry: VehicleTelemetry, sample: TelemetrySample) {
        sampleCount++
        endTimeMillis = maxOf(endTimeMillis, telemetry.lastUpdatedMillis)
        if (!telemetry.vin.isNullOrBlank()) vin = telemetry.vin
        if (telemetry.protocolName.isNotBlank()) protocolName = telemetry.protocolName

        telemetry.rpm?.let { v ->
            rpmSum += v
            rpmCount++
            maxRpm = maxOf(maxRpm ?: v, v)
        }
        telemetry.speedKmh?.let { v ->
            speedSum += v
            speedCount++
            maxSpeedKmh = maxOf(maxSpeedKmh ?: v, v)
        }
        telemetry.coolantTempC?.let { v ->
            maxCoolantTempC = maxOf(maxCoolantTempC ?: v, v)
        }
        telemetry.oilTempC?.let { v ->
            maxOilTempC = maxOf(maxOilTempC ?: v, v)
        }
        telemetry.batteryVoltage?.let { v ->
            minBatteryVoltage = minOf(minBatteryVoltage ?: v, v)
            maxBatteryVoltage = maxOf(maxBatteryVoltage ?: v, v)
        }
        telemetry.engineLoadPct?.let { v ->
            maxEngineLoadPct = maxOf(maxEngineLoadPct ?: v, v)
        }
        telemetry.fuelLevelPct?.let { v ->
            if (startFuelPct == null) startFuelPct = v
            endFuelPct = v
        }

        if (sample.latitude != null && sample.longitude != null) {
            if (lastLat != null && lastLon != null) {
                val segKm = haversineKm(lastLat!!, lastLon!!, sample.latitude, sample.longitude)
                if (segKm in 0.002..2.0) {
                    gpsDistanceKm += segKm
                }
            }
            lastLat = sample.latitude
            lastLon = sample.longitude
        }
        if (sample.altitudeMeters != null) {
            if (lastAlt != null) {
                val delta = sample.altitudeMeters - lastAlt!!
                if (delta > 0.5 && delta < 100.0) {
                    elevationGainMeters += delta
                }
            }
            lastAlt = sample.altitudeMeters
        }

        samples += sample
        if (samples.size > maxSamples) {
            // Retain every 2nd sample while keeping first & latest for long trips
            val thinned = mutableListOf<TelemetrySample>()
            for (i in samples.indices) {
                if (i == 0 || i == samples.lastIndex || i % 2 == 0) {
                    thinned += samples[i]
                }
            }
            samples.clear()
            samples.addAll(thinned)
        }
    }

    fun recordDtcs(codes: Collection<String>) {
        dtcCodes.addAll(codes)
    }

    fun recordAlerts(events: Collection<LiveAlertEvent>) {
        events.forEach { ev ->
            recordedAlerts[ev.id] = ev
        }
    }

    fun updateTitleAndNotes(newTitle: String, newNotes: String) {
        if (newTitle.isNotBlank()) title = newTitle.trim()
        notes = newNotes.trim()
    }

    fun hasMeaningfulData(): Boolean = sampleCount > 0 || dtcCodes.isNotEmpty() || recordedAlerts.isNotEmpty()

    fun snapshot(): TripSessionRecord {
        return TripSessionRecord(
            id = id,
            title = title,
            notes = notes,
            adapterType = adapterType,
            deviceLabel = deviceLabel,
            vin = vin,
            protocolName = protocolName,
            startTimeMillis = startTimeMillis,
            endTimeMillis = endTimeMillis,
            sampleCount = sampleCount,
            maxRpm = maxRpm,
            avgRpm = if (rpmCount > 0) rpmSum / rpmCount else null,
            maxSpeedKmh = maxSpeedKmh,
            avgSpeedKmh = if (speedCount > 0) speedSum / speedCount else null,
            maxCoolantTempC = maxCoolantTempC,
            maxOilTempC = maxOilTempC,
            minBatteryVoltage = minBatteryVoltage,
            maxBatteryVoltage = maxBatteryVoltage,
            maxEngineLoadPct = maxEngineLoadPct,
            startFuelPct = startFuelPct,
            endFuelPct = endFuelPct,
            evRegenLevel = evRegenLevel,
            regenRecoveredKwh = regenRecoveredKwh,
            driveEnergyConsumedKwh = driveEnergyConsumedKwh,
            peakRegenKw = peakRegenKw,
            gpsDistanceKm = gpsDistanceKm.takeIf { it > 0.0 },
            elevationGainMeters = elevationGainMeters.takeIf { it > 0.0 },
            alertCount = recordedAlerts.size,
            dtcCodes = dtcCodes.toList(),
            alerts = recordedAlerts.values.sortedByDescending { it.timestampMillis },
            samples = samples.toList()
        )
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
        return r * c
    }

    companion object {
        fun defaultTripTitle(startTimeMillis: Long): String {
            val fmt = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault())
            return "Trip ${fmt.format(Date(startTimeMillis))}"
        }
    }
}
