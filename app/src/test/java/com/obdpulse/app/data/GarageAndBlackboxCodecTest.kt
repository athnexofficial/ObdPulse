package com.obdpulse.app.data

import com.obdpulse.app.alerts.LiveAlertEvaluator
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.IncidentBlackboxRecord
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.TelemetrySample
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleGarageProfile
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GarageAndBlackboxCodecTest {

    @Test
    fun `HistoryJsonCodec round-trips Garage profiles and Blackbox snapshots`() {
        val garage = listOf(
            VehicleGarageProfile(
                id = "car-ev-1",
                displayName = "2025 Nexon EV",
                vin = "5YJ3E1EA1NF098765",
                adapterType = AdapterType.BLUETOOTH_LE,
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                deviceLabel = "Vgate iCar Pro BLE",
                powertrainMode = VehiclePowertrainMode.EV,
                evUdsProfile = EvUdsProfile.TATA_MAHINDRA_CUSTOM,
                customEvCanConfig = CustomEvCanConfig("7E4", "7EC", "220105"),
                regenLevel = EvRegenLevel.LEVEL_3,
                autoReconnect = true,
                bestZeroToTargetSec = 7.9,
                lastConnectedMillis = 123_456L
            )
        )
        val decodedGarage = HistoryJsonCodec.decodeGarageProfiles(HistoryJsonCodec.encodeGarageProfiles(garage))
        assertEquals(1, decodedGarage.size)
        assertEquals("2025 Nexon EV", decodedGarage.first().displayName)
        assertEquals(VehiclePowertrainMode.EV, decodedGarage.first().powertrainMode)
        assertEquals("220105", decodedGarage.first().customEvCanConfig.pollCommand)
        assertEquals(EvRegenLevel.LEVEL_3, decodedGarage.first().regenLevel)
        assertTrue(decodedGarage.first().autoReconnect)
        assertEquals(7.9, decodedGarage.first().bestZeroToTargetSec!!, 0.01)

        val blackbox = listOf(
            IncidentBlackboxRecord(
                id = "bb-1",
                timestampMillis = 999_000L,
                triggerTitle = "EV Pack Overheat",
                severity = AlertSeverity.CRITICAL,
                vehicleLabel = "2025 Nexon EV",
                vehicleType = ResolvedVehicleType.EV,
                speedKmh = 95.0,
                hvSocPct = 42.0,
                hvPowerKw = 68.5,
                battery12v = 13.8,
                samples = listOf(
                    TelemetrySample(998_000L, null, 94f, null, 13.8f, null, null, hvSocPct = 42f, hvPowerKw = 68f, hvBatteryMaxTempC = 54f)
                )
            )
        )
        val decodedBb = HistoryJsonCodec.decodeBlackboxRecords(HistoryJsonCodec.encodeBlackboxRecords(blackbox))
        assertEquals(1, decodedBb.size)
        assertEquals(ResolvedVehicleType.EV, decodedBb.first().vehicleType)
        assertEquals(42.0, decodedBb.first().hvSocPct!!, 0.01)
        assertEquals(54f, decodedBb.first().samples.first().hvBatteryMaxTempC!!, 0.01f)
    }

    @Test
    fun `LiveAlertEvaluator triggers EV rules and filters irrelevant ICE rules on EVs`() {
        val evaluator = LiveAlertEvaluator()
        val rules = AlertRuleType.entries.map { AlertRule(it) }

        val evRes = evaluator.evaluate(
            telemetry = VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                hvBatteryMaxTempC = 53.0,
                hvCellDeltaMv = 100.0,
                hvSocPct = 6.0,
                // Even if coolantTempC somehow held stale value, EV mode ignores ICE coolant rule
                coolantTempC = 115.0
            ),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 5000L
        )
        assertTrue(evRes.activeAlerts.any { it.ruleType == AlertRuleType.HV_BATTERY_OVERHEAT && it.severity == AlertSeverity.CRITICAL })
        assertTrue(evRes.activeAlerts.any { it.ruleType == AlertRuleType.HV_CELL_IMBALANCE && it.severity == AlertSeverity.CRITICAL })
        assertTrue(evRes.activeAlerts.any { it.ruleType == AlertRuleType.HV_LOW_SOC && it.severity == AlertSeverity.CRITICAL })
        assertTrue(evRes.activeAlerts.none { it.ruleType == AlertRuleType.COOLANT_OVERHEAT })
    }
}
