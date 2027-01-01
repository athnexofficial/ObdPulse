package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.DtcSeverity
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary

@Composable
fun DiagnosticsScreen(
    connectionStatus: ConnectionStatus,
    telemetry: VehicleTelemetry,
    scanResult: DtcScanResult,
    isShowingCachedData: Boolean,
    cachedTimestampMillis: Long,
    cachedDeviceLabel: String?,
    extendedDiagnostics: com.obdpulse.app.model.ExtendedEcuDiagnostics = com.obdpulse.app.model.ExtendedEcuDiagnostics(),
    usedCarAuditDraft: com.obdpulse.app.model.UsedCarAuditDraft = com.obdpulse.app.model.UsedCarAuditDraft(),
    savedCarAudits: List<com.obdpulse.app.model.PrePurchaseAuditReport> = emptyList(),
    selectedDiagTab: Int = 0,
    serviceReminders: List<com.obdpulse.app.model.ServiceReminderItem> = emptyList(),
    codingBackups: List<com.obdpulse.app.model.CarCodingBackupRecord> = emptyList(),
    routineLogMessage: String? = null,
    codingStatusMessage: String? = null,
    unitSystem: com.obdpulse.app.model.UnitSystem = com.obdpulse.app.model.UnitSystem.METRIC,
    onSelectDiagTab: (Int) -> Unit = {},
    onScanDtcs: () -> Unit,
    onClearDtcs: () -> Unit,
    onRunExtendedScan: () -> Unit = {},
    onUpdateAuditDraft: ((com.obdpulse.app.model.UsedCarAuditDraft) -> com.obdpulse.app.model.UsedCarAuditDraft) -> Unit = {},
    onCycleChecklistItem: (String) -> Unit = {},
    onResetAuditDraft: () -> Unit = {},
    onSaveAuditToVault: (com.obdpulse.app.model.PrePurchaseAuditReport) -> Unit = {},
    onLoadSavedAudit: (com.obdpulse.app.model.PrePurchaseAuditReport) -> Unit = {},
    onDeleteSavedAudit: (String) -> Unit = {},
    onExportAuditReport: (com.obdpulse.app.model.PrePurchaseAuditReport) -> Unit = {},
    onMarkServiceDone: (String) -> Unit = {},
    onAddServiceReminder: (String, com.obdpulse.app.model.ServiceCategory, Int, String) -> Unit = { _, _, _, _ -> },
    onDeleteServiceReminder: (String) -> Unit = {},
    onRunServiceRoutine: (com.obdpulse.app.model.GuidedServiceRoutine) -> Unit = {},
    onApplyCodingOption: (com.obdpulse.app.model.CarCodingEntry, String, String) -> Unit = { _, _, _ -> },
    onRevertCoding: (com.obdpulse.app.model.CarCodingEntry) -> Unit = {},
    onDismissRoutineMessage: () -> Unit = {},
    onDismissCodingMessage: () -> Unit = {},
    onOpenConnect: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }
    val diagTabs = listOf(
        "DTCs & Freeze Frame",
        "Readiness & Mode 06",
        "Used-Car Audit",
        "Service & Coding"
    )

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CockpitSurfaceElevated,
            title = {
                Text("Clear Diagnostic Trouble Codes?", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "This sends OBD-II Mode 04 to erase stored codes and turn off the Check Engine light. Make sure ignition is ON (engine OFF recommended), and understand that clearing codes resets emission readiness monitors.",
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
                ) {
                    Text("Clear Codes", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                diagTabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedDiagTab == idx,
                        onClick = { onSelectDiagTab(idx) },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }
        }

        // Vehicle Diagnostic Summary Card
        item {
            val hasFaults = scanResult.milOn || scanResult.totalCount > 0
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (hasFaults) CrimsonAlert.copy(alpha = 0.13f) else CockpitSurface,
                border = BorderStroke(1.dp, if (hasFaults) CrimsonAlert else CockpitBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (hasFaults) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (hasFaults) CrimsonAlert else EmeraldOk,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasFaults) {
                                    "MIL Active · ${scanResult.totalCount} Code(s) Found"
                                } else {
                                    "Check Engine Light OFF"
                                },
                                color = TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    append("Protocol: ${telemetry.protocolName}")
                                    if (!telemetry.vin.isNullOrBlank()) {
                                        append("\nVIN: ${telemetry.vin}")
                                    }
                                    if (telemetry.supportedPidCount > 0) {
                                        append("\nSupported Mode 01 PIDs: ${telemetry.supportedPidCount}")
                                    }
                                    if (connectionStatus != ConnectionStatus.CONNECTED && isShowingCachedData && cachedTimestampMillis > 0L) {
                                        val timeLabel = java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault())
                                            .format(java.util.Date(cachedTimestampMillis))
                                        append("\nSaved Snapshot: $timeLabel (${cachedDeviceLabel ?: "Vehicle"})")
                                    }
                                },
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    extendedDiagnostics.statusMessage?.let { extMsg ->
                        Text(text = extMsg, color = ElectricCyan, fontSize = 11.sp)
                    }
                    scanResult.statusMessage?.let { msg ->
                        Text(text = msg, color = TextSecondary, fontSize = 12.sp)
                    }

                    if (connectionStatus == ConnectionStatus.CONNECTED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onScanDtcs,
                                enabled = !scanResult.isScanning && !extendedDiagnostics.isScanning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = Color(0xFF002026)
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (scanResult.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF002026)
                                    )
                                } else {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Scan DTC", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onRunExtendedScan,
                                enabled = !extendedDiagnostics.isScanning && !scanResult.isScanning,
                                border = BorderStroke(1.dp, EmeraldOk),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (extendedDiagnostics.isScanning) "Scanning..." else "Deep Audit", color = EmeraldOk, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { showClearDialog = true },
                                enabled = !scanResult.isScanning && !extendedDiagnostics.isScanning,
                                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f))
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                            }
                        }
                    } else {
                        Button(
                            onClick = onOpenConnect,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color(0xFF002026)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Connect Adapter to Scan ECU", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        when (selectedDiagTab) {
            0 -> {
                if (scanResult.totalCount == 0 && !scanResult.isScanning) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = CockpitSurface,
                            border = BorderStroke(1.dp, CockpitBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Build,
                                    contentDescription = null,
                                    tint = EmeraldOk,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = "No Stored, Pending, or Permanent Codes",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "If a Check Engine fault appears while driving, OBD Pulse automatically triggers a live scan and alerts you immediately.",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                val allCodes = scanResult.storedCodes + scanResult.pendingCodes + scanResult.permanentCodes
                items(allCodes, key = { "${it.category.name}_${it.code}" }) { dtc ->
                    DtcDetailCard(dtc = dtc)
                }

                item {
                    FreezeFrameCard(
                        snapshot = extendedDiagnostics.freezeFrame,
                        unitSystem = unitSystem
                    )
                }
            }

            1 -> {
                item {
                    ReadinessAndMode06Section(
                        isCompressionIgnition = extendedDiagnostics.isCompressionIgnition,
                        monitors = extendedDiagnostics.readinessMonitors,
                        mode06Results = extendedDiagnostics.mode06Results,
                        isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                        onRunDeepScan = onRunExtendedScan
                    )
                }
            }

            2 -> {
                item {
                    PrePurchaseAndMultiEcuSection(
                        audit = extendedDiagnostics.prePurchaseAudit,
                        ecuModules = extendedDiagnostics.ecuModules,
                        draft = usedCarAuditDraft,
                        savedAudits = savedCarAudits,
                        unitSystem = unitSystem,
                        isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                        isScanning = extendedDiagnostics.isScanning,
                        onUpdateDraft = onUpdateAuditDraft,
                        onCycleChecklistItem = onCycleChecklistItem,
                        onResetDraft = onResetAuditDraft,
                        onRunDeepScan = onRunExtendedScan,
                        onSaveAuditToVault = onSaveAuditToVault,
                        onLoadSavedAudit = onLoadSavedAudit,
                        onDeleteSavedAudit = onDeleteSavedAudit,
                        onExportAuditReport = onExportAuditReport
                    )
                }
            }

            else -> {
                item {
                    ServiceAndCodingSection(
                        reminders = serviceReminders,
                        codingBackups = codingBackups,
                        routineLogMessage = routineLogMessage,
                        codingStatusMessage = codingStatusMessage,
                        isConnected = connectionStatus == ConnectionStatus.CONNECTED,
                        onMarkServiceDone = onMarkServiceDone,
                        onAddServiceReminder = onAddServiceReminder,
                        onDeleteServiceReminder = onDeleteServiceReminder,
                        onRunServiceRoutine = onRunServiceRoutine,
                        onApplyCodingOption = onApplyCodingOption,
                        onRevertCoding = onRevertCoding,
                        onDismissRoutineMessage = onDismissRoutineMessage,
                        onDismissCodingMessage = onDismissCodingMessage
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DtcDetailCard(dtc: DiagnosticTroubleCode) {
    val sevColor = when (dtc.severity) {
        DtcSeverity.CRITICAL -> CrimsonAlert
        DtcSeverity.WARNING -> AmberWarn
        DtcSeverity.INFO -> ElectricCyan
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = sevColor.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = dtc.code,
                            color = sevColor,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = dtc.category.title,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = dtc.severity.label,
                    color = sevColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = dtc.description,
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Likely causes: ${dtc.possibleCauses}",
                color = TextSecondary,
                fontSize = 12.sp
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CockpitSurfaceElevated
            ) {
                Text(
                    text = "Advice: ${dtc.drivingAdvice}",
                    color = TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}
