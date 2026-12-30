package com.obdpulse.app.alerts

import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveAlertEvaluatorTest {

    private fun defaultRules(): List<AlertRule> = AlertRuleType.entries.map { AlertRule(type = it) }

    @Test
    fun `triggers warning then escalates to critical then resolves with hysteresis`() {
        val evaluator = LiveAlertEvaluator()
        val rules = defaultRules()

        // 1. Healthy baseline
        val t0 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 90.0, batteryVoltage = 14.1, rpm = 2200.0, speedKmh = 60.0),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 1000L
        )
        assertTrue(t0.newlyTriggered.isEmpty())
        assertTrue(t0.activeAlerts.isEmpty())

        // 2. Coolant hits warning (102 C)
        val t1 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 102.0, batteryVoltage = 14.1),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 2000L
        )
        assertEquals(1, t1.newlyTriggered.size)
        assertEquals(AlertSeverity.WARNING, t1.newlyTriggered.first().severity)
        assertEquals(1, t1.activeAlerts.size)

        // 3. Stays at 103 C -> no duplicate trigger
        val t2 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 103.0, batteryVoltage = 14.1),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 3000L
        )
        assertTrue(t2.newlyTriggered.isEmpty())
        assertEquals(1, t2.activeAlerts.size)

        // 4. Escalates to critical (110 C) -> triggers immediate escalation notification
        val t3 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 110.0, batteryVoltage = 14.1),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 4000L
        )
        assertEquals(1, t3.newlyTriggered.size)
        assertEquals(AlertSeverity.CRITICAL, t3.newlyTriggered.first().severity)

        // 5. Drops to 99 C (within 2C hysteresis of 100 C) -> stays active until below 98 C
        val t4 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 99.0, batteryVoltage = 14.1),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 5000L
        )
        assertEquals(1, t4.activeAlerts.size)

        // 6. Cools down to 95 C -> resolves active alert and keeps history entry
        val t5 = evaluator.evaluate(
            telemetry = VehicleTelemetry(coolantTempC = 95.0, batteryVoltage = 14.1),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 6000L
        )
        assertTrue(t5.activeAlerts.isEmpty())
        assertEquals(1, t5.history.size)
        assertFalse(t5.history.first().isActive)
    }

    @Test
    fun `triggers low battery and live Check Engine DTC alert`() {
        val evaluator = LiveAlertEvaluator()
        val rules = defaultRules()

        val result = evaluator.evaluate(
            telemetry = VehicleTelemetry(
                batteryVoltage = 11.1,
                milOn = true,
                ecuDtcCount = 1
            ),
            rules = rules,
            unitSystem = UnitSystem.IMPERIAL,
            discoveredDtcCodes = listOf("P0300"),
            nowMillis = 10_000L
        )

        assertEquals(2, result.newlyTriggered.size)
        assertTrue(result.activeAlerts.any { it.ruleType == AlertRuleType.LOW_BATTERY && it.severity == AlertSeverity.CRITICAL })
        assertTrue(result.activeAlerts.any { it.ruleType == AlertRuleType.CHECK_ENGINE_DTC && it.title.contains("P0300") })
    }

    @Test
    fun `respects cooldown window on rapid oscillation`() {
        val evaluator = LiveAlertEvaluator()
        val rules = defaultRules()

        val first = evaluator.evaluate(
            telemetry = VehicleTelemetry(rpm = 6000.0),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 10_000L
        )
        assertEquals(1, first.newlyTriggered.size)

        // Drops well below hysteresis -> resolved
        evaluator.evaluate(
            telemetry = VehicleTelemetry(rpm = 2000.0),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 12_000L
        )

        // Re-triggers within 25s cooldown -> active in banner/list, but suppresses notification spam
        val quickRetrigger = evaluator.evaluate(
            telemetry = VehicleTelemetry(rpm = 5800.0),
            rules = rules,
            unitSystem = UnitSystem.METRIC,
            nowMillis = 15_000L
        )
        assertEquals(1, quickRetrigger.activeAlerts.size)
        assertTrue(quickRetrigger.newlyTriggered.isEmpty())
    }
}
