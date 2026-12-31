package com.obdpulse.app.obd.analytics

import com.obdpulse.app.model.DriveMetricsState
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.PredictiveInsight
import com.obdpulse.app.model.RegenRangeCoaching
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.model.ZeroToTargetState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Computes real-time Eco-Driving score, Fuel/EV energy economy, EV regeneration recovery (kWh)
 * & Range Coaching, automatic 0-100 km/h (0-60 mph) performance timer, and hard-braking detection.
 */
class DriveMetricsTracker {

    private var bestSprintSec: Double? = null
    private var sprintState: ZeroToTargetState = ZeroToTargetState.IDLE
    private var sprintStartMillis: Long = 0L
    private var currentSprintSec: Double? = null

    private var lastSpeedKmh: Double? = null
    private var lastSpeedTimeMillis: Long = 0L
    private var lastEnergyTimeMillis: Long = 0L
    private var lastThrottlePct: Double? = null

    private var econSamplesSum: Double = 0.0
    private var econSamplesCount: Int = 0
    private var ecoPenaltyAccum: Double = 0.0
    private var ecoSampleCount: Int = 0

    // EV / Hybrid Regeneration & Energy Recovery accumulators
    private var regenRecoveredKwh: Double = 0.0
    private var driveEnergyConsumedKwh: Double = 0.0
    private var peakRegenKw: Double = 0.0
    private val recentSpeeds = ArrayDeque<Double>()

