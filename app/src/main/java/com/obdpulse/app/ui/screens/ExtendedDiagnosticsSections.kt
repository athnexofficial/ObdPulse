package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.BuyerCheckState
import com.obdpulse.app.model.CarCodingBackupRecord
import com.obdpulse.app.model.CarCodingEntry
import com.obdpulse.app.model.EcuModuleScanResult
import com.obdpulse.app.model.FreezeFrameSnapshot
import com.obdpulse.app.model.GuidedServiceRoutine
import com.obdpulse.app.model.Mode06TestResult
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ReadinessMonitorStatus
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.ServiceCategory
import com.obdpulse.app.model.ServiceReminderItem
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.UsedCarAuditDraft
import com.obdpulse.app.obd.protocol.BuiltInCommunityPacks
import com.obdpulse.app.obd.protocol.ExtendedObdParsers
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBackground
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun FreezeFrameCard(
    snapshot: FreezeFrameSnapshot?,
    unitSystem: UnitSystem
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, if (snapshot?.hasData == true) AmberWarn.copy(alpha = 0.65f) else CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "MODE $02 FREEZE FRAME SNAPSHOT",
                color = if (snapshot?.hasData == true) AmberWarn else ElectricCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            if (snapshot == null || !snapshot.hasData) {
                Text(
                    text = "No freeze frame data stored right now (or memory cleared). Tap 'Deep Scan & Tamper Audit' while connected to capture Mode $02 conditions.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            } else {
                Text(
                    text = "Trigger Fault: ${snapshot.dtcCode ?: "Stored"}",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace
                )
                val pairs = buildList {
                    snapshot.rpm?.let { add("RPM" to "${it.toInt()}") }
                    snapshot.speedKmh?.let { add("Speed" to "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}") }
                    snapshot.coolantTempC?.let { add("Coolant" to unitSystem.formatTemp(it)) }
                    snapshot.engineLoadPct?.let { add("Engine Load" to "${"%.1f".format(Locale.US, it)}%") }
                    snapshot.throttlePct?.let { add("Throttle" to "${"%.1f".format(Locale.US, it)}%") }
                    snapshot.mapKpa?.let { add("MAP" to "${"%.0f".format(Locale.US, it)} kPa") }
                    snapshot.mafGramsPerSec?.let { add("MAF" to "${"%.2f".format(Locale.US, it)} g/s") }
                    snapshot.stftPct?.let { add("STFT B1" to "${"%+.1f".format(Locale.US, it)}%") }
                    snapshot.ltftPct?.let { add("LTFT B1" to "${"%+.1f".format(Locale.US, it)}%") }
                }
                pairs.chunked(3).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (k, v) ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                color = CockpitBackground
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(k, color = TextSecondary, fontSize = 10.sp)
                                    Text(v, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReadinessAndMode06Section(
    isCompressionIgnition: Boolean,
    monitors: List<ReadinessMonitorStatus>,
    mode06Results: List<Mode06TestResult>,
    isConnected: Boolean,
    onRunDeepScan: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "I/M EMISSIONS READINESS (PID 01 01)",
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (monitors.isEmpty()) "Run Deep Scan to read ECU readiness"
                            else if (isCompressionIgnition) "Compression Ignition (Diesel) Monitors"
                            else "Spark Ignition (Petrol / Hybrid) Monitors",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (isConnected) {
                        OutlinedButton(onClick = onRunDeepScan, border = BorderStroke(1.dp, ElectricCyan)) {
                            Text("Refresh", color = ElectricCyan, fontSize = 12.sp)
                        }
                    }
                }

                monitors.forEach { m ->
                    val statusColor = if (m.isComplete) EmeraldOk else AmberWarn
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(m.name, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Surface(shape = RoundedCornerShape(8.dp), color = statusColor.copy(alpha = 0.16f)) {
                                Text(
                                    text = if (m.isComplete) "READY" else "INCOMPLETE",
                                    color = statusColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MODE $06 ON-BOARD SELF-TEST RESULTS",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (mode06Results.isEmpty()) {
                    Text(
                        text = "No Mode $06 records loaded yet (not applicable on pure EVs). Connect ICE/Hybrid and run Deep Scan.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    mode06Results.forEach { res ->
                        val color = if (res.passed) EmeraldOk else CrimsonAlert
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = CockpitBackground,
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(res.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "TID ${res.componentIdHex} · Measured: ${"%.1f".format(Locale.US, res.measuredValue)} ${res.unit} (Range ${"%.0f".format(Locale.US, res.minLimit)}..${"%.0f".format(Locale.US, res.maxLimit)})",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = if (res.passed) "PASS" else "FAIL",
                                    color = color,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrePurchaseAndMultiEcuSection(
    audit: PrePurchaseAuditReport?,
    ecuModules: List<EcuModuleScanResult>,
    draft: UsedCarAuditDraft,
    savedAudits: List<PrePurchaseAuditReport>,
    unitSystem: UnitSystem,
    isConnected: Boolean,
    isScanning: Boolean,
    onUpdateDraft: ((UsedCarAuditDraft) -> UsedCarAuditDraft) -> Unit,
    onCycleChecklistItem: (String) -> Unit,
    onResetDraft: () -> Unit,
    onRunDeepScan: () -> Unit,
    onSaveAuditToVault: (PrePurchaseAuditReport) -> Unit,
    onLoadSavedAudit: (PrePurchaseAuditReport) -> Unit,
    onDeleteSavedAudit: (String) -> Unit,
    onExportAuditReport: (PrePurchaseAuditReport) -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricCyan,
        unfocusedBorderColor = CockpitBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = ElectricCyan,
        unfocusedLabelColor = TextSecondary
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Used-Car Buyer Listing & Cluster Inputs Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                        Text(
                            text = "USED-CAR BUYER AUDIT MODE",
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                    TextButton(onClick = onResetDraft) {
                        Text("New Car", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    text = "All-India BS3/BS4/BS6 ICE, Hybrid & EV Pre-Purchase Inspector: checks Main HV + 12V Aux batteries, ECU Odometer (01 A6) vs cluster rollback, code-clear tampering, fuel trims, and Multi-ECU modules.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = draft.vehicleLabel,
                    onValueChange = { value -> onUpdateDraft { it.copy(vehicleLabel = value) } },
                    label = { Text("Car Model / Reg / Seller Name (e.g., 2022 Tata Nexon EV)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft.askingPriceOrNotes,
                        onValueChange = { value -> onUpdateDraft { it.copy(askingPriceOrNotes = value) } },
                        label = { Text("Asking Price / Notes") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.clusterOdometerInput,
                        onValueChange = { value ->
                            val sanitized = value.filter { ch -> ch.isDigit() || ch == '.' }
                            onUpdateDraft { it.copy(clusterOdometerInput = sanitized) }
                        },
                        label = { Text("Cluster Odo (km)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(0.85f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRunDeepScan,
                        enabled = isConnected && !isScanning,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isScanning) "Auditing..." else "Run Used-Car Audit", fontWeight = FontWeight.Bold)
                    }
                    if (audit != null) {
                        OutlinedButton(
                            onClick = { onSaveAuditToVault(audit) },
                            border = BorderStroke(1.dp, AmberWarn)
                        ) {
                            Text("Save Car", color = AmberWarn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { onExportAuditReport(audit) },
                            border = BorderStroke(1.dp, EmeraldOk)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = EmeraldOk, fontSize = 12.sp)
                        }
                    }
                }
                if (!isConnected) {
                    Text(
                        text = "Tip: Connect an OBD-II adapter or EV/ICE Demo Simulator on the Connect tab to capture live ECU telemetry into this buyer audit.",
                        color = AmberWarn,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 2. Interactive Physical & Document Buyer Checklist
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            val verifiedCount = draft.checklist.count { it.state == BuyerCheckState.VERIFIED_OK }
            val issueCount = draft.checklist.count { it.state == BuyerCheckState.ISSUE_FOUND }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PHYSICAL & DOCUMENT BUYER CHECKLIST",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "$verifiedCount Pass · $issueCount Issue",
                        color = if (issueCount > 0) CrimsonAlert else EmeraldOk,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Tap any item to cycle: Not Checked -> Pass -> Issue Found (auto-updates audit score on next scan).",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                draft.checklist.forEach { item ->
                    val stateColor = when (item.state) {
                        BuyerCheckState.VERIFIED_OK -> EmeraldOk
                        BuyerCheckState.ISSUE_FOUND -> CrimsonAlert
                        BuyerCheckState.PENDING -> TextSecondary
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCycleChecklistItem(item.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground,
                        border = BorderStroke(1.dp, if (item.state == BuyerCheckState.PENDING) CockpitBorder else stateColor.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                if (item.evOnly) {
                                    Text("EV / Plug-in Hybrid specific", color = ElectricCyan, fontSize = 10.sp)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = stateColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = item.state.label,
                                    color = stateColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Detailed Pre-Purchase Verdict, Both-Batteries Health, Odometer & Tamper Breakdown
        if (audit != null) {
            val verdictColor = when (audit.verdict) {
                AuditVerdict.PASS -> EmeraldOk
                AuditVerdict.CAUTION -> AmberWarn
                AuditVerdict.FAIL -> CrimsonAlert
            }
            val vinYear = audit.vin?.let { ExtendedObdParsers.decodeIso3779VinYear(it) }
            val vinDisplay = when {
                audit.vin != null && vinYear != null -> "${audit.vin} (Model Year $vinYear)"
                audit.vin != null -> audit.vin
                else -> "VIN not reported by ECU"
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = verdictColor.copy(alpha = 0.12f),
                border = BorderStroke(1.5.dp, verdictColor)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (audit.vehicleLabel.isNotBlank()) {
                                Text(
                                    text = audit.vehicleLabel,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                            Text(audit.verdict.label, color = verdictColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Text("${audit.overallScore}/100", color = verdictColor, fontWeight = FontWeight.Bold, fontSize = 20.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (audit.askingPriceOrNotes.isNotBlank()) {
                        Text(
                            text = "Price / Notes: ${audit.askingPriceOrNotes}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "${audit.vehicleType.label} · $vinDisplay",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(audit.summaryNarrative, color = TextPrimary, fontSize = 12.sp)

                    // Odometer & Code-Clear Strip
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = CockpitBackground,
                        border = BorderStroke(
                            1.dp,
                            if (audit.odometerMismatchSuspected || audit.recentResetSuspected) CrimsonAlert else CockpitBorder
                        )
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ODOMETER & CODE-CLEAR ANTI-TAMPER",
                                color = if (audit.odometerMismatchSuspected || audit.recentResetSuspected) CrimsonAlert else ElectricCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("ECU Odometer (01 A6): ")
                                    append(audit.ecuOdometerKm?.let { unitSystem.formatDistance(it) } ?: "Not supported by ECU")
                                    append("  |  Cluster: ")
                                    append(audit.clusterOdometerKm?.let { unitSystem.formatDistance(it) } ?: "Not entered")
                                },
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = buildString {
                                    append("Since DTC Clear: ")
                                    append(audit.distanceSinceClearKm?.let { unitSystem.formatDistance(it) } ?: "N/A")
                                    append(" · Warm-ups: ${audit.warmupsSinceClear ?: "N/A"}")
                                    append(" · Time: ${audit.timeSinceClearMinutes ?: "N/A"} min")
                                },
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Both-Batteries Health Card (Main HV Traction Battery + Other 12V Aux Battery)
                    val hasEvBatteryMetrics = audit.vehicleType == ResolvedVehicleType.EV ||
                        audit.vehicleType == ResolvedVehicleType.HYBRID ||
                        audit.evSohPct != null ||
                        audit.evPackVoltageV != null ||
                        audit.evCellDeltaMv != null
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = CockpitBackground,
                        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (hasEvBatteryMetrics) "BOTH-BATTERIES HEALTH (MAIN HV + 12V AUX)" else "12V AUXILIARY BATTERY HEALTH",
                                color = EmeraldOk,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (hasEvBatteryMetrics) {
                                    AuditMetricPill(
                                        label = "Main HV SoH",
                                        value = audit.evSohPct?.let { "${"%.1f".format(Locale.US, it)}%" } ?: "Profile N/A",
                                        accent = when {
                                            audit.evSohPct == null -> TextSecondary
                                            audit.evSohPct >= 88.0 -> EmeraldOk
                                            audit.evSohPct >= 80.0 -> AmberWarn
                                            else -> CrimsonAlert
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AuditMetricPill(
                                        label = "Cell Delta Δ",
                                        value = audit.evCellDeltaMv?.let { "${"%.0f".format(Locale.US, it)} mV" } ?: "N/A",
                                        accent = when {
                                            audit.evCellDeltaMv == null -> TextSecondary
                                            audit.evCellDeltaMv < 38.0 -> EmeraldOk
                                            audit.evCellDeltaMv < 65.0 -> AmberWarn
                                            else -> CrimsonAlert
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val v12Color = when {
                                    audit.voltage12V == null -> TextSecondary
                                    audit.voltage12V >= 12.6 -> EmeraldOk
                                    audit.voltage12V >= 12.1 -> AmberWarn
                                    else -> CrimsonAlert
                                }
                                AuditMetricPill(
                                    label = "Other: 12V Aux",
                                    value = audit.voltage12V?.let { "${"%.2f".format(Locale.US, it)} V" } ?: "N/A",
                                    accent = v12Color,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (hasEvBatteryMetrics) {
                                Text(
                                    text = buildString {
                                        append("HV Pack: ${audit.evPackVoltageV?.let { "${"%.1f".format(Locale.US, it)} V" } ?: "N/A"}")
                                        append(" · Max Temp: ${audit.evMaxTempC?.let { unitSystem.formatTemp(it) } ?: "N/A"}")
                                        append(" · Est. Range: ${audit.evEstRangeKm?.let { unitSystem.formatDistance(it) } ?: "N/A"}")
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    // Engine / Drivetrain Health Snapshot (shown whenever engine telemetry exists)
                    if (audit.fuelTrimCombinedPct != null || audit.coolantTempC != null || audit.idleRpm != null || audit.mode06FailCount > 0) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CockpitBackground,
                            border = BorderStroke(1.dp, CockpitBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "ENGINE & EMISSIONS HEALTH SNAPSHOT",
                                    color = ElectricCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append("Fuel Trim: ${audit.fuelTrimCombinedPct?.let { "${"%+.1f".format(Locale.US, it)}%" } ?: "N/A"}")
                                        append(" · Coolant: ${audit.coolantTempC?.let { unitSystem.formatTemp(it) } ?: "N/A"}")
                                        append(" · RPM: ${audit.idleRpm?.toInt()?.toString() ?: "N/A"}")
                                        append(" · Mode $06 Fails: ${audit.mode06FailCount}")
                                    },
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (!audit.freezeFrameDtc.isNullOrBlank()) {
                                    Text(
                                        text = "Freeze-Frame Fault Trigger: ${audit.freezeFrameDtc}",
                                        color = AmberWarn,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    audit.checks.forEach { item ->
                        val itemColor = when (item.severity) {
                            com.obdpulse.app.model.AuditCheckSeverity.CRITICAL -> CrimsonAlert
                            com.obdpulse.app.model.AuditCheckSeverity.WARNING -> AmberWarn
                            com.obdpulse.app.model.AuditCheckSeverity.INFO -> EmeraldOk
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = CockpitBackground
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(item.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                    Text(item.statusLabel, color = itemColor, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                                Text(item.detail, color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 4. Multi-ECU Module Scanner Results
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MULTI-ECU MODULE SCANNER (CAN + UDS 19 02)",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                if (ecuModules.isEmpty()) {
                    Text(
                        text = "Probes ECM (7E0), TCM (7E1), ABS (760), SRS Airbag (772), BCM (726), EPS (730), and EV BMS (7E4) using Mode $03 and BS6/EV UDS 19 02 09.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    ecuModules.forEach { modRes ->
                        val modColor = when {
                            !modRes.responded -> TextSecondary
                            modRes.faultCodes.isNotEmpty() -> CrimsonAlert
                            else -> EmeraldOk
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = CockpitBackground
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(modRes.module.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(
                                        text = "CAN ${modRes.module.txHeader} -> ${modRes.module.rxFilter} · ${modRes.rawStatusNote}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Icon(
                                    imageVector = if (modRes.faultCodes.isNotEmpty()) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = modColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Saved Second-Hand Cars Comparison Vault
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                        Text(
                            text = "SAVED SECOND-HAND CARS VAULT (${savedAudits.size})",
                            color = AmberWarn,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
                if (savedAudits.isEmpty()) {
                    Text(
                        text = "Inspect multiple used cars and tap 'Save Car' above to compare HV Battery SoH%, 12V battery, odometer verification, and verdict side-by-side offline.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    savedAudits.forEach { saved ->
                        val vColor = when (saved.verdict) {
                            AuditVerdict.PASS -> EmeraldOk
                            AuditVerdict.CAUTION -> AmberWarn
                            AuditVerdict.FAIL -> CrimsonAlert
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CockpitBackground,
                            border = BorderStroke(1.dp, vColor.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = saved.vehicleLabel.ifBlank { saved.vin ?: "Inspected Car" },
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${saved.overallScore}/100 · ${saved.verdict.name}",
                                        color = vColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = buildString {
                                        if (saved.askingPriceOrNotes.isNotBlank()) {
                                            append("${saved.askingPriceOrNotes} · ")
                                        }
                                        append(saved.vehicleType.label)
                                        saved.evSohPct?.let { append(" · HV SoH ${"%.1f".format(Locale.US, it)}%") }
                                        saved.voltage12V?.let { append(" · 12V ${"%.2f".format(Locale.US, it)}V") }
                                        saved.ecuOdometerKm?.let { append(" · ECU ${unitSystem.formatDistance(it)}") }
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onLoadSavedAudit(saved) },
                                        border = BorderStroke(1.dp, ElectricCyan)
                                    ) {
                                        Text("Inspect", color = ElectricCyan, fontSize = 11.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onExportAuditReport(saved) },
                                        border = BorderStroke(1.dp, EmeraldOk)
                                    ) {
                                        Text("Share", color = EmeraldOk, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = { onDeleteSavedAudit(saved.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete Saved Audit", tint = CrimsonAlert)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(label, color = TextSecondary, fontSize = 10.sp)
            Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
fun ServiceAndCodingSection(
    reminders: List<ServiceReminderItem>,
    codingBackups: List<CarCodingBackupRecord>,
    routineLogMessage: String?,
    codingStatusMessage: String?,
    isConnected: Boolean,
    onMarkServiceDone: (String) -> Unit,
    onAddServiceReminder: (String, ServiceCategory, Int, String) -> Unit,
    onDeleteServiceReminder: (String) -> Unit,
    onRunServiceRoutine: (GuidedServiceRoutine) -> Unit,
    onApplyCodingOption: (CarCodingEntry, String, String) -> Unit,
    onRevertCoding: (CarCodingEntry) -> Unit,
    onDismissRoutineMessage: () -> Unit,
    onDismissCodingMessage: () -> Unit
) {
    var pendingRoutine by remember { mutableStateOf<GuidedServiceRoutine?>(null) }
    var pendingCoding by remember { mutableStateOf<Triple<CarCodingEntry, String, String>?>(null) }
    var showAddReminder by remember { mutableStateOf(false) }

    pendingRoutine?.let { routine ->
        AlertDialog(
            onDismissRequest = { pendingRoutine = null },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Confirm Service Procedure", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(routine.title, color = ElectricCyan, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Safety Checklist:\n${routine.safetyChecklist}", color = TextPrimary, fontSize = 12.sp)
                    Text(
                        text = "CAN ${routine.canTxHeader}: ${routine.commandSequence.joinToString(" -> ")}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRoutine = null
                        onRunServiceRoutine(routine)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = Color(0xFF221600))
                ) {
                    Text("Run Procedure", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRoutine = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    pendingCoding?.let { (entry, optLabel, hexVal) ->
        AlertDialog(
            onDismissRequest = { pendingCoding = null },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Confirm Coding with Auto-Backup", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${entry.title} -> $optLabel ($hexVal)", color = ElectricCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        text = "Mandatory Safeguard: OBD Pulse will FIRST read ${entry.readCommand} on CAN ${entry.canTxHeader} and save your OEM backup before writing ${entry.writePrefix} $hexVal.",
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                    Text(entry.safetyWarning, color = AmberWarn, fontSize = 11.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCoding = null
                        onApplyCodingOption(entry, optLabel, hexVal)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Backup & Apply", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCoding = null }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    if (showAddReminder) {
        var titleInput by remember { mutableStateOf("") }
        var daysInput by remember { mutableStateOf("180") }
        var notesInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddReminder = false },
            containerColor = CockpitSurfaceElevated,
            title = { Text("Add DIY Service Reminder", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Service Item (e.g. Coolant Flush)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = daysInput,
                        onValueChange = { daysInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Interval (Days)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Specs / Fluid Part # (Optional)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = CockpitBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (titleInput.isNotBlank()) {
                            onAddServiceReminder(titleInput, ServiceCategory.OIL, daysInput.toIntOrNull() ?: 180, notesInput)
                            showAddReminder = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026))
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddReminder = false }) { Text("Cancel", color = TextSecondary) }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!routineLogMessage.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = ElectricCyan.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(routineLogMessage, color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissRoutineMessage) { Text("OK", color = ElectricCyan) }
                }
            }
        }

        if (!codingStatusMessage.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = EmeraldOk.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, EmeraldOk)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(codingStatusMessage, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissCodingMessage) { Text("OK", color = EmeraldOk) }
                }
            }
        }

        // 1. DIY Maintenance Logbook
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = EmeraldOk, modifier = Modifier.size(18.dp))
                        Text("DIY MAINTENANCE LOGBOOK", color = EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    }
                    OutlinedButton(onClick = { showAddReminder = true }, border = BorderStroke(1.dp, EmeraldOk)) {
                        Text("+ Add", color = EmeraldOk, fontSize = 11.sp)
                    }
                }
                reminders.forEach { item ->
                    val remaining = item.daysRemaining()
                    val color = when {
                        remaining <= 0 -> CrimsonAlert
                        remaining <= 30 -> AmberWarn
                        else -> EmeraldOk
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (remaining <= 0) "OVERDUE by ${-remaining}d" else "Due in $remaining days · Every ${item.intervalDays}d",
                                    color = color,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (item.notes.isNotBlank()) {
                                    Text(item.notes, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onMarkServiceDone(item.id) }) {
                                    Text("Done", color = EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { onDeleteServiceReminder(item.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Guided UDS Service Procedures
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, CockpitBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = AmberWarn, modifier = Modifier.size(18.dp))
                    Text("GUIDED UDS SERVICE PROCEDURES (OPEN)", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                }
                BuiltInCommunityPacks.guidedServiceRoutines.forEach { routine ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(routine.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(routine.description, color = TextSecondary, fontSize = 11.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { pendingRoutine = routine },
                                enabled = isConnected,
                                border = BorderStroke(1.dp, if (isConnected) AmberWarn else CockpitBorder)
                            ) {
                                Text("Run", color = if (isConnected) AmberWarn else TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 3. Open-Source Car Coding Vault with Mandatory Pre-Write Backup
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text("CAR CODING VAULT (AUTO-BACKUP + REVERT)", color = ElectricCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                }
                Text(
                    text = "Reads & saves factory DID value locally before modifying ECU coding. Reverts cleanly in 1 tap.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                BuiltInCommunityPacks.carCodingEntries.forEach { entry ->
                    val backup = codingBackups.firstOrNull { it.entryId == entry.id }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = CockpitBackground,
                        border = BorderStroke(1.dp, if (backup != null) EmeraldOk.copy(alpha = 0.55f) else CockpitBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("${entry.platformTag} · CAN ${entry.canTxHeader} (${entry.readCommand})", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                                if (backup != null) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = EmeraldOk.copy(alpha = 0.16f)) {
                                        Text(
                                            text = "OEM: ${backup.originalHexPayload}",
                                            color = EmeraldOk,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(entry.description, color = TextSecondary, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                entry.options.forEach { (optLabel, hexVal) ->
                                    OutlinedButton(
                                        onClick = { pendingCoding = Triple(entry, optLabel, hexVal) },
                                        enabled = isConnected,
                                        border = BorderStroke(1.dp, if (isConnected) ElectricCyan else CockpitBorder),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(optLabel, color = if (isConnected) ElectricCyan else TextSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                            if (backup != null) {
                                Button(
                                    onClick = { onRevertCoding(entry) },
                                    enabled = isConnected,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarn, contentColor = Color(0xFF221600)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Revert to Factory Backup (${backup.originalHexPayload})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
