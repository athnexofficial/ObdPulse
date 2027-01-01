package com.obdpulse.app.data

import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AuditCheckItem
import com.obdpulse.app.model.AuditCheckSeverity
import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.CarCodingBackupRecord
import com.obdpulse.app.model.CustomPidCategory
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.CustomPidReading
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.ServiceCategory
import com.obdpulse.app.model.ServiceReminderItem
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.TripSessionRecorder
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.integration.TelemetryStreamBridge
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeGpxAndCodingCodecTest {

    @Test
    fun `HistoryJsonCodec round-trips Custom PIDs, Service Reminders, Coding Backups, and Audit Report`() {
        val pids = listOf(
            CustomPidDefinition(
                id = "c1",
                name = "Oil Temp",
                shortName = "Oil",
                modeAndPid = "015C",
                equation = "A-40",
                unit = "C",
                canTxHeader = "7E0",
                category = CustomPidCategory.ENGINE_TRANS,
                enabled = true,
                pinnedToDashboard = true
            )
        )
        val decodedPids = HistoryJsonCodec.decodeCustomPids(HistoryJsonCodec.encodeCustomPids(pids))
        assertEquals(pids, decodedPids)

        val reminders = listOf(
            ServiceReminderItem(
                id = "svc1",
                title = "Brake Fluid Flush",
                category = ServiceCategory.BRAKES,
                intervalDays = 730,
                lastServicedMillis = 1_700_000_000_000L,
                notes = "DOT4 LV"
            )
        )
        val decodedReminders = HistoryJsonCodec.decodeServiceReminders(
            HistoryJsonCodec.encodeServiceReminders(reminders)
        )
        assertEquals(reminders, decodedReminders)

        val backups = listOf(
            CarCodingBackupRecord(
                entryId = "code_auto_lock",
                title = "Auto-Lock Doors",
                platformTag = "Universal UDS",
                originalHexPayload = "01",
                appliedHexPayload = "00",
                appliedOptionLabel = "Disabled",
                timestampMillis = 1_700_000_123_000L
            )
        )
        val decodedBackups = HistoryJsonCodec.decodeCodingBackups(
            HistoryJsonCodec.encodeCodingBackups(backups)
        )
        assertEquals(backups, decodedBackups)

        val report = PrePurchaseAuditReport(
            timestampMillis = 1_700_000_500_000L,
            vin = "5YJ3E1EA1NF098765",
            vehicleType = ResolvedVehicleType.EV,
            verdict = AuditVerdict.PASS,
            overallScore = 96,
            distanceSinceClearKm = 2400.0,
            warmupsSinceClear = 45,
            checks = listOf(AuditCheckItem("EV Battery", "HEALTHY", "SoH 95%", AuditCheckSeverity.INFO)),
            summaryNarrative = "Pack & modules look clean."
        )
        val text = HistoryJsonCodec.exportPrePurchaseAuditReport(report, UnitSystem.METRIC)
        assertTrue(text.contains("5YJ3E1EA1NF098765"))
        assertTrue("Expected score in report:\n$text", text.contains("96/100"))
        assertTrue(text.contains("Pack & modules look clean."))
    }

    @Test
    fun `TripSessionRecorder computes GPS distance, elevation gain, and exports valid GPX XML`() {
        val recorder = TripSessionRecorder(
            adapterType = AdapterType.USB_OTG,
            deviceLabel = "OBDLink EX USB"
        )
        val t = VehicleTelemetry(
            speedKmh = 62.0,
            detectedVehicleType = ResolvedVehicleType.EV,
            hvSocPct = 78.0,
            hvPowerKw = -14.5,
            lastUpdatedMillis = 1_700_000_000_000L
        )
        recorder.recordSample(
            t,
            TelemetrySample(
                timestampMillis = 1_700_000_000_000L,
                rpm = null,
                speedKmh = 60f,
                coolantTempC = null,
                batteryVoltage = 14.1f,
                engineLoadPct = null,
                mafGramsPerSec = null,
                hvSocPct = 78f,
                hvPowerKw = -14.5f,
                latitude = 12.9716,
                longitude = 77.5946,
                altitudeMeters = 900.0
            )
        )
        recorder.recordSample(
            t,
            TelemetrySample(
                timestampMillis = 1_700_000_060_000L,
                rpm = null,
                speedKmh = 64f,
                coolantTempC = null,
                batteryVoltage = 14.1f,
                engineLoadPct = null,
                mafGramsPerSec = null,
                hvSocPct = 78.5f,
                hvPowerKw = 12.0f,
                latitude = 12.9806,
                longitude = 77.5946,
                altitudeMeters = 925.0
            )
        )

        val trip = recorder.snapshot()
        assertTrue(trip.hasGpsRoute)
        assertTrue((trip.gpsDistanceKm ?: 0.0) > 0.8)
        assertEquals(25.0, trip.elevationGainMeters ?: 0.0, 0.01)

        val gpx = HistoryJsonCodec.exportTripToGpx(trip)
        assertTrue(gpx.contains("<gpx"))
        assertTrue("Expected lat/lon in GPX:\n$gpx", gpx.contains("lat=\"12.9716") && gpx.contains("lon=\"77.5946"))
        assertTrue("Expected ele in GPX:\n$gpx", gpx.contains("<ele>925"))

        val roundTripped = HistoryJsonCodec.decodeTripHistory(
            HistoryJsonCodec.encodeTripHistory(listOf(trip))
        ).first()
        assertTrue(roundTripped.hasGpsRoute)
        assertEquals(25.0, roundTripped.elevationGainMeters ?: 0.0, 0.01)
    }

    @Test
    fun `TelemetryStreamBridge builds valid ABRP and Webhook JSON payloads`() {
        val telemetry = VehicleTelemetry(
            vin = "5YJ3E1EA1NF098765",
            speedKmh = 72.0,
            batteryVoltage = 14.2,
            hvSocPct = 68.4,
            hvPowerKw = -18.5,
            hvSohPct = 95.2,
            hvBatteryMaxTempC = 31.0,
            hvVoltage = 392.0,
            isCharging = false,
            detectedVehicleType = ResolvedVehicleType.EV,
            lastUpdatedMillis = 1_700_000_000_000L
        )
        val abrpObj = JSONObject(
            TelemetryStreamBridge.buildAbrpTlmJson(
                telemetry = telemetry,
                lat = 12.9716,
                lon = 77.5946,
                carModel = "tata:nexon:ev:24"
            )
        )
        assertEquals(68.4, abrpObj.getDouble("soc"), 0.1)
        assertEquals(-18.5, abrpObj.getDouble("power"), 0.1)
        assertEquals("tata:nexon:ev:24", abrpObj.getString("car_model"))

        val readings = listOf(
            CustomPidReading(
                definition = CustomPidDefinition("p1", "Baro", "Baro", "0133", "A", "kPa"),
                numericValue = 101.0,
                formattedValue = "101"
            )
        )
        val hookObj = JSONObject(
            TelemetryStreamBridge.buildWebhookPayloadJson(
                telemetry = telemetry,
                customPids = readings,
                dtcs = listOf("P0171"),
                lat = 12.9716,
                lon = 77.5946,
                altitudeMeters = 910.0
            )
        )
        assertEquals("obd_pulse", hookObj.getString("source"))
        assertEquals(18.5, hookObj.getDouble("evRegenPowerKw"), 0.1)
        assertEquals(101.0, hookObj.getJSONObject("customPids").getDouble("Baro"), 0.01)
    }

    @Test
    fun `HistoryJsonCodec round-trips Saved Second-Hand Car Audits vault and exports full Buyer Report`() {
        val audit = PrePurchaseAuditReport(
            id = "audit_ev_1",
            timestampMillis = 1_700_123_456_000L,
            vehicleLabel = "2022 Tata Nexon EV Max",
            askingPriceOrNotes = "Rs 13.5L",
            vin = "5YJ3E1EA1NF098765",
            vehicleType = ResolvedVehicleType.EV,
            verdict = AuditVerdict.FAIL,
            overallScore = 45,
            recentResetSuspected = false,
            odometerMismatchSuspected = true,
            ecuOdometerKm = 48500.0,
            clusterOdometerKm = 21000.0,
            distanceSinceClearKm = 3200.0,
            warmupsSinceClear = 52,
            timeSinceClearMinutes = 1400,
            voltage12V = 11.85,
            evSohPct = 91.2,
            evCellDeltaMv = 48.0,
            evPackVoltageV = 356.4,
            evMaxTempC = 34.0,
            evEstRangeKm = 245.0,
            buyerChecklist = com.obdpulse.app.model.UsedCarAuditDraft.defaultChecklist().map { item ->
                if (item.id == "vin_rc") {
                    item.copy(state = com.obdpulse.app.model.BuyerCheckState.VERIFIED_OK)
                } else {
                    item
                }
            },
            checks = listOf(
                AuditCheckItem("Main HV Traction Battery", "91.2%", "Healthy traction pack", AuditCheckSeverity.INFO),
                AuditCheckItem("Other Battery — 12V Auxiliary", "11.85 V", "Weak 12V battery", AuditCheckSeverity.WARNING)
            ),
            summaryNarrative = "ECU odometer shows rollback despite healthy HV pack."
        )

        val encoded = HistoryJsonCodec.encodeSavedCarAudits(listOf(audit))
        val decoded = HistoryJsonCodec.decodeSavedCarAudits(encoded)
        assertEquals(listOf(audit), decoded)

        val reportText = HistoryJsonCodec.exportPrePurchaseAuditReport(audit, UnitSystem.METRIC)
        assertTrue(reportText.contains("2022 Tata Nexon EV Max"))
        assertTrue(reportText.contains("Rs 13.5L"))
        assertTrue(reportText.contains("48500") || reportText.contains("48,500"))
        assertTrue(reportText.contains("91.2%"))
        assertTrue(reportText.contains("11.85 V"))
        assertTrue(reportText.contains("RC Book & Chassis Plate VIN Matches ECU"))
    }
}
