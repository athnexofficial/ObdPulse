package com.obdpulse.app.obd.analytics

import com.obdpulse.app.model.AuditCheckItem
import com.obdpulse.app.model.AuditCheckSeverity
import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.BuyerCheckState
import com.obdpulse.app.model.BuyerChecklistItem
import com.obdpulse.app.model.EcuModuleScanResult
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ReadinessMonitorStatus
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import java.util.Locale
import kotlin.math.abs

/**
 * Used-Car Pre-Purchase Tamper Check & Complete Buyer Auditor.
 * Combines MIL history, Distance/Warm-ups since DTC Clear (PID 01 30 / 01 31 / 01 4E),
 * ECU internal Odometer cross-check (01 A6), Emissions Readiness (01 01), Mode $06 fails,
 * Engine Fuel Trims, Multi-ECU faults, 12V Aux Battery health, EV Main HV Battery SoH/Cell Delta,
 * and buyer physical inspection checklist items.
 */
object PrePurchaseAuditor {

    fun evaluate(
        timestampMillis: Long = System.currentTimeMillis(),
        vehicleLabel: String = "",
        askingPriceOrNotes: String = "",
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
        timeWithMilMinutes: Int? = null,
        ecuOdometerKm: Double? = null,
        clusterOdometerKm: Double? = null,
        ecuModules: List<EcuModuleScanResult>,
        evSohPct: Double?,
        evCellDeltaVolts: Double?,
        evPackVoltageV: Double? = null,
        evMaxTempC: Double? = null,
        evEstRangeKm: Double? = null,
        voltage12V: Double?,
        fuelTrimCombinedPct: Double? = null,
        coolantTempC: Double? = null,
        idleRpm: Double? = null,
        mode06FailCount: Int = 0,
        freezeFrameDtc: String? = null,
        buyerChecklist: List<BuyerChecklistItem> = emptyList(),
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

        // 2. Odometer Tamper Check (SAE PID 01 A6 vs Buyer Cluster Input)
        var odometerMismatchSuspected = false
        if (ecuOdometerKm != null && clusterOdometerKm != null) {
            val hiddenKm = ecuOdometerKm - clusterOdometerKm
            if (hiddenKm > 300.0) {
                odometerMismatchSuspected = true
                score -= 35
                checks.add(
                    AuditCheckItem(
                        title = "ECU vs Cluster Odometer Check",
                        statusLabel = "ROLLBACK RISK",
                        detail = "ECU PID 01 A6 reads ${unitSystem.formatDistance(ecuOdometerKm)} vs cluster ${unitSystem.formatDistance(clusterOdometerKm)} (+${unitSystem.formatDistance(hiddenKm)} discrepancy).",
                        severity = AuditCheckSeverity.CRITICAL
                    )
                )
            } else {
                checks.add(
                    AuditCheckItem(
                        title = "ECU vs Cluster Odometer Check",
                        statusLabel = "VERIFIED MATCH",
                        detail = "ECU internal odometer (${unitSystem.formatDistance(ecuOdometerKm)}) agrees with cluster reading.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            }
        } else if (ecuOdometerKm != null) {
            checks.add(
                AuditCheckItem(
                    title = "ECU Internal Odometer (01 A6)",
                    statusLabel = unitSystem.formatDistance(ecuOdometerKm),
                    detail = "Enter the dashboard odometer above to cross-check for cluster rollback.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        }

        // 3. Recent Code Clear / Seller Tamper Detection (01 30 / 01 31 / 01 4E)
        val supportedMonitors = readinessMonitors.count { it.isSupported }
        val completeMonitors = readinessMonitors.count { it.isSupported && it.isComplete }
        val incompleteMonitors = (supportedMonitors - completeMonitors).coerceAtLeast(0)

        val lowDistReset = distanceSinceClearKm != null && distanceSinceClearKm < 50.0
        val lowWarmupReset = warmupsSinceClear != null && warmupsSinceClear < 5
        val recentResetSuspected = lowDistReset || lowWarmupReset ||
            (vehicleType != ResolvedVehicleType.EV && supportedMonitors > 0 && incompleteMonitors >= 3)

        val distDisplay = distanceSinceClearKm?.let { unitSystem.formatDistance(it) } ?: "N/A"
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

        // 4. I/M Readiness & Mode 06 (ICE / Hybrid)
        if (vehicleType != ResolvedVehicleType.EV && supportedMonitors > 0) {
            if (incompleteMonitors == 0) {
                checks.add(
                    AuditCheckItem(
                        title = "Emissions / Inspection Readiness",
                        statusLabel = "$completeMonitors/$supportedMonitors READY",
                        detail = "All supported self-tests completed; ready for inspection.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            } else {
                score -= (incompleteMonitors * 4).coerceAtMost(16)
                checks.add(
                    AuditCheckItem(
                        title = "Emissions / Inspection Readiness",
                        statusLabel = "$incompleteMonitors INCOMPLETE",
                        detail = "$completeMonitors of $supportedMonitors monitors complete. Take a longer test drive before buying.",
                        severity = AuditCheckSeverity.WARNING
                    )
                )
            }
        }

        if (mode06FailCount > 0) {
            score -= 12
            checks.add(
                AuditCheckItem(
                    title = "Mode $06 Component Self-Tests",
                    statusLabel = "$mode06FailCount FAILING",
                    detail = "$mode06FailCount cylinder misfire / catalyst / O2 monitor(s) are outside factory tolerances.",
                    severity = AuditCheckSeverity.WARNING
                )
            )
        }

        // 5. Fuel Trim Health (ICE / Hybrid)
        if (vehicleType != ResolvedVehicleType.EV && fuelTrimCombinedPct != null) {
            if (abs(fuelTrimCombinedPct) >= 12.0) {
                score -= 12
                checks.add(
                    AuditCheckItem(
                        title = "Engine Fuel Mixture (STFT+LTFT)",
                        statusLabel = "DRIFT (${"%+.1f".format(Locale.US, fuelTrimCombinedPct)}%)",
                        detail = "Combined fuel trim exceeds ±12%; check for vacuum leaks, weak fuel pump, injectors, or O2 aging.",
                        severity = AuditCheckSeverity.WARNING
                    )
                )
            } else {
                checks.add(
                    AuditCheckItem(
                        title = "Engine Fuel Mixture (STFT+LTFT)",
                        statusLabel = "HEALTHY (${"%+.1f".format(Locale.US, fuelTrimCombinedPct)}%)",
                        detail = "Closed-loop fuel mixture stays cleanly near stoichiometric target.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            }
        }

        // 6. Multi-ECU Scan Summary (ABS / SRS / TCM / BCM / EPS / BMS)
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
                    detail = "All responding vehicle modules (ECM/TCM/ABS/SRS/BCM/EPS/BMS) returned 0 fault codes.",
                    severity = AuditCheckSeverity.INFO
                )
            )
        }

        // 7. Main High-Voltage Traction Battery Health (EV / Hybrid)
        val cellDeltaMv = evCellDeltaVolts?.times(1000.0)
        if (evSohPct != null || evCellDeltaVolts != null) {
            val soh = evSohPct ?: 100.0
            val delta = evCellDeltaVolts ?: 0.0
            val deltaMvText = String.format(Locale.US, "%.0f mV", delta * 1000.0)
            when {
                soh < 78.0 || delta > 0.12 -> {
                    score -= 22
                    checks.add(
                        AuditCheckItem(
                            title = "Main HV Traction Battery",
                            statusLabel = "DEGRADED (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Cell spread $deltaMvText or low SoH indicates pack module aging.",
                            severity = AuditCheckSeverity.CRITICAL
                        )
                    )
                }
                soh < 88.0 || delta > 0.05 -> {
                    score -= 8
                    checks.add(
                        AuditCheckItem(
                            title = "Main HV Traction Battery",
                            statusLabel = "FAIR (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Cell spread $deltaMvText. Normal moderate wear.",
                            severity = AuditCheckSeverity.WARNING
                        )
                    )
                }
                else -> {
                    checks.add(
                        AuditCheckItem(
                            title = "Main HV Traction Battery",
                            statusLabel = "HEALTHY (${String.format(Locale.US, "%.1f", soh)}% SoH)",
                            detail = "Tight cell balance ($deltaMvText) and strong remaining capacity.",
                            severity = AuditCheckSeverity.INFO
                        )
                    )
                }
            }
        }

        // 8. Other Battery — 12V Auxiliary Battery Check
        if (voltage12V != null) {
            if (voltage12V < 12.1) {
                score -= 10
                checks.add(
                    AuditCheckItem(
                        title = "Other Battery — 12V Auxiliary",
                        statusLabel = "WEAK (${String.format(Locale.US, "%.1f", voltage12V)}V)",
                        detail = "Low 12V battery may need immediate replacement and can block EV contactor startup.",
                        severity = AuditCheckSeverity.WARNING
                    )
                )
            } else {
                checks.add(
                    AuditCheckItem(
                        title = "Other Battery — 12V Auxiliary",
                        statusLabel = "GOOD (${String.format(Locale.US, "%.1f", voltage12V)}V)",
                        detail = "Healthy resting or DC-DC/alternator charging 12V bus voltage.",
                        severity = AuditCheckSeverity.INFO
                    )
                )
            }
        }

        // 9. Physical Buyer Checklist Flagged Issues
        val relevantChecklist = buyerChecklist.filter {
            !it.evOnly || vehicleType != ResolvedVehicleType.ICE
        }
        val flaggedPhysical = relevantChecklist.filter { it.state == BuyerCheckState.ISSUE_FOUND }
        if (flaggedPhysical.isNotEmpty()) {
            score -= (flaggedPhysical.size * 15).coerceAtMost(35)
            checks.add(
                AuditCheckItem(
                    title = "Physical Buyer Checklist Flags",
                    statusLabel = "${flaggedPhysical.size} ISSUE(S) MARKED",
                    detail = flaggedPhysical.joinToString("; ") { it.title },
                    severity = AuditCheckSeverity.CRITICAL
                )
            )
        }

        val clampedScore = score.coerceIn(0, 100)
        val verdict = when {
            activeDtcs.isNotEmpty() || milOn || odometerMismatchSuspected || nonEcmFaults.isNotEmpty() || flaggedPhysical.isNotEmpty() || clampedScore < 60 -> AuditVerdict.FAIL
            recentResetSuspected || totalPrimaryDtcs > 0 || incompleteMonitors > 0 || mode06FailCount > 0 || clampedScore < 85 -> AuditVerdict.CAUTION
            else -> AuditVerdict.PASS
        }

        val narrative = when (verdict) {
            AuditVerdict.PASS -> "Both batteries, ECU modules, fuel/readiness health, and tamper counters look clean and consistent."
            AuditVerdict.CAUTION -> when {
                recentResetSuspected -> "Warning: ECU memory was cleared recently ($distDisplay / $warmupsDisplay warm-ups). Test drive 30+ minutes before paying."
                else -> "Minor cautions or incomplete monitors detected. Inspect flagged details before negotiating final price."
            }
            AuditVerdict.FAIL -> when {
                odometerMismatchSuspected -> "ALERT: Possible odometer rollback detected between ECU 01 A6 and cluster! Verify official service records before proceeding."
                else -> "Critical faults, flagged physical issues, or heavy battery wear detected. Require specialist verification before purchase."
            }
        }

        return PrePurchaseAuditReport(
            id = "audit_${timestampMillis}",
            timestampMillis = timestampMillis,
            vehicleLabel = vehicleLabel.ifBlank {
                vin?.let { "${vehicleType.badge} (${it.takeLast(6)})" } ?: "Inspected ${vehicleType.badge} Vehicle"
            },
            askingPriceOrNotes = askingPriceOrNotes,
            vin = vin,
            vehicleType = vehicleType,
            verdict = verdict,
            overallScore = clampedScore,
            recentResetSuspected = recentResetSuspected,
            odometerMismatchSuspected = odometerMismatchSuspected,
            ecuOdometerKm = ecuOdometerKm,
            clusterOdometerKm = clusterOdometerKm,
            distanceSinceClearKm = distanceSinceClearKm,
            warmupsSinceClear = warmupsSinceClear,
            timeSinceClearMinutes = timeSinceClearMinutes,
            distanceWithMilKm = distanceWithMilKm,
            timeWithMilMinutes = timeWithMilMinutes,
            readinessCompleteCount = completeMonitors,
            readinessSupportedCount = supportedMonitors,
            voltage12V = voltage12V,
            evSohPct = evSohPct,
            evCellDeltaMv = cellDeltaMv,
            evPackVoltageV = evPackVoltageV,
            evMaxTempC = evMaxTempC,
            evEstRangeKm = evEstRangeKm,
            fuelTrimCombinedPct = fuelTrimCombinedPct,
            coolantTempC = coolantTempC,
            idleRpm = idleRpm,
            mode06FailCount = mode06FailCount,
            freezeFrameDtc = freezeFrameDtc,
            activeDtcList = activeDtcs,
            multiEcuSummary = ecuModules.filter { it.responded }.map {
                "${it.module.id.uppercase()}: ${it.rawStatusNote}"
            },
            buyerChecklist = relevantChecklist,
            checks = checks,
            summaryNarrative = narrative
        )
    }
}
