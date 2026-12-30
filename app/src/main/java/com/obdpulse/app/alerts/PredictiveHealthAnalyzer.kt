package com.obdpulse.app.alerts

import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.PredictiveInsight
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * On-device predictive diagnostic analyzer that inspects subtle sensor trends
 * to catch developing issues before a Check Engine light or breakdown happens.
 */
class PredictiveHealthAnalyzer {

    private var fuelTrimAnomalyStreak = 0
    private var lowChargingStreak = 0
    private var activeDrivingStartMillis: Long = 0L

    fun reset() {
        fuelTrimAnomalyStreak = 0
        lowChargingStreak = 0
        activeDrivingStartMillis = 0L
    }

    data class HealthAnalysisResult(
        val healthScore: Int,
        val insights: List<PredictiveInsight>
    )

    fun analyze(
        telemetry: VehicleTelemetry,
        activeAlerts: List<LiveAlertEvent>,
        unitSystem: UnitSystem,
        nowMillis: Long = telemetry.lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
    ): HealthAnalysisResult {
        val insights = mutableListOf<PredictiveInsight>()
        val isEv = telemetry.detectedVehicleType == ResolvedVehicleType.EV

        // 1. Fuel Trim Drift (ICE / Hybrid): sustained |STFT + LTFT| >= 12%
        if (!isEv) {
            val stft = telemetry.shortTermFuelTrimPct
            val ltft = telemetry.longTermFuelTrimPct
            if (stft != null && ltft != null) {
                val combined = stft + ltft
                if (abs(combined) >= 12.0) {
                    fuelTrimAnomalyStreak++
                } else {
                    fuelTrimAnomalyStreak = (fuelTrimAnomalyStreak - 1).coerceAtLeast(0)
                }
                if (fuelTrimAnomalyStreak >= 3) {
                    val direction = if (combined > 0) "Lean" else "Rich"
                    insights += PredictiveInsight(
                        id = "pred_fuel_trim",
                        title = "Early $direction Fuel Trim Drift",
                        detail = "Combined trim is ${"%+.1f".format(combined)}% — possible early vacuum leak, dirty MAF, or injector imbalance before MIL sets.",
                        severity = if (abs(combined) >= 18.0) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                        metricBadge = "${"%+.1f".format(combined)}%"
                    )
                }
            }
        }

        // 2. Thermostat Warmup Anomaly (ICE / Hybrid): driving > 8 mins and coolant < 72 C
        if (!isEv) {
            val isDriving = (telemetry.speedKmh ?: 0.0) > 15.0 || (telemetry.rpm ?: 0.0) > 1100.0
            if (isDriving) {
                if (activeDrivingStartMillis == 0L) activeDrivingStartMillis = nowMillis
                val elapsedMin = (nowMillis - activeDrivingStartMillis) / 60_000.0
                val coolant = telemetry.coolantTempC
                if (elapsedMin >= 8.0 && coolant != null && coolant < 72.0) {
                    insights += PredictiveInsight(
                        id = "pred_thermostat",
                        title = "Slow Coolant Warmup Pattern",
                        detail = "Coolant is ${unitSystem.formatTemp(coolant)} after ${elapsedMin.roundToInt()} min of driving — thermostat may be sticking open.",
                        severity = AlertSeverity.WARNING,
                        metricBadge = unitSystem.formatTemp(coolant)
                    )
                }
            }
        }

        // 3. 12V Charging System / Alternator / DC-DC Converter Watch
        val systemActive = isEv || (telemetry.rpm ?: 0.0) > 700.0
        val v12 = telemetry.batteryVoltage
        if (systemActive && v12 != null) {
            if (v12 in 10.0..13.0) {
                lowChargingStreak++
            } else {
                lowChargingStreak = (lowChargingStreak - 1).coerceAtLeast(0)
            }
            if (lowChargingStreak >= 4) {
                insights += PredictiveInsight(
                    id = "pred_12v_charging",
                    title = if (isEv) "12V DC-DC Charging Weak" else "Weak Alternator Charging Trend",
                    detail = "12V bus sits at ${"%.1f".format(v12)}V while active (healthy is 13.5–14.5V). Test battery/charging health soon.",
                    severity = if (v12 < 12.1) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    metricBadge = "${"%.1f".format(v12)}V"
                )
            }
        }

        // 4. EV Pack Balance & Thermal Watch
        if (telemetry.detectedVehicleType == ResolvedVehicleType.EV || telemetry.detectedVehicleType == ResolvedVehicleType.HYBRID) {
            val deltaMv = telemetry.hvCellDeltaMv
            if (deltaMv != null && deltaMv >= 38.0) {
                insights += PredictiveInsight(
                    id = "pred_ev_cell_balance",
                    title = "HV Cell Balancing Needed",
                    detail = "Cell voltage spread is ${deltaMv.roundToInt()} mV. Charge slowly to 100% on AC to allow BMS cell balancing.",
                    severity = if (deltaMv >= 80.0) AlertSeverity.CRITICAL else AlertSeverity.WARNING,
                    metricBadge = "${deltaMv.roundToInt()} mV"
                )
            }
            val soh = telemetry.hvSohPct
            if (soh != null && soh < 85.0) {
                insights += PredictiveInsight(
                    id = "pred_ev_soh",
                    title = "HV Battery Capacity Aging",
                    detail = "Reported battery State of Health is ${"%.1f".format(soh)}%.",
                    severity = AlertSeverity.WARNING,
                    metricBadge = "${"%.1f".format(soh)}% SoH"
                )
            }
        }

        // Compute 0..100 overall vehicle health score
        var score = 100
        if (telemetry.milOn) score -= 25
        score -= (telemetry.ecuDtcCount.coerceAtMost(4) * 7)
        activeAlerts.forEach { alert ->
            score -= if (alert.severity == AlertSeverity.CRITICAL) 15 else 7
        }
        insights.forEach { insight ->
            score -= if (insight.severity == AlertSeverity.CRITICAL) 10 else 5
        }

        return HealthAnalysisResult(
            healthScore = score.coerceIn(15, 100),
            insights = insights
        )
    }
}
