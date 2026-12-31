package com.obdpulse.app.obd.analytics

import com.obdpulse.app.model.AuditCheckItem
import com.obdpulse.app.model.AuditCheckSeverity
import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.EcuModuleScanResult
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ReadinessMonitorStatus
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import java.util.Locale

/**
 * Used-Car Pre-Purchase Tamper Check & Health Auditor.
 * Combines MIL history, Distance/Warm-ups since DTC Clear (PID 01 30 / 01 31 / 01 4E),
 * Emissions Readiness monitors (01 01), Multi-ECU faults, 12V health, and EV BMS SoH/Cell Delta.
 */
object PrePurchaseAuditor {

    fun evaluate(
        timestampMillis: Long = System.currentTimeMillis(),
        vin: String?,
        vehicleType: ResolvedVehicleType,
        activeDtcs: List<String>,
        pendingDtcs: List<String>,
        permanentDtcs: List<String>,
        milOn: Boolean,
        readinessMonitors: List<ReadinessMonitorStatus>,
        warmupsSinceClear: Int?,
        distanceSinceClearKm: Double?,
        timeSinceClearMinutes: Int?,
        distanceWithMilKm: Double?,
        ecuModules: List<EcuModuleScanResult>,
        evSohPct: Double?,
        evCellDeltaVolts: Double?,
        voltage12V: Double?,
        unitSystem: UnitSystem = UnitSystem.METRIC
    ): PrePurchaseAuditReport {
        val checks = mutableListOf<AuditCheckItem>()
        var score = 100

        // 1. Active / Pending / Permanent DTC Check
        val totalPrimaryDtcs = activeDtcs.size + pendingDtcs.size + permanentDtcs.size
        if (activeDtcs.isNotEmpty() || milOn) {
            score -= 35
            checks.add(
                AuditCheckItem(
                    title = "Active Faults & MIL Light",
                    statusLabel = "FAIL (${activeDtcs.size} stored)",
                    detail = if (activeDtcs.isNotEmpty()) {
                        "Active codes: ${activeDtcs.joinToString(", ")}"
                    } else {
                        "Check Engine Light (MIL) bit is commanded ON."
                    },
                    severity = AuditCheckSeverity.CRITICAL
                )
            )
        } else if (pendingDtcs.isNotEmpty() || permanentDtcs.isNotEmpty()) {
            score -= 20
            checks.add(
                AuditCheckItem(
                    title = "Pending / Permanent Faults",
                    statusLabel = "CAUTION",
                    detail = "Pending: ${pendingDtcs.joinToString(", ").ifBlank { "None" }} | Permanent (cannot be wiped cleanly): ${permanentDtcs.joinToString(", ").ifBlank { "None" }}",
                    severity = AuditCheckSeverity.WARNING
                )
            )
        } else {
            checks.add(
                AuditCheckItem(
                    title = "Primary ECU Fault Memory",
                    statusLabel = "CLEAN",
                    detail = "0 active, pending, or permanent emissions/powertrain DTCs found.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        }

        // 2. Recent Code Clear / Seller Tamper Detection (01 30 / 01 31 / 01 4E)
        val supportedMonitors = readinessMonitors.count { it.isSupported }
        val completeMonitors = readinessMonitors.count { it.isSupported && it.isComplete }
        val incompleteMonitors = (supportedMonitors - completeMonitors).coerceAtLeast(0)

        val lowDistReset = distanceSinceClearKm != null && distanceSinceClearKm < 50.0
        val lowWarmupReset = warmupsSinceClear != null && warmupsSinceClear < 5
        val recentResetSuspected = lowDistReset || lowWarmupReset ||
            (vehicleType != ResolvedVehicleType.EV && supportedMonitors > 0 && incompleteMonitors >= 3)

        val distDisplay = distanceSinceClearKm?.let {
            unitSystem.formatDistance(it)
        } ?: "N/A"
        val warmupsDisplay = warmupsSinceClear?.toString() ?: "N/A"

        if (recentResetSuspected) {
            score -= 25
            checks.add(
                AuditCheckItem(
                    title = "Recent Code-Clear Tamper Check",
                    statusLabel = "SUSPECT RESET",
                    detail = "Only $distDisplay and $warmupsDisplay warm-ups since last DTC clear" +
                        if (incompleteMonitors > 0) " with $incompleteMonitors/$supportedMonitors readiness monitors incomplete." else ".",
                    severity = AuditCheckSeverity.CRITICAL
                )
            )
        } else if (distanceSinceClearKm != null || warmupsSinceClear != null) {
            checks.add(
                AuditCheckItem(
                    title = "Recent Code-Clear Tamper Check",
                    statusLabel = "HONEST ($distDisplay)",
                    detail = "$distDisplay and $warmupsDisplay warm-up cycles recorded since last ECU clear.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        } else {
            checks.add(
                AuditCheckItem(
                    title = "Recent Code-Clear Tamper Check",
                    statusLabel = "NOT REPORTED",
                    detail = "Vehicle ECU did not report PID 01 30/31 clear counters.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        }

        // 3. I/M Readiness Check (ICE / Hybrid)
        if (vehicleType != ResolvedVehicleType.EV && supportedMonitors > 0) {
            if (incompleteMonitors == 0) {
                checks.add(
                    AuditCheckItem(
                        title = "Emissions / Inspection Readiness",
                        statusLabel = "$completeMonitors/$supportedMonitors READY",
                        detail = "All supported self-tests completed; ready for smog/emissions test.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            } else {
                score -= (incompleteMonitors * 4).coerceAtMost(16)
                checks.add(
                    AuditCheckItem(
                        title = "Emissions / Inspection Readiness",
                        statusLabel = "$incompleteMonitors INCOMPLETE",
                        detail = "$completeMonitors of $supportedMonitors monitors complete. Drive cycle required before buying or emissions testing.",
                        severity = AuditCheckSeverity.WARNING
                    )
                )
            }
        }

        // 4. Multi-ECU Scan Summary (ABS / SRS / TCM / BCM / EPS / BMS)
        val nonEcmFaults = ecuModules.filter { it.responded && it.faultCodes.isNotEmpty() }
        val respondedCount = ecuModules.count { it.responded }
        if (nonEcmFaults.isNotEmpty()) {
            score -= 18
            val listText = nonEcmFaults.joinToString("; ") { "${it.module.name}: ${it.faultCodes.joinToString(",")}" }
            checks.add(
                AuditCheckItem(
                    title = "Multi-ECU Body/ABS/SRS Check",
                    statusLabel = "${nonEcmFaults.size} MODULE FAULTS",
                    detail = listText,
                    severity = AuditCheckSeverity.WARNING
                )
            )
        } else if (respondedCount > 0) {
            checks.add(
                AuditCheckItem(
                    title = "Multi-ECU Body/ABS/SRS Check",
                    statusLabel = "$respondedCount MODULES CLEAN",
                    detail = "All responding vehicle modules returned 0 stored fault codes.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        }

        // 5. EV / Hybrid HV Battery Health (if available)
        if (evSohPct != null || evCellDeltaVolts != null) {
            val soh = evSohPct ?: 100.0
            val delta = evCellDeltaVolts ?: 0.0
            when {
                soh < 78.0 || delta > 0.12 -> {
                    score -= 22
                    checks.add(
                        AuditCheckItem(
                            title = "EV High-Voltage Battery Health",
                            statusLabel = "DEGRADED (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Cell imbalance ${String.format(Locale.US, "%.3f", delta)} V or low SoH indicates pack aging.",
                            severity = AuditCheckSeverity.CRITICAL
                        )
                    )
                }
                soh < 88.0 || delta > 0.05 -> {
                    score -= 8
                    checks.add(
                        AuditCheckItem(
                            title = "EV High-Voltage Battery Health",
                            statusLabel = "FAIR (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Cell delta ${String.format(Locale.US, "%.3f", delta)} V. Normal moderate wear.",
                            severity = AuditCheckSeverity.WARNING
                        )
                    )
                }
                else -> {
                    checks.add(
                        AuditCheckItem(
                            title = "EV High-Voltage Battery Health",
                            statusLabel = "HEALTHY (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Balanced cell delta ${String.format(Locale.US, "%.3f", delta)} V and strong pack capacity.",
                            severity = AuditCheckSeverity.INFO
                        )
                    )
                }
            }
        }

        // 6. 12V Aux Battery Check
        if (voltage12V != null) {
            if (voltage12V < 12.1) {
                score -= 10
                checks.add(
                    AuditCheckItem(
                        title = "12V Auxiliary Battery Voltage",
                        statusLabel = "WEAK (${String.format(Locale.US, "%.1f", voltage12V)}V)",
                        detail = "Low 12V battery can trigger phantom warnings and prevent EV startup.",
                        severity = AuditCheckSeverity.WARNING
                    )
                )
            } else {
                checks.add(
                    AuditCheckItem(
                        title = "12V Auxiliary Battery Voltage",
                        statusLabel = "GOOD (${String.format(Locale.US, "%.1f", voltage12V)}V)",
                        detail = "Nominal resting/charging 12V bus voltage.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            }
        }

        val clampedScore = score.coerceIn(0, 100)
        val verdict = when {
            activeDtcs.isNotEmpty() || milOn || nonEcmFaults.isNotEmpty() || clampedScore < 60 -> AuditVerdict.FAIL
            recentResetSuspected || totalPrimaryDtcs > 0 || incompleteMonitors > 0 || clampedScore < 85 -> AuditVerdict.CAUTION
            else -> AuditVerdict.PASS
        }

        val narrative = when (verdict) {
            AuditVerdict.PASS -> "No active faults or recent reset tampering detected. Readiness and module checks look trustworthy."
            AuditVerdict.CAUTION -> if (recentResetSuspected) {
                "Warning: ECU memory was cleared recently ($distDisplay / $warmupsDisplay warm-ups). Test drive 30+ minutes before finalizing purchase."
            } else {
                "Minor warnings or incomplete monitors detected. Review details before buying."
            }
            AuditVerdict.FAIL -> "Fault codes, MIL activation, or severe battery wear found. Request specialist inspection or repair prior to purchase."
        }

        return PrePurchaseAuditReport(
            timestampMillis = timestampMillis,
            vin = vin,
            vehicleType = vehicleType,
            verdict = verdict,
            overallScore = clampedScore,
            recentResetSuspected = recentResetSuspected,
            distanceSinceClearKm = distanceSinceClearKm,
            warmupsSinceClear = warmupsSinceClear,
            timeSinceClearMinutes = timeSinceClearMinutes,
            distanceWithMilKm = distanceWithMilKm,
            readinessCompleteCount = completeMonitors,
            readinessSupportedCount = supportedMonitors,
            checks = checks,
            summaryNarrative = narrative
        )
    }
}
