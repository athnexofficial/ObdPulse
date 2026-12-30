package com.obdpulse.app.obd.analytics

import com.obdpulse.app.model.DriveMetricsState
import com.obdpulse.app.model.PredictiveInsight
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.ZeroToTargetState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes real-time Eco-Driving score, Fuel/EV energy economy, automatic 0-100 km/h (0-60 mph)
 * performance timer, and detects sudden hard-braking events for Blackbox snapshots.
 */
class DriveMetricsTracker {

    private var bestSprintSec: Double? = null
    private var sprintState: ZeroToTargetState = ZeroToTargetState.IDLE
    private var sprintStartMillis: Long = 0L
    private var currentSprintSec: Double? = null

    private var lastSpeedKmh: Double? = null
    private var lastSpeedTimeMillis: Long = 0L
    private var lastThrottlePct: Double? = null

    private var econSamplesSum: Double = 0.0
    private var econSamplesCount: Int = 0
    private var ecoPenaltyAccum: Double = 0.0
    private var ecoSampleCount: Int = 0

    fun reset(savedBestSprintSec: Double? = null) {
        bestSprintSec = savedBestSprintSec
        sprintState = ZeroToTargetState.IDLE
        sprintStartMillis = 0L
        currentSprintSec = null
        lastSpeedKmh = null
        lastSpeedTimeMillis = 0L
        lastThrottlePct = null
        econSamplesSum = 0.0
        econSamplesCount = 0
        ecoPenaltyAccum = 0.0
        ecoSampleCount = 0
    }

    fun resetSprintOnly() {
        sprintState = ZeroToTargetState.IDLE
        sprintStartMillis = 0L
        currentSprintSec = null
    }

    data class UpdateOutput(
        val state: DriveMetricsState,
        val hardBrakingDetected: Boolean
    )

    fun update(
        telemetry: VehicleTelemetry,
        unitSystem: UnitSystem,
        predictiveInsights: List<PredictiveInsight>,
        healthScore: Int
    ): UpdateOutput {
        val now = telemetry.lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val speed = telemetry.speedKmh
        val isEv = telemetry.detectedVehicleType == ResolvedVehicleType.EV

        // 1. Hard braking detection (> 22 km/h drop in <= 1.2s)
        var hardBraking = false
        if (speed != null && lastSpeedKmh != null && lastSpeedTimeMillis > 0L) {
            val dtSec = (now - lastSpeedTimeMillis) / 1000.0
            val drop = lastSpeedKmh!! - speed
            if (dtSec in 0.15..1.5 && (drop / dtSec) >= 20.0) {
                hardBraking = true
            }
        }

        // 2. 0-100 km/h (or 0-60 mph) Sprint Timer
        val targetKmh = unitSystem.sprintTargetKmh()
        if (speed != null) {
            when (sprintState) {
                ZeroToTargetState.IDLE, ZeroToTargetState.COMPLETED -> {
                    if (speed <= 1.5) {
                        sprintState = ZeroToTargetState.ARMED
                        currentSprintSec = null
                    }
                }
                ZeroToTargetState.ARMED -> {
                    if (speed >= 3.0) {
                        sprintState = ZeroToTargetState.RUNNING
                        sprintStartMillis = now
                        currentSprintSec = 0.0
                    }
                }
                ZeroToTargetState.RUNNING -> {
                    if (speed <= 1.0 && (now - sprintStartMillis) > 1500L) {
                        // Aborted launch
                        sprintState = ZeroToTargetState.ARMED
                        currentSprintSec = null
                    } else {
                        val elapsed = (now - sprintStartMillis) / 1000.0
                        currentSprintSec = elapsed
                        if (speed >= targetKmh) {
                            sprintState = ZeroToTargetState.COMPLETED
                            bestSprintSec = minOf(bestSprintSec ?: elapsed, elapsed)
                        }
                    }
                }
            }
        }

        // 3. Instant & Average Fuel Economy / EV Consumption
        var instantLabel = "--"
        var avgLabel = "--"
        if (isEv) {
            val powerKw = telemetry.hvPowerKw
            if (speed != null && speed >= 5.0 && powerKw != null) {
                val whPerKm = (powerKw * 1000.0) / speed
                instantLabel = unitSystem.formatEvEfficiency(whPerKm)
                if (whPerKm in -400.0..800.0) {
                    econSamplesSum += whPerKm
                    econSamplesCount++
                }
            } else if (telemetry.isCharging && telemetry.chargingPowerKw != null) {
                instantLabel = "+${"%.1f".format(telemetry.chargingPowerKw)} kW"
            }
            if (econSamplesCount > 0) {
                avgLabel = unitSystem.formatEvEfficiency(econSamplesSum / econSamplesCount)
            }
        } else {
            val maf = telemetry.mafGramsPerSec
            if (speed != null && speed >= 5.0 && maf != null && maf > 0.2) {
                // Gasoline stoichiometry: AFR 14.7, fuel density ~745 g/L
                val litersPerHour = ((maf / 14.7) / 745.0) * 3600.0
                val lPer100Km = ((litersPerHour / speed) * 100.0).coerceIn(1.0, 45.0)
                instantLabel = unitSystem.formatFuelEconomy(lPer100Km)
                econSamplesSum += lPer100Km
                econSamplesCount++
            }
            if (econSamplesCount > 0) {
                avgLabel = unitSystem.formatFuelEconomy(econSamplesSum / econSamplesCount)
            }
        }

        // 4. Eco Driving Score (0..100)
        if (speed != null && speed > 3.0) {
            ecoSampleCount++
            var stepPenalty = 0.0
            if (isEv) {
                val kw = telemetry.hvPowerKw ?: 0.0
                if (kw > 65.0) stepPenalty += 18.0 else if (kw > 40.0) stepPenalty += 7.0
                if (kw < -5.0) stepPenalty -= 4.0 // Regen bonus
            } else {
                val rpm = telemetry.rpm ?: 0.0
                val throttle = telemetry.throttlePct ?: 0.0
                if (rpm > 4000.0) stepPenalty += 20.0 else if (rpm > 3000.0) stepPenalty += 8.0
                if (throttle > 65.0) stepPenalty += 14.0
                if (lastThrottlePct != null && abs(throttle - lastThrottlePct!!) > 25.0) {
                    stepPenalty += 10.0
                }
            }
            if (speed > 115.0) stepPenalty += 12.0
            if (hardBraking) stepPenalty += 25.0
            ecoPenaltyAccum += stepPenalty.coerceAtLeast(0.0)
        }
        val ecoScore = if (ecoSampleCount == 0) {
            100
        } else {
            (100.0 - (ecoPenaltyAccum / ecoSampleCount)).roundToInt().coerceIn(20, 100)
        }

        lastSpeedKmh = speed
        lastSpeedTimeMillis = now
        lastThrottlePct = telemetry.throttlePct

        return UpdateOutput(
            state = DriveMetricsState(
                healthScore = healthScore,
                ecoScore = ecoScore,
                instantEfficiencyLabel = instantLabel,
                tripAvgEfficiencyLabel = avgLabel,
                sprintState = sprintState,
                currentSprintSec = currentSprintSec,
                bestSprintSec = bestSprintSec,
                predictiveInsights = predictiveInsights
            ),
            hardBrakingDetected = hardBraking
        )
    }
}
