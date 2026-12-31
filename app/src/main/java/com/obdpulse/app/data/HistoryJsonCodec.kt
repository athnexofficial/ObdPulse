package com.obdpulse.app.data

import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.CarCodingBackupRecord
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.CustomPidCategory
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.DtcSeverity
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.IncidentBlackboxRecord
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.ServiceCategory
import com.obdpulse.app.model.ServiceReminderItem
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleGarageProfile
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object HistoryJsonCodec {

    fun encodeVehicleMemory(memory: SavedVehicleMemory): String {
        val obj = JSONObject()
        obj.put("lastUpdatedMillis", memory.lastUpdatedMillis)
        obj.put("lastDeviceLabel", memory.lastDeviceLabel)
        obj.put("lastAdapterType", memory.lastAdapterType.name)
        obj.put("lastTelemetry", encodeTelemetry(memory.lastTelemetry))
        obj.put("lastTelemetryHistory", encodeSamples(memory.lastTelemetryHistory))
        obj.put("lastDtcScanResult", encodeDtcScanResult(memory.lastDtcScanResult))
        obj.put("savedAlertHistory", encodeAlerts(memory.savedAlertHistory))
        return obj.toString()
    }

    fun decodeVehicleMemory(json: String): SavedVehicleMemory {
        val obj = JSONObject(json)
        val adapterType = parseEnum(obj.optString("lastAdapterType"), AdapterType.SIMULATOR)
        return SavedVehicleMemory(
            lastUpdatedMillis = obj.optLong("lastUpdatedMillis", 0L),
            lastDeviceLabel = obj.optString("lastDeviceLabel", "Not Connected"),
            lastAdapterType = adapterType,
            lastTelemetry = obj.optJSONObject("lastTelemetry")?.let(::decodeTelemetry) ?: VehicleTelemetry(),
            lastTelemetryHistory = obj.optJSONArray("lastTelemetryHistory")?.let(::decodeSamples) ?: emptyList(),
            lastDtcScanResult = obj.optJSONObject("lastDtcScanResult")?.let(::decodeDtcScanResult) ?: DtcScanResult(),
            savedAlertHistory = obj.optJSONArray("savedAlertHistory")?.let(::decodeAlerts) ?: emptyList()
        )
    }

    fun encodeTripHistory(trips: List<TripSessionRecord>): String {
        val arr = JSONArray()
        trips.forEach { arr.put(encodeTrip(it)) }
        return arr.toString()
    }

    fun decodeTripHistory(json: String): List<TripSessionRecord> {
        val arr = JSONArray(json)
        val list = mutableListOf<TripSessionRecord>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { list += decodeTrip(it) }
        }
        return list
    }

    fun encodeGarageProfiles(profiles: List<VehicleGarageProfile>): String {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("displayName", p.displayName)
                    putOptNullable("vin", p.vin)
                    put("adapterType", p.adapterType.name)
                    putOptNullable("deviceAddress", p.deviceAddress)
                    put("deviceLabel", p.deviceLabel)
                    put("powertrainMode", p.powertrainMode.name)
                    put("evUdsProfile", p.evUdsProfile.name)
                    put("evTx", p.customEvCanConfig.txHeader)
                    put("evRx", p.customEvCanConfig.rxFilter)
                    put("evCmd", p.customEvCanConfig.pollCommand)
                    put("regenLevel", p.regenLevel.name)
                    put("autoReconnect", p.autoReconnect)
                    putOptDouble("bestZeroToTargetSec", p.bestZeroToTargetSec)
                    put("lastConnectedMillis", p.lastConnectedMillis)
                }
            )
        }
        return arr.toString()
    }

    fun decodeGarageProfiles(json: String): List<VehicleGarageProfile> {
        val arr = JSONArray(json)
        val list = mutableListOf<VehicleGarageProfile>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += VehicleGarageProfile(
                id = o.optString("id"),
                displayName = o.optString("displayName", "My Vehicle"),
                vin = o.optNullableString("vin"),
                adapterType = parseEnum(o.optString("adapterType"), AdapterType.SIMULATOR),
                deviceAddress = o.optNullableString("deviceAddress"),
                deviceLabel = o.optString("deviceLabel", "OBD-II Adapter"),
                powertrainMode = parseEnum(o.optString("powertrainMode"), VehiclePowertrainMode.AUTO),
                evUdsProfile = parseEnum(o.optString("evUdsProfile"), EvUdsProfile.AUTO_GENERIC_EV),
                customEvCanConfig = CustomEvCanConfig(
                    txHeader = o.optString("evTx", "7E4"),
                    rxFilter = o.optString("evRx", "7EC"),
                    pollCommand = o.optString("evCmd", "220101")
                ),
                regenLevel = parseEnum(o.optString("regenLevel"), EvRegenLevel.LEVEL_2),
                autoReconnect = o.optBoolean("autoReconnect", false),
                bestZeroToTargetSec = o.optNullableDouble("bestZeroToTargetSec"),
                lastConnectedMillis = o.optLong("lastConnectedMillis", 0L)
            )
        }
        return list
    }

    fun encodeBlackboxRecords(records: List<IncidentBlackboxRecord>): String {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("timestampMillis", r.timestampMillis)
                    put("triggerTitle", r.triggerTitle)
                    put("severity", r.severity.name)
                    put("vehicleLabel", r.vehicleLabel)
                    put("vehicleType", r.vehicleType.name)
                    putOptDouble("speedKmh", r.speedKmh)
                    putOptDouble("rpm", r.rpm)
                    putOptDouble("coolantTempC", r.coolantTempC)
                    putOptDouble("hvSocPct", r.hvSocPct)
                    putOptDouble("hvPowerKw", r.hvPowerKw)
                    putOptDouble("battery12v", r.battery12v)
                    put("samples", encodeSamples(r.samples))
                }
            )
        }
        return arr.toString()
    }

    fun decodeBlackboxRecords(json: String): List<IncidentBlackboxRecord> {
        val arr = JSONArray(json)
        val list = mutableListOf<IncidentBlackboxRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += IncidentBlackboxRecord(
                id = o.optString("id"),
                timestampMillis = o.optLong("timestampMillis", 0L),
                triggerTitle = o.optString("triggerTitle", "Incident Snapshot"),
                severity = parseEnum(o.optString("severity"), AlertSeverity.WARNING),
                vehicleLabel = o.optString("vehicleLabel", "Vehicle"),
                vehicleType = parseEnum(o.optString("vehicleType"), ResolvedVehicleType.ICE),
                speedKmh = o.optNullableDouble("speedKmh"),
                rpm = o.optNullableDouble("rpm"),
                coolantTempC = o.optNullableDouble("coolantTempC"),
                hvSocPct = o.optNullableDouble("hvSocPct"),
                hvPowerKw = o.optNullableDouble("hvPowerKw"),
                battery12v = o.optNullableDouble("battery12v"),
                samples = o.optJSONArray("samples")?.let(::decodeSamples) ?: emptyList()
            )
        }
        return list
    }

    fun exportTripToCsv(trip: TripSessionRecord, unitSystem: UnitSystem): String {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()

        fun csvEscape(raw: String): String {
            val needsQuote = raw.contains(',') || raw.contains('"') || raw.contains('\n')
            return if (needsQuote) "\"${raw.replace("\"", "\"\"")}\"" else raw
        }

        sb.appendLine("# OBD Pulse Trip Export")
        sb.appendLine("Title,${csvEscape(trip.title)}")
        if (trip.notes.isNotBlank()) {
            sb.appendLine("Notes,${csvEscape(trip.notes)}")
        }
        sb.appendLine("Adapter,${csvEscape(trip.deviceLabel)} (${trip.adapterType.title})")
        sb.appendLine("VIN,${csvEscape(trip.vin ?: "Unavailable")}")
        sb.appendLine("Protocol,${csvEscape(trip.protocolName)}")
        sb.appendLine("Start,${dateFmt.format(Date(trip.startTimeMillis))}")
        sb.appendLine("End,${dateFmt.format(Date(trip.endTimeMillis))}")
        sb.appendLine("Units,${unitSystem.displayName}")
        sb.appendLine("Max Speed,${trip.maxSpeedKmh?.let { "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}" } ?: "--"}")
        sb.appendLine("Max RPM,${trip.maxRpm?.toInt()?.toString() ?: "--"}")
        sb.appendLine("Max Coolant,${unitSystem.formatTemp(trip.maxCoolantTempC)}")
        sb.appendLine("Min Battery,${trip.minBatteryVoltage?.let { "${"%.1f".format(it)} V" } ?: "--"}")
        trip.evRegenLevel?.let { lvl ->
            sb.appendLine("EV Regen Level,${csvEscape(lvl.title)}")
        }
        trip.regenRecoveredKwh?.let { kwh ->
            sb.appendLine("Regen Recovered (kWh),${"%.3f".format(kwh)}")
        }
        trip.driveEnergyConsumedKwh?.let { kwh ->
            sb.appendLine("Drive Energy Consumed (kWh),${"%.3f".format(kwh)}")
        }
        trip.peakRegenKw?.let { kw ->
            sb.appendLine("Peak Regen Power (kW),${"%.1f".format(kw)}")
        }
        trip.gpsDistanceKm?.let { dist ->
            sb.appendLine("GPS Distance (km),${"%.2f".format(dist)}")
        }
        trip.elevationGainMeters?.let { elev ->
            sb.appendLine("Elevation Gain (m),${"%.1f".format(elev)}")
        }
        sb.appendLine("DTC Codes,${csvEscape(if (trip.dtcCodes.isEmpty()) "None" else trip.dtcCodes.joinToString("; "))}")
        sb.appendLine("Alerts Triggered,${trip.alertCount}")
        sb.appendLine()

        if (trip.alerts.isNotEmpty()) {
            sb.appendLine("# Recorded Alerts")
            sb.appendLine("Timestamp,Severity,Rule,Title,Value,Threshold,Status,Message")
            trip.alerts.forEach { a ->
                sb.appendLine(
                    listOf(
                        dateFmt.format(Date(a.timestampMillis)),
                        a.severity.label,
                        a.ruleType.name,
                        csvEscape(a.title),
                        csvEscape(a.currentValueLabel),
                        csvEscape(a.thresholdLabel),
                        if (a.isActive) "Active" else "Resolved",
                        csvEscape(a.message)
                    ).joinToString(",")
                )
            }
            sb.appendLine()
        }

        sb.appendLine("# Telemetry Samples")
        sb.appendLine("Timestamp,RPM,Speed (${unitSystem.speedUnit()}),Coolant (${unitSystem.tempUnit()}),Battery (V),Engine Load (%),MAF,HV SoC (%),HV Power (kW),HV Pack Temp (${unitSystem.tempUnit()}),Latitude,Longitude,Altitude (m)")
        trip.samples.forEach { s ->
            val speed = s.speedKmh?.let { "%.1f".format(unitSystem.convertSpeed(it.toDouble())) } ?: ""
            val coolant = s.coolantTempC?.let { "%.1f".format(unitSystem.convertTemp(it.toDouble())) } ?: ""
            val maf = s.mafGramsPerSec?.let { "%.2f".format(unitSystem.convertMaf(it.toDouble())) } ?: ""
            val hvTemp = s.hvBatteryMaxTempC?.let { "%.1f".format(unitSystem.convertTemp(it.toDouble())) } ?: ""
            sb.appendLine(
                listOf(
                    dateFmt.format(Date(s.timestampMillis)),
                    s.rpm?.toInt()?.toString() ?: "",
                    speed,
                    coolant,
                    s.batteryVoltage?.let { "%.2f".format(it) } ?: "",
                    s.engineLoadPct?.let { "%.1f".format(it) } ?: "",
                    maf,
                    s.hvSocPct?.let { "%.1f".format(it) } ?: "",
                    s.hvPowerKw?.let { "%.1f".format(it) } ?: "",
                    hvTemp,
                    s.latitude?.let { "%.6f".format(it) } ?: "",
                    s.longitude?.let { "%.6f".format(it) } ?: "",
                    s.altitudeMeters?.let { "%.1f".format(it) } ?: ""
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportTripToGpx(trip: TripSessionRecord): String {
        val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fun xmlEscape(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="OBD Pulse v1.4.0" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>${xmlEscape(trip.title)}</name>")
        sb.appendLine("    <time>${isoFmt.format(Date(trip.startTimeMillis))}</time>")
        sb.appendLine("  </metadata>")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>${xmlEscape(trip.title)}</name>")
        sb.appendLine("    <trkseg>")
        trip.samples.filter { it.latitude != null && it.longitude != null }.forEach { s ->
            sb.appendLine("""      <trkpt lat="${"%.6f".format(s.latitude)}" lon="${"%.6f".format(s.longitude)}">""")
            s.altitudeMeters?.let { alt ->
                sb.appendLine("        <ele>${"%.1f".format(alt)}</ele>")
            }
            sb.appendLine("        <time>${isoFmt.format(Date(s.timestampMillis))}</time>")
            sb.appendLine("      </trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun exportPrePurchaseAuditReport(report: PrePurchaseAuditReport, unitSystem: UnitSystem): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return buildString {
            appendLine("OBD PULSE — USED-CAR PRE-PURCHASE AUDIT REPORT")
            appendLine("=================================================")
            appendLine("Generated: ${fmt.format(Date(report.timestampMillis))}")
            appendLine("VIN: ${report.vin ?: "Unavailable"}")
            appendLine("Powertrain Type: ${report.vehicleType.label}")
            appendLine("Verdict: ${report.verdict.label} (Score: ${report.overallScore}/100)")
            appendLine("Recent DTC Wipe Risk: ${if (report.recentResetSuspected) "YES — Suspicious Recent Reset" else "Low"}")
            appendLine()
            appendLine("KEY METRICS")
            appendLine("- Distance Since Codes Cleared (PID 01 31): ${report.distanceSinceClearKm?.let { unitSystem.formatDistance(it) } ?: "--"}")
            appendLine("- Warm-ups Since Codes Cleared (PID 01 30): ${report.warmupsSinceClear ?: "--"}")
            appendLine("- Time Since Codes Cleared (PID 01 4E): ${report.timeSinceClearMinutes?.let { "$it min" } ?: "--"}")
            appendLine("- Distance With MIL Active (PID 01 21): ${report.distanceWithMilKm?.let { unitSystem.formatDistance(it) } ?: "--"}")
            appendLine("- Emissions Readiness Monitors Complete: ${report.readinessCompleteCount}/${report.readinessSupportedCount}")
            appendLine()
            appendLine("INSPECTION CHECKS")
            report.checks.forEach { c ->
                appendLine("[${c.statusLabel}] ${c.title}: ${c.detail}")
            }
            if (report.summaryNarrative.isNotBlank()) {
                appendLine()
                appendLine("SUMMARY: ${report.summaryNarrative}")
            }
        }
    }

    private fun encodeTrip(t: TripSessionRecord): JSONObject = JSONObject().apply {
        put("id", t.id)
        put("title", t.title)
        put("notes", t.notes)
        put("adapterType", t.adapterType.name)
        put("deviceLabel", t.deviceLabel)
        putOptNullable("vin", t.vin)
        put("protocolName", t.protocolName)
        put("startTimeMillis", t.startTimeMillis)
        put("endTimeMillis", t.endTimeMillis)
        put("sampleCount", t.sampleCount)
        putOptDouble("maxRpm", t.maxRpm)
        putOptDouble("avgRpm", t.avgRpm)
        putOptDouble("maxSpeedKmh", t.maxSpeedKmh)
        putOptDouble("avgSpeedKmh", t.avgSpeedKmh)
        putOptDouble("maxCoolantTempC", t.maxCoolantTempC)
        putOptDouble("maxOilTempC", t.maxOilTempC)
        putOptDouble("minBatteryVoltage", t.minBatteryVoltage)
        putOptDouble("maxBatteryVoltage", t.maxBatteryVoltage)
        putOptDouble("maxEngineLoadPct", t.maxEngineLoadPct)
        putOptDouble("startFuelPct", t.startFuelPct)
        putOptDouble("endFuelPct", t.endFuelPct)
        putOptNullable("evRegenLevel", t.evRegenLevel?.name)
        putOptDouble("regenRecoveredKwh", t.regenRecoveredKwh)
        putOptDouble("driveEnergyConsumedKwh", t.driveEnergyConsumedKwh)
        putOptDouble("peakRegenKw", t.peakRegenKw)
        putOptDouble("gpsDistanceKm", t.gpsDistanceKm)
        putOptDouble("elevationGainMeters", t.elevationGainMeters)
        put("alertCount", t.alertCount)
        put("dtcCodes", JSONArray(t.dtcCodes))
        put("alerts", encodeAlerts(t.alerts))
        put("samples", encodeSamples(t.samples))
    }

    private fun decodeTrip(obj: JSONObject): TripSessionRecord {
        val dtcArr = obj.optJSONArray("dtcCodes")
        val dtcs = mutableListOf<String>()
        if (dtcArr != null) {
            for (i in 0 until dtcArr.length()) {
                val c = dtcArr.optString(i)
                if (c.isNotBlank()) dtcs += c
            }
        }
        val regenName = obj.optNullableString("evRegenLevel")
        val regenLevel = regenName?.let { runCatching { EvRegenLevel.valueOf(it) }.getOrNull() }
        return TripSessionRecord(
            id = obj.getString("id"),
            title = obj.optString("title", "Saved Trip"),
            notes = obj.optString("notes", ""),
            adapterType = parseEnum(obj.optString("adapterType"), AdapterType.SIMULATOR),
            deviceLabel = obj.optString("deviceLabel", "OBD-II Adapter"),
            vin = obj.optNullableString("vin"),
            protocolName = obj.optString("protocolName", "Auto"),
            startTimeMillis = obj.optLong("startTimeMillis", 0L),
            endTimeMillis = obj.optLong("endTimeMillis", 0L),
            sampleCount = obj.optInt("sampleCount", 0),
            maxRpm = obj.optNullableDouble("maxRpm"),
            avgRpm = obj.optNullableDouble("avgRpm"),
            maxSpeedKmh = obj.optNullableDouble("maxSpeedKmh"),
            avgSpeedKmh = obj.optNullableDouble("avgSpeedKmh"),
            maxCoolantTempC = obj.optNullableDouble("maxCoolantTempC"),
            maxOilTempC = obj.optNullableDouble("maxOilTempC"),
            minBatteryVoltage = obj.optNullableDouble("minBatteryVoltage"),
            maxBatteryVoltage = obj.optNullableDouble("maxBatteryVoltage"),
            maxEngineLoadPct = obj.optNullableDouble("maxEngineLoadPct"),
            startFuelPct = obj.optNullableDouble("startFuelPct"),
            endFuelPct = obj.optNullableDouble("endFuelPct"),
            evRegenLevel = regenLevel,
            regenRecoveredKwh = obj.optNullableDouble("regenRecoveredKwh"),
            driveEnergyConsumedKwh = obj.optNullableDouble("driveEnergyConsumedKwh"),
            peakRegenKw = obj.optNullableDouble("peakRegenKw"),
            gpsDistanceKm = obj.optNullableDouble("gpsDistanceKm"),
            elevationGainMeters = obj.optNullableDouble("elevationGainMeters"),
            alertCount = obj.optInt("alertCount", 0),
            dtcCodes = dtcs,
            alerts = obj.optJSONArray("alerts")?.let(::decodeAlerts) ?: emptyList(),
            samples = obj.optJSONArray("samples")?.let(::decodeSamples) ?: emptyList()
        )
    }

    private fun encodeTelemetry(t: VehicleTelemetry): JSONObject = JSONObject().apply {
        putOptDouble("rpm", t.rpm)
        putOptDouble("speedKmh", t.speedKmh)
        putOptDouble("coolantTempC", t.coolantTempC)
        putOptDouble("intakeAirTempC", t.intakeAirTempC)
        putOptDouble("oilTempC", t.oilTempC)
        putOptDouble("engineLoadPct", t.engineLoadPct)
        putOptDouble("throttlePct", t.throttlePct)
        putOptDouble("mapKpa", t.mapKpa)
        putOptDouble("mafGramsPerSec", t.mafGramsPerSec)
        putOptDouble("fuelLevelPct", t.fuelLevelPct)
        putOptDouble("shortTermFuelTrimPct", t.shortTermFuelTrimPct)
        putOptDouble("longTermFuelTrimPct", t.longTermFuelTrimPct)
        putOptDouble("timingAdvanceDeg", t.timingAdvanceDeg)
        putOptDouble("batteryVoltage", t.batteryVoltage)
        putOptDouble("hvSocPct", t.hvSocPct)
        putOptDouble("hvSohPct", t.hvSohPct)
        putOptDouble("hvVoltage", t.hvVoltage)
        putOptDouble("hvCurrentAmps", t.hvCurrentAmps)
        putOptDouble("hvPowerKw", t.hvPowerKw)
        putOptDouble("hvBatteryMinTempC", t.hvBatteryMinTempC)
        putOptDouble("hvBatteryMaxTempC", t.hvBatteryMaxTempC)
        putOptDouble("hvCellDeltaMv", t.hvCellDeltaMv)
        putOptDouble("motorTempC", t.motorTempC)
        putOptDouble("inverterTempC", t.inverterTempC)
        put("isCharging", t.isCharging)
        putOptDouble("chargingPowerKw", t.chargingPowerKw)
        putOptDouble("estimatedRangeKm", t.estimatedRangeKm)
        put("detectedVehicleType", t.detectedVehicleType.name)
        put("milOn", t.milOn)
        put("ecuDtcCount", t.ecuDtcCount)
        putOptNullable("vin", t.vin)
        put("protocolName", t.protocolName)
        put("supportedPidCount", t.supportedPidCount)
        put("lastUpdatedMillis", t.lastUpdatedMillis)
    }

    private fun decodeTelemetry(obj: JSONObject): VehicleTelemetry = VehicleTelemetry(
        rpm = obj.optNullableDouble("rpm"),
        speedKmh = obj.optNullableDouble("speedKmh"),
        coolantTempC = obj.optNullableDouble("coolantTempC"),
        intakeAirTempC = obj.optNullableDouble("intakeAirTempC"),
        oilTempC = obj.optNullableDouble("oilTempC"),
        engineLoadPct = obj.optNullableDouble("engineLoadPct"),
        throttlePct = obj.optNullableDouble("throttlePct"),
        mapKpa = obj.optNullableDouble("mapKpa"),
        mafGramsPerSec = obj.optNullableDouble("mafGramsPerSec"),
        fuelLevelPct = obj.optNullableDouble("fuelLevelPct"),
        shortTermFuelTrimPct = obj.optNullableDouble("shortTermFuelTrimPct"),
        longTermFuelTrimPct = obj.optNullableDouble("longTermFuelTrimPct"),
        timingAdvanceDeg = obj.optNullableDouble("timingAdvanceDeg"),
        batteryVoltage = obj.optNullableDouble("batteryVoltage"),
        hvSocPct = obj.optNullableDouble("hvSocPct"),
        hvSohPct = obj.optNullableDouble("hvSohPct"),
        hvVoltage = obj.optNullableDouble("hvVoltage"),
        hvCurrentAmps = obj.optNullableDouble("hvCurrentAmps"),
        hvPowerKw = obj.optNullableDouble("hvPowerKw"),
        hvBatteryMinTempC = obj.optNullableDouble("hvBatteryMinTempC"),
        hvBatteryMaxTempC = obj.optNullableDouble("hvBatteryMaxTempC"),
        hvCellDeltaMv = obj.optNullableDouble("hvCellDeltaMv"),
        motorTempC = obj.optNullableDouble("motorTempC"),
        inverterTempC = obj.optNullableDouble("inverterTempC"),
        isCharging = obj.optBoolean("isCharging", false),
        chargingPowerKw = obj.optNullableDouble("chargingPowerKw"),
        estimatedRangeKm = obj.optNullableDouble("estimatedRangeKm"),
        detectedVehicleType = parseEnum(obj.optString("detectedVehicleType"), ResolvedVehicleType.ICE),
        milOn = obj.optBoolean("milOn", false),
        ecuDtcCount = obj.optInt("ecuDtcCount", 0),
        vin = obj.optNullableString("vin"),
        protocolName = obj.optString("protocolName", "Auto"),
        supportedPidCount = obj.optInt("supportedPidCount", 0),
        lastUpdatedMillis = obj.optLong("lastUpdatedMillis", 0L)
    )

    private fun encodeSamples(samples: List<TelemetrySample>): JSONArray {
        val arr = JSONArray()
        samples.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("ts", s.timestampMillis)
                    putOptDouble("rpm", s.rpm?.toDouble())
                    putOptDouble("spd", s.speedKmh?.toDouble())
                    putOptDouble("clt", s.coolantTempC?.toDouble())
                    putOptDouble("bat", s.batteryVoltage?.toDouble())
                    putOptDouble("load", s.engineLoadPct?.toDouble())
                    putOptDouble("maf", s.mafGramsPerSec?.toDouble())
                    putOptDouble("soc", s.hvSocPct?.toDouble())
                    putOptDouble("kw", s.hvPowerKw?.toDouble())
                    putOptDouble("hvt", s.hvBatteryMaxTempC?.toDouble())
                    putOptDouble("lat", s.latitude)
                    putOptDouble("lon", s.longitude)
                    putOptDouble("alt", s.altitudeMeters)
                }
            )
        }
        return arr
    }

    private fun decodeSamples(arr: JSONArray): List<TelemetrySample> {
        val list = mutableListOf<TelemetrySample>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += TelemetrySample(
                timestampMillis = o.optLong("ts", 0L),
                rpm = o.optNullableDouble("rpm")?.toFloat(),
                speedKmh = o.optNullableDouble("spd")?.toFloat(),
                coolantTempC = o.optNullableDouble("clt")?.toFloat(),
                batteryVoltage = o.optNullableDouble("bat")?.toFloat(),
                engineLoadPct = o.optNullableDouble("load")?.toFloat(),
                mafGramsPerSec = o.optNullableDouble("maf")?.toFloat(),
                hvSocPct = o.optNullableDouble("soc")?.toFloat(),
                hvPowerKw = o.optNullableDouble("kw")?.toFloat(),
                hvBatteryMaxTempC = o.optNullableDouble("hvt")?.toFloat(),
                latitude = o.optNullableDouble("lat"),
                longitude = o.optNullableDouble("lon"),
                altitudeMeters = o.optNullableDouble("alt")
            )
        }
        return list
    }

    private fun encodeDtcScanResult(res: DtcScanResult): JSONObject = JSONObject().apply {
        put("milOn", res.milOn)
        put("ecuReportedCount", res.ecuReportedCount)
        put("lastScannedMillis", res.lastScannedMillis)
        putOptNullable("statusMessage", res.statusMessage)
        put("storedCodes", encodeDtcList(res.storedCodes))
        put("pendingCodes", encodeDtcList(res.pendingCodes))
        put("permanentCodes", encodeDtcList(res.permanentCodes))
    }

    private fun decodeDtcScanResult(obj: JSONObject): DtcScanResult = DtcScanResult(
        milOn = obj.optBoolean("milOn", false),
        ecuReportedCount = obj.optInt("ecuReportedCount", 0),
        storedCodes = obj.optJSONArray("storedCodes")?.let(::decodeDtcList) ?: emptyList(),
        pendingCodes = obj.optJSONArray("pendingCodes")?.let(::decodeDtcList) ?: emptyList(),
        permanentCodes = obj.optJSONArray("permanentCodes")?.let(::decodeDtcList) ?: emptyList(),
        lastScannedMillis = obj.optLong("lastScannedMillis", 0L),
        isScanning = false,
        statusMessage = obj.optNullableString("statusMessage")
    )

    private fun encodeDtcList(list: List<DiagnosticTroubleCode>): JSONArray {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("code", d.code)
                    put("category", d.category.name)
                    put("description", d.description)
                    put("possibleCauses", d.possibleCauses)
                    put("drivingAdvice", d.drivingAdvice)
                    put("severity", d.severity.name)
                }
            )
        }
        return arr
    }

    private fun decodeDtcList(arr: JSONArray): List<DiagnosticTroubleCode> {
        val list = mutableListOf<DiagnosticTroubleCode>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += DiagnosticTroubleCode(
                code = o.optString("code"),
                category = parseEnum(o.optString("category"), DtcCategory.STORED),
                description = o.optString("description"),
                possibleCauses = o.optString("possibleCauses"),
                drivingAdvice = o.optString("drivingAdvice"),
                severity = parseEnum(o.optString("severity"), DtcSeverity.WARNING)
            )
        }
        return list
    }

    private fun encodeAlerts(alerts: List<LiveAlertEvent>): JSONArray {
        val arr = JSONArray()
        alerts.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("ruleType", a.ruleType.name)
                    put("title", a.title)
                    put("message", a.message)
                    put("severity", a.severity.name)
                    put("currentValueLabel", a.currentValueLabel)
                    put("thresholdLabel", a.thresholdLabel)
                    put("timestampMillis", a.timestampMillis)
                    put("acknowledged", a.acknowledged)
                    put("isActive", a.isActive)
                    if (a.resolvedAtMillis != null) {
                        put("resolvedAtMillis", a.resolvedAtMillis)
                    }
                }
            )
        }
        return arr
    }

    private fun decodeAlerts(arr: JSONArray): List<LiveAlertEvent> {
        val list = mutableListOf<LiveAlertEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += LiveAlertEvent(
                id = o.optString("id"),
                ruleType = parseEnum(o.optString("ruleType"), AlertRuleType.COOLANT_OVERHEAT),
                title = o.optString("title"),
                message = o.optString("message"),
                severity = parseEnum(o.optString("severity"), AlertSeverity.WARNING),
                currentValueLabel = o.optString("currentValueLabel"),
                thresholdLabel = o.optString("thresholdLabel"),
                timestampMillis = o.optLong("timestampMillis", 0L),
                acknowledged = o.optBoolean("acknowledged", true),
                isActive = false,
                resolvedAtMillis = if (o.has("resolvedAtMillis") && !o.isNull("resolvedAtMillis")) o.optLong("resolvedAtMillis") else null
            )
        }
        return list
    }

    fun encodeCustomPids(pids: List<CustomPidDefinition>): String {
        val arr = JSONArray()
        pids.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("shortName", p.shortName)
                    put("modeAndPid", p.modeAndPid)
                    put("equation", p.equation)
                    put("unit", p.unit)
                    put("minValue", p.minValue)
                    put("maxValue", p.maxValue)
                    put("canTxHeader", p.canTxHeader)
                    put("canRxFilter", p.canRxFilter)
                    put("vehicleTag", p.vehicleTag)
                    put("category", p.category.name)
                    put("enabled", p.enabled)
                    put("pinnedToDashboard", p.pinnedToDashboard)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCustomPids(json: String): List<CustomPidDefinition> {
        val arr = JSONArray(json)
        val list = mutableListOf<CustomPidDefinition>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += CustomPidDefinition(
                id = o.optString("id"),
                name = o.optString("name"),
                shortName = o.optString("shortName"),
                modeAndPid = o.optString("modeAndPid"),
                equation = o.optString("equation"),
                unit = o.optString("unit"),
                minValue = o.optDouble("minValue", 0.0),
                maxValue = o.optDouble("maxValue", 100.0),
                canTxHeader = o.optString("canTxHeader", ""),
                canRxFilter = o.optString("canRxFilter", ""),
                vehicleTag = o.optString("vehicleTag", "Universal"),
                category = parseEnum(o.optString("category"), CustomPidCategory.CUSTOM),
                enabled = o.optBoolean("enabled", false),
                pinnedToDashboard = o.optBoolean("pinnedToDashboard", true)
            )
        }
        return list
    }

    fun encodeServiceReminders(items: List<ServiceReminderItem>): String {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("category", s.category.name)
                    put("intervalDays", s.intervalDays)
                    put("lastServicedMillis", s.lastServicedMillis)
                    put("notes", s.notes)
                }
            )
        }
        return arr.toString()
    }

    fun decodeServiceReminders(json: String): List<ServiceReminderItem> {
        val arr = JSONArray(json)
        val list = mutableListOf<ServiceReminderItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += ServiceReminderItem(
                id = o.optString("id"),
                title = o.optString("title"),
                category = parseEnum(o.optString("category"), ServiceCategory.OIL),
                intervalDays = o.optInt("intervalDays", 180),
                lastServicedMillis = o.optLong("lastServicedMillis", 0L),
                notes = o.optString("notes", "")
            )
        }
        return list
    }

    fun encodeCodingBackups(backups: List<CarCodingBackupRecord>): String {
        val arr = JSONArray()
        backups.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("entryId", b.entryId)
                    put("title", b.title)
                    put("platformTag", b.platformTag)
                    put("originalHexPayload", b.originalHexPayload)
                    put("appliedHexPayload", b.appliedHexPayload)
                    put("appliedOptionLabel", b.appliedOptionLabel)
                    put("timestampMillis", b.timestampMillis)
                }
            )
        }
        return arr.toString()
    }

    fun decodeCodingBackups(json: String): List<CarCodingBackupRecord> {
        val arr = JSONArray(json)
        val list = mutableListOf<CarCodingBackupRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            list += CarCodingBackupRecord(
                entryId = o.optString("entryId"),
                title = o.optString("title"),
                platformTag = o.optString("platformTag"),
                originalHexPayload = o.optString("originalHexPayload"),
                appliedHexPayload = o.optString("appliedHexPayload"),
                appliedOptionLabel = o.optString("appliedOptionLabel"),
                timestampMillis = o.optLong("timestampMillis", 0L)
            )
        }
        return list
    }

    private fun JSONObject.putOptDouble(key: String, value: Double?) {
        if (value != null && !value.isNaN() && !value.isInfinite()) {
            put(key, value)
        }
    }

    private fun JSONObject.putOptNullable(key: String, value: String?) {
        if (value != null) {
            put(key, value)
        }
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        return if (has(key) && !isNull(key)) optDouble(key) else null
    }

    private fun JSONObject.optNullableString(key: String): String? {
        return if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotBlank() } else null
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
