package com.obdpulse.app.obd.analytics

import com.obdpulse.app.alerts.PredictiveHealthAnalyzer
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.ZeroToTargetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveMetricsAndPredictiveTest {

    @Test
    fun `DriveMetricsTracker runs automatic 0-100 sprint timer and computes efficiency`() {
        val tracker = DriveMetricsTracker()

        // Stopped -> ARMED
        val armed = tracker.update(
            telemetry = VehicleTelemetry(speedKmh = 0.0, mafGramsPerSec = 3.0, lastUpdatedMillis = 1000L),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100
        )
        assertEquals(ZeroToTargetState.ARMED, armed.state.sprintState)
        assertNull(armed.state.regenCoaching)

        // Launch -> RUNNING
        val running = tracker.update(
            telemetry = VehicleTelemetry(speedKmh = 12.0, mafGramsPerSec = 18.0, rpm = 3200.0, lastUpdatedMillis = 2000L),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100
        )
        assertEquals(ZeroToTargetState.RUNNING, running.state.sprintState)
        assertTrue(running.state.instantEfficiencyLabel.contains("L/100km"))

        // Hits 102 km/h after 7.5 seconds -> COMPLETED
        val done = tracker.update(
            telemetry = VehicleTelemetry(speedKmh = 102.0, mafGramsPerSec = 42.0, rpm = 5200.0, lastUpdatedMillis = 9500L),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100
        )
        assertEquals(ZeroToTargetState.COMPLETED, done.state.sprintState)
        assertEquals(7.5, done.state.bestSprintSec!!, 0.01)
        assertFalse(done.hardBrakingDetected)

        // Sudden drop from 102 to 65 km/h in 1.0s -> hard braking detected
        val brake = tracker.update(
            telemetry = VehicleTelemetry(speedKmh = 65.0, lastUpdatedMillis = 10500L),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100
        )
        assertTrue(brake.hardBrakingDetected)
    }

    @Test
    fun `DriveMetricsTracker formats EV Wh per km efficiency and tracks regen recovery and coaching`() {
        val tracker = DriveMetricsTracker()
        // Step 1: Highway cruise drawing 36 kW at 85 km/h -> recommends Level 0 Coast
        val out1 = tracker.update(
            telemetry = VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                speedKmh = 85.0,
                hvSocPct = 72.0,
                hvPowerKw = 36.0,
                hvBatteryMaxTempC = 31.0,
                lastUpdatedMillis = 2000L
            ),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100,
            evRegenLevel = EvRegenLevel.LEVEL_2
        )
        val c1 = out1.state.regenCoaching
        assertNotNull(c1)
        assertEquals(EvRegenLevel.LEVEL_0, c1!!.recommendedLevel)
        assertFalse(c1.isRegenActive)
        assertTrue(c1.rangeTips.isNotEmpty())

        // Step 2: 5 seconds later, braking/decelerating from 85 to 40 km/h with -36 kW regen
        val out2 = tracker.update(
            telemetry = VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                speedKmh = 40.0,
                hvSocPct = 72.0,
                hvPowerKw = -36.0,
                hvBatteryMaxTempC = 31.0,
                lastUpdatedMillis = 7000L
            ),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100,
            evRegenLevel = EvRegenLevel.LEVEL_3
        )
        val c2 = out2.state.regenCoaching!!
        assertTrue(c2.isRegenActive)
        assertEquals(36.0, c2.liveRegenKw, 0.01)
        assertEquals(36.0, c2.peakRegenKw, 0.01)
        assertTrue(c2.regenRecoveredKwh > 0.04) // 36 kW * (5/3600) h = 0.05 kWh
        assertTrue(c2.rangeRecoveredKm > 0.1)
        assertEquals(EvRegenLevel.LEVEL_3, c2.recommendedLevel)

        // Step 3: High SoC (98%) -> BMS regen limiting warning active
        val out3 = tracker.update(
            telemetry = VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                speedKmh = 50.0,
                hvSocPct = 98.0,
                hvPowerKw = -4.0,
                hvBatteryMaxTempC = 28.0,
                lastUpdatedMillis = 9000L
            ),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100,
            evRegenLevel = EvRegenLevel.LEVEL_3
        )
        val c3 = out3.state.regenCoaching!!
        assertTrue(c3.isBmsRegenLimited)
        assertNotNull(c3.bmsLimitReason)
        assertEquals(EvRegenLevel.LEVEL_1, c3.recommendedLevel)
    }

    @Test
    fun `DriveMetricsTracker formats EV Wh per km baseline efficiency`() {
        val tracker = DriveMetricsTracker()
        val out = tracker.update(
            telemetry = VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                speedKmh = 60.0,
                hvPowerKw = 12.0,
                lastUpdatedMillis = 2000L
            ),
            unitSystem = UnitSystem.METRIC,
            predictiveInsights = emptyList(),
            healthScore = 100
        )
        assertEquals("200 Wh/km", out.state.instantEfficiencyLabel)
    }

    @Test
    fun `PredictiveHealthAnalyzer catches fuel trim drift, slow warmup, and EV imbalance`() {
        val analyzer = PredictiveHealthAnalyzer()

        // Sustained lean fuel trim drift across 3 ticks + slow warmup after 9 minutes
        val baseTime = 1_000_000L
        analyzer.analyze(
            VehicleTelemetry(speedKmh = 50.0, rpm = 2200.0, coolantTempC = 65.0, shortTermFuelTrimPct = 9.0, longTermFuelTrimPct = 6.0, batteryVoltage = 12.5, lastUpdatedMillis = baseTime),
            emptyList(),
            UnitSystem.METRIC,
            nowMillis = baseTime
        )
        analyzer.analyze(
            VehicleTelemetry(speedKmh = 55.0, rpm = 2300.0, coolantTempC = 67.0, shortTermFuelTrimPct = 8.5, longTermFuelTrimPct = 6.5, batteryVoltage = 12.4, lastUpdatedMillis = baseTime + 1000L),
            emptyList(),
            UnitSystem.METRIC,
            nowMillis = baseTime + 1000L
        )
        analyzer.analyze(
            VehicleTelemetry(speedKmh = 58.0, rpm = 2300.0, coolantTempC = 68.0, shortTermFuelTrimPct = 9.0, longTermFuelTrimPct = 6.0, batteryVoltage = 12.4, lastUpdatedMillis = baseTime + 2000L),
            emptyList(),
            UnitSystem.METRIC,
            nowMillis = baseTime + 2000L
        )
        val after9Min = analyzer.analyze(
            VehicleTelemetry(speedKmh = 60.0, rpm = 2400.0, coolantTempC = 69.0, shortTermFuelTrimPct = 9.5, longTermFuelTrimPct = 6.0, batteryVoltage = 12.3, lastUpdatedMillis = baseTime + 540_000L),
            emptyList(),
            UnitSystem.METRIC,
            nowMillis = baseTime + 540_000L
        )
        assertTrue(after9Min.insights.any { it.id == "pred_fuel_trim" })
        assertTrue(after9Min.insights.any { it.id == "pred_thermostat" })
        assertTrue(after9Min.insights.any { it.id == "pred_12v_charging" })
        assertTrue(after9Min.healthScore < 90)

        // EV cell imbalance insight
        val evAnalyzer = PredictiveHealthAnalyzer()
        val evResult = evAnalyzer.analyze(
            VehicleTelemetry(
                detectedVehicleType = ResolvedVehicleType.EV,
                hvCellDeltaMv = 88.0,
                hvSohPct = 82.5,
                batteryVoltage = 14.0
            ),
            emptyList(),
            UnitSystem.METRIC
        )
        val cellInsight = evResult.insights.firstOrNull { it.id == "pred_ev_cell_balance" }
        assertNotNull(cellInsight)
        assertEquals(AlertSeverity.CRITICAL, cellInsight!!.severity)
        assertTrue(evResult.insights.any { it.id == "pred_ev_soh" })
    }
}