    fun reset(savedBestSprintSec: Double? = null) {
        bestSprintSec = savedBestSprintSec
        sprintState = ZeroToTargetState.IDLE
        sprintStartMillis = 0L
        currentSprintSec = null
        lastSpeedKmh = null
        lastSpeedTimeMillis = 0L
        lastEnergyTimeMillis = 0L
        lastThrottlePct = null
        econSamplesSum = 0.0
        econSamplesCount = 0
        ecoPenaltyAccum = 0.0
        ecoSampleCount = 0
        regenRecoveredKwh = 0.0
        driveEnergyConsumedKwh = 0.0
        peakRegenKw = 0.0
        recentSpeeds.clear()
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
        healthScore: Int,
        evRegenLevel: EvRegenLevel = EvRegenLevel.LEVEL_2
    ): UpdateOutput {
        val now = telemetry.lastUpdatedMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        val speed = telemetry.speedKmh
        val isEv = telemetry.detectedVehicleType == ResolvedVehicleType.EV
        val isHybrid = telemetry.detectedVehicleType == ResolvedVehicleType.HYBRID
        val isEvOrHybrid = isEv || isHybrid

        if (speed != null) {
            recentSpeeds.addLast(speed)
            while (recentSpeeds.size > 12) {
                recentSpeeds.removeFirst()
            }
        }

        // 1. Hard braking detection (> 20 km/h/s drop)
        var hardBraking = false
        val isDecelerating = speed != null && lastSpeedKmh != null && (lastSpeedKmh!! - speed) >= 4.0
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
                if (!telemetry.isCharging && kw < -3.0) stepPenalty -= 4.0 // Regen bonus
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

        // 5. EV / Hybrid Regeneration Tracking & Range Coaching
        val regenCoaching = if (isEvOrHybrid) {
            buildRegenCoaching(
                telemetry = telemetry,
                now = now,
                unitSystem = unitSystem,
                selectedLevel = evRegenLevel,
                isDecelerating = isDecelerating
            )
        } else {
            null
        }
        if (isEvOrHybrid) {
            lastEnergyTimeMillis = now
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
                predictiveInsights = predictiveInsights,
                evRegenLevel = evRegenLevel,
                regenCoaching = regenCoaching
            ),
            hardBrakingDetected = hardBraking
        )
    }

    private fun buildRegenCoaching(
        telemetry: VehicleTelemetry,
        now: Long,
        unitSystem: UnitSystem,
        selectedLevel: EvRegenLevel,
        isDecelerating: Boolean
    ): RegenRangeCoaching {
        val powerKw = telemetry.hvPowerKw
        val liveRegenKw = if (!telemetry.isCharging && powerKw != null && powerKw < -0.3) -powerKw else 0.0
        val isRegenActive = liveRegenKw > 0.3
        if (liveRegenKw > peakRegenKw) {
            peakRegenKw = liveRegenKw
        }

        val dtHours = if (lastEnergyTimeMillis > 0L && now > lastEnergyTimeMillis) {
            ((now - lastEnergyTimeMillis) / 3_600_000.0).coerceIn(0.0, 0.003) // cap ~10.8s gaps
        } else {
            0.0
        }

        if (!telemetry.isCharging && powerKw != null && dtHours > 0.0) {
            if (powerKw > 0.2) {
                driveEnergyConsumedKwh += powerKw * dtHours
            } else if (powerKw < -0.3) {
                regenRecoveredKwh += (-powerKw) * dtHours
            }
        }

        val recoveryPct = when {
            driveEnergyConsumedKwh > 0.001 -> ((regenRecoveredKwh / driveEnergyConsumedKwh) * 100.0).coerceIn(0.0, 95.0)
            regenRecoveredKwh > 0.0 -> 100.0
            else -> 0.0
        }

        val effectiveWhPerKm = if (econSamplesCount > 0) {
            (econSamplesSum / econSamplesCount).coerceIn(115.0, 240.0)
        } else {
            145.0
        }
        val rangeRecoveredKm = (regenRecoveredKwh * 1000.0) / effectiveWhPerKm

        val soc = telemetry.hvSocPct
        val packTemp = telemetry.hvBatteryMaxTempC
        val bmsLimitReason = when {
            soc != null && soc >= 95.0 ->
                "HV SoC at ${soc.roundToInt()}% — BMS limits regen near full charge; use friction brakes carefully."
            packTemp != null && packTemp < 12.0 ->
                "Cold battery (${unitSystem.formatTemp(packTemp)}) — peak regen capped until pack warms up."
            packTemp != null && packTemp > 43.0 ->
                "Warm battery (${unitSystem.formatTemp(packTemp)}) — BMS tapering strong regen to protect cells."
            else -> null
        }

        val speed = telemetry.speedKmh
        val speedSwing = if (recentSpeeds.size >= 3) {
            recentSpeeds.max() - recentSpeeds.min()
        } else {
            0.0
        }
        val avgSpeed = if (recentSpeeds.isNotEmpty()) recentSpeeds.average() else (speed ?: 0.0)

        val recommendedLevel = when {
            soc != null && soc >= 95.0 -> EvRegenLevel.LEVEL_1
            (speed != null && speed >= 78.0) -> EvRegenLevel.LEVEL_0
            isDecelerating || liveRegenKw >= 20.0 -> EvRegenLevel.LEVEL_3
            speed != null && speed in 55.0..77.9 && speedSwing < 14.0 -> EvRegenLevel.LEVEL_1
            speed != null && speed in 1.0..24.0 && speedSwing >= 8.0 -> EvRegenLevel.ONE_PEDAL
            speed != null && speed in 3.0..54.9 && (speedSwing >= 10.0 || avgSpeed < 42.0) -> EvRegenLevel.LEVEL_3
            else -> EvRegenLevel.LEVEL_2
        }

        val headlineTip = when {
            telemetry.isCharging ->
                "Charging live (+${"%.1f".format(telemetry.chargingPowerKw ?: 0.0)} kW) — capping daily charge around 80% keeps full regen ready immediately."
            bmsLimitReason != null -> bmsLimitReason
            isRegenActive ->
                "Regenerating +${"%.1f".format(liveRegenKw)} kW in ${selectedLevel.shortLabel} — recovering free range!"
            speed != null && speed >= 78.0 && selectedLevel.ordinal >= EvRegenLevel.LEVEL_2.ordinal ->
                "Highway speed (${unitSystem.formatSpeed(speed)} ${unitSystem.speedUnit()}): set car paddle to ${recommendedLevel.shortLabel} so the car coasts without energy-conversion loss."
            recommendedLevel != selectedLevel && (speed ?: 0.0) > 5.0 ->
                "Suggested Mode: ${recommendedLevel.shortLabel} — ${recommendedLevel.guidance}"
            else ->
                "${selectedLevel.shortLabel} fits current speed — feather throttle smoothly to stretch range."
        }

        val tips = buildList {
            if (speed != null && speed >= 70.0) {
                add("On highways, Level 0/1 coasting keeps kinetic momentum (~100% efficient) instead of converting power twice through heavy regen.")
            } else {
                add("In city stop-and-go traffic, Level 3 / One-Pedal recovers deceleration energy early before mechanical brake pads turn it into heat.")
            }

            if ((powerKw ?: 0.0) > 45.0) {
                add("High motor draw (${"%.0f".format(powerKw)} kW): ease throttle once up to speed to trim consumption by ~15%.")
            } else {
                add("Lift off accelerator smoothly 100–150m before stops; moderate -15 to -35 kW regen captures more net kWh than hard late braking.")
            }

            if (soc != null && soc < 22.0) {
                add("Low battery (${soc.roundToInt()}%): cruise ≤ 75 km/h (47 mph), set Eco HVAC fan, and rely on coasting on open roads.")
            } else if (soc != null && soc >= 92.0) {
                add("Above 92% SoC, BMS reduces regen deceleration; expect less lift-off slowing until battery drops below 90%.")
            } else {
                add("Keep tire pressure at door-placard PSI and pre-cool/warm while plugged in to boost real-world EV range by 5–10%.")
            }
        }

        return RegenRangeCoaching(
            selectedLevel = selectedLevel,
            recommendedLevel = recommendedLevel,
            isRegenActive = isRegenActive,
            liveRegenKw = liveRegenKw,
            peakRegenKw = peakRegenKw,
            regenRecoveredKwh = regenRecoveredKwh,
            driveEnergyConsumedKwh = driveEnergyConsumedKwh,
            regenRecoveryPct = recoveryPct,
            rangeRecoveredKm = rangeRecoveredKm,
            isBmsRegenLimited = bmsLimitReason != null,
            bmsLimitReason = bmsLimitReason,
            headlineTip = headlineTip,
            rangeTips = tips
        )
    }
}
