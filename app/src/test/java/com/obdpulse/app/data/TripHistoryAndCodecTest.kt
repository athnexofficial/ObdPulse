package com.obdpulse.app.data

import com.obdpulse.app.alerts.LiveAlertEvaluator
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.DtcSeverity
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.SavedVehicleMemory
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TripSessionRecorder
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripHistoryAndCodecTest {

    @Test
    fun `TripSessionRecorder computes peaks, averages, fuel range, and bounds samples`() {
        val recorder = TripSessionRecorder(
            id = "trip-1",
            adapterType = AdapterType.BLUETOOTH_LE,
            deviceLabel = "Veepeak BLE",
            startTimeMillis = 1_000_000L,
            maxSamples = 10
        )

        for (i in 0 until 25) {
            val ts = 1_000_000L + i * 1000L
            val rpm = 1000.0 + i * 100.0
            val speed = 20.0 + i * 2.0
            val coolant = 80.0 + (i % 5) * 3.0
            val batt = if (i == 12) 11.4 else 14.2
            val fuel = 70.0 - i * 0.2
            val t = VehicleTelemetry(
                rpm = rpm,
                speedKmh = speed,
                coolantTempC = coolant,
                batteryVoltage = batt,
                engineLoadPct = 45.0,
                fuelLevelPct = fuel,
                vin = "1HGCM82633A004352",
                protocolName = "ISO 15765-4 CAN",
                lastUpdatedMillis = ts
            )
            recorder.recordSample(
                t,
                TelemetrySample(ts, rpm.toFloat(), speed.toFloat(), coolant.toFloat(), batt.toFloat(), 45f, 12f)
            )
        }
        recorder.recordDtcs(listOf("P0300", "P0420"))
        recorder.updateTitleAndNotes("Highway Test, \"Morning\"", "Checked coolant")

        val snap = recorder.snapshot()
        assertEquals(25, snap.sampleCount)
        assertTrue(snap.samples.size <= 10)
        assertEquals(3400.0, snap.maxRpm!!, 0.01)
        assertEquals(2200.0, snap.avgRpm!!, 0.01)
        assertEquals(68.0, snap.maxSpeedKmh!!, 0.01)
        assertEquals(11.4, snap.minBatteryVoltage!!, 0.01)
        assertEquals(14.2, snap.maxBatteryVoltage!!, 0.01)
        assertEquals(70.0, snap.startFuelPct!!, 0.01)
        assertEquals(65.2, snap.endFuelPct!!, 0.01)
        assertEquals(listOf("P0300", "P0420"), snap.dtcCodes)
        assertEquals("1HGCM82633A004352", snap.vin)
    }

    @Test
    fun `HistoryJsonCodec round-trips SavedVehicleMemory and TripHistory`() {
        val alert = LiveAlertEvent(
            id = "a-1",
            ruleType = AlertRuleType.COOLANT_OVERHEAT,
            title = "Coolant Overheat",
            message = "Coolant reached 109°C",
            severity = AlertSeverity.CRITICAL,
            currentValueLabel = "109°C",
            thresholdLabel = "108°C",
            timestampMillis = 2_000_000L,
            acknowledged = true,
            isActive = true,
            resolvedAtMillis = 2_050_000L
        )
        val dtc = DiagnosticTroubleCode(
            code = "P0300",
            category = DtcCategory.STORED,
            description = "Random / Multiple Cylinder Misfire Detected",
            possibleCauses = "Spark plugs, coils",
            drivingAdvice = "Service soon",
            severity = DtcSeverity.CRITICAL
        )
        val memory = SavedVehicleMemory(
            lastUpdatedMillis = 3_000_000L,
            lastDeviceLabel = "OBDLink CX",
            lastAdapterType = AdapterType.BLUETOOTH_LE,
            lastTelemetry = VehicleTelemetry(
                rpm = 2450.0,
                speedKmh = 72.0,
                coolantTempC = 91.0,
                batteryVoltage = 14.1,
                milOn = true,
                ecuDtcCount = 1,
                vin = "1HGCM82633A004352",
                protocolName = "CAN 11/500",
                supportedPidCount = 24,
                lastUpdatedMillis = 3_000_000L
            ),
            lastTelemetryHistory = listOf(
                TelemetrySample(2_999_000L, 2400f, 70f, 90f, 14.1f, 38f, 14.5f)
            ),
            lastDtcScanResult = DtcScanResult(
                milOn = true,
                ecuReportedCount = 1,
                storedCodes = listOf(dtc),
                lastScannedMillis = 2_998_000L,
                statusMessage = "Found 1 code"
            ),
            savedAlertHistory = listOf(alert)
        )

        val encodedMem = HistoryJsonCodec.encodeVehicleMemory(memory)
        val decodedMem = HistoryJsonCodec.decodeVehicleMemory(encodedMem)
        assertEquals("OBDLink CX", decodedMem.lastDeviceLabel)
        assertEquals(AdapterType.BLUETOOTH_LE, decodedMem.lastAdapterType)
        assertEquals("1HGCM82633A004352", decodedMem.lastTelemetry.vin)
        assertEquals(2450.0, decodedMem.lastTelemetry.rpm!!, 0.01)
        assertEquals(1, decodedMem.lastDtcScanResult.storedCodes.size)
        assertEquals("P0300", decodedMem.lastDtcScanResult.storedCodes.first().code)
        assertFalse(decodedMem.savedAlertHistory.first().isActive)

        val recorder = TripSessionRecorder(
            id = "trip-rt",
            adapterType = AdapterType.WIFI,
            deviceLabel = "Wi-Fi 192.168.0.10:35000",
            startTimeMillis = 2_900_000L
        )
        recorder.recordSample(memory.lastTelemetry, memory.lastTelemetryHistory.first())
        recorder.recordRegenMetrics(EvRegenLevel.LEVEL_3, regenKwh = 1.45, consumedKwh = 6.20, peakRegen = 46.5)
        recorder.recordAlerts(listOf(alert))
        recorder.recordDtcs(listOf("P0300"))
        val trip = recorder.snapshot()

        val encodedTrips = HistoryJsonCodec.encodeTripHistory(listOf(trip))
        val decodedTrips = HistoryJsonCodec.decodeTripHistory(encodedTrips)
        assertEquals(1, decodedTrips.size)
        assertEquals("trip-rt", decodedTrips.first().id)
        assertEquals(EvRegenLevel.LEVEL_3, decodedTrips.first().evRegenLevel)
        assertEquals(1.45, decodedTrips.first().regenRecoveredKwh!!, 0.01)
        assertEquals(6.20, decodedTrips.first().driveEnergyConsumedKwh!!, 0.01)
        assertEquals(46.5, decodedTrips.first().peakRegenKw!!, 0.01)
        assertEquals(1, decodedTrips.first().alerts.size)
        assertEquals(listOf("P0300"), decodedTrips.first().dtcCodes)
        assertEquals(1, decodedTrips.first().samples.size)

        val csv = HistoryJsonCodec.exportTripToCsv(decodedTrips.first(), UnitSystem.IMPERIAL)
        assertTrue(csv.contains("# OBD Pulse Trip Export"))
        assertTrue(csv.contains("Speed (mph),Coolant (°F)"))
        assertTrue(csv.contains("EV Regen Level,Level 3 · Strong Regen"))
        assertTrue(csv.contains("Regen Recovered (kWh),1.450"))
        assertTrue(csv.contains("P0300"))
        assertTrue(csv.contains("Coolant Overheat"))
    }

    @Test
    fun `LiveAlertEvaluator seeds saved history and resolves active alerts cleanly`() {
        val evaluator = LiveAlertEvaluator()
        val oldAlert = LiveAlertEvent(
            id = "old-1",
            ruleType = AlertRuleType.LOW_FUEL,
            title = "Low Fuel Level",
            message = "10%",
            severity = AlertSeverity.WARNING,
            currentValueLabel = "10%",
            thresholdLabel = "15%",
            timestampMillis = 5_000L,
            acknowledged = true,
            isActive = true
        )
        evaluator.seedSavedHistory(listOf(oldAlert))
        val resolved = evaluator.resolveAllActive(nowMillis = 6_000L)
        assertEquals(1, resolved.size)
        assertFalse(resolved.first().isActive)
    }
}
