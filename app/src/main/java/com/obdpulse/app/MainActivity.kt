package com.obdpulse.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.ConnectionStatus
import com.obdpulse.app.obd.transport.UsbObdScanner
import com.obdpulse.app.ui.AppDestination
import com.obdpulse.app.ui.MainViewModel
import com.obdpulse.app.ui.components.HealthDot
import com.obdpulse.app.ui.screens.AlertsScreen
import com.obdpulse.app.ui.screens.ConnectionScreen
import com.obdpulse.app.ui.screens.DashboardScreen
import com.obdpulse.app.ui.screens.DiagnosticsScreen
import com.obdpulse.app.ui.screens.HistoryScreen
import com.obdpulse.app.ui.screens.HudScreen
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBackground
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.ObdPulseTheme
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_NAV_TARGET = "extra_nav_target"
    }

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            ObdPulseTheme {
                ObdPulseAppScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_NAV_TARGET) == "alerts") {
            viewModel.navigateTo(AppDestination.ALERTS)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObdPulseAppScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var permissionRefreshTick by remember { mutableIntStateOf(0) }

    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val isHudMode by viewModel.isHudModeEnabled.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.session.connectionStatus.collectAsStateWithLifecycle()
    val connectedDeviceLabel by viewModel.session.connectedDeviceLabel.collectAsStateWithLifecycle()
    val selectedAdapterType by viewModel.session.selectedAdapterType.collectAsStateWithLifecycle()
    val powertrainMode by viewModel.session.powertrainMode.collectAsStateWithLifecycle()
    val evUdsProfile by viewModel.session.evUdsProfile.collectAsStateWithLifecycle()
    val customEvCanConfig by viewModel.session.customEvCanConfig.collectAsStateWithLifecycle()
    val evRegenLevel by viewModel.session.evRegenLevel.collectAsStateWithLifecycle()
    val lastError by viewModel.session.lastError.collectAsStateWithLifecycle()
    val telemetry by viewModel.session.telemetry.collectAsStateWithLifecycle()
    val history by viewModel.session.telemetryHistory.collectAsStateWithLifecycle()
    val unitSystem by viewModel.session.unitSystem.collectAsStateWithLifecycle()
    val selectedChartMetric by viewModel.selectedChartMetric.collectAsStateWithLifecycle()
    val dtcScanResult by viewModel.session.dtcScanResult.collectAsStateWithLifecycle()
    val activeAlerts by viewModel.session.activeAlerts.collectAsStateWithLifecycle()
    val alertHistory by viewModel.session.alertHistory.collectAsStateWithLifecycle()
    val alertRules by viewModel.session.alertRules.collectAsStateWithLifecycle()
    val alertPreferences by viewModel.session.alertPreferences.collectAsStateWithLifecycle()
    val wifiConfig by viewModel.session.wifiConfig.collectAsStateWithLifecycle()
    val pollingSpeed by viewModel.session.pollingSpeed.collectAsStateWithLifecycle()
    val protocolOption by viewModel.session.protocolOption.collectAsStateWithLifecycle()
    val terminalLogs by viewModel.session.terminalLogs.collectAsStateWithLifecycle()
    val simulatorFaults by viewModel.session.simulatorFaults.collectAsStateWithLifecycle()

    val savedTrips by viewModel.session.savedTrips.collectAsStateWithLifecycle()
    val blackboxRecords by viewModel.session.blackboxRecords.collectAsStateWithLifecycle()
    val garageProfiles by viewModel.session.garageProfiles.collectAsStateWithLifecycle()
    val lifetimeStats by viewModel.session.lifetimeStats.collectAsStateWithLifecycle()
    val isShowingCachedData by viewModel.session.isShowingCachedData.collectAsStateWithLifecycle()
    val cachedTimestampMillis by viewModel.session.cachedTimestampMillis.collectAsStateWithLifecycle()
    val cachedDeviceLabel by viewModel.session.cachedDeviceLabel.collectAsStateWithLifecycle()
    val activeTripId by viewModel.session.activeTripId.collectAsStateWithLifecycle()
    val driveMetrics by viewModel.session.driveMetrics.collectAsStateWithLifecycle()
    val autoReconnectStatus by viewModel.session.autoReconnectStatus.collectAsStateWithLifecycle()

    val discoveredDevices by viewModel.scanner.devices.collectAsStateWithLifecycle()
    val isScanning by viewModel.scanner.isScanning.collectAsStateWithLifecycle()
    val scannerStatus by viewModel.scanner.scannerStatus.collectAsStateWithLifecycle()

    val extendedDiagnostics by viewModel.advancedFeatures.extendedDiagnostics.collectAsStateWithLifecycle()
    val selectedDiagTab by viewModel.selectedDiagTab.collectAsStateWithLifecycle()
    val usedCarAuditDraft by viewModel.advancedFeatures.usedCarAuditDraft.collectAsStateWithLifecycle()
    val savedCarAudits by viewModel.advancedFeatures.savedCarAudits.collectAsStateWithLifecycle()
    val customPids by viewModel.advancedFeatures.customPids.collectAsStateWithLifecycle()
    val customPidReadings by viewModel.advancedFeatures.customPidReadings.collectAsStateWithLifecycle()
    val serviceReminders by viewModel.advancedFeatures.serviceReminders.collectAsStateWithLifecycle()
    val codingBackups by viewModel.advancedFeatures.codingBackups.collectAsStateWithLifecycle()
    val gpsLoggingEnabled by viewModel.advancedFeatures.gpsLoggingEnabled.collectAsStateWithLifecycle()
    val telemetryBridgeConfig by viewModel.advancedFeatures.telemetryBridgeConfig.collectAsStateWithLifecycle()
    val bridgeStatus by viewModel.advancedFeatures.bridgeStatus.collectAsStateWithLifecycle()
    val routineLogMessage by viewModel.advancedFeatures.routineLogMessage.collectAsStateWithLifecycle()
    val codingStatusMessage by viewModel.advancedFeatures.codingStatusMessage.collectAsStateWithLifecycle()

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == UsbObdScanner.ACTION_USB_PERMISSION) {
                    viewModel.refreshPairedDevices(AdapterType.USB_OTG)
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(UsbObdScanner.ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRefreshTick++
        viewModel.refreshPairedDevices(selectedAdapterType)
    }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val count = viewModel.importTorqueCsv(text, "Torque CSV Pack")
                Toast.makeText(
                    context,
                    if (count > 0) "Imported $count Custom PID(s)!" else "No valid Torque CSV rows found.",
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val hasBluetoothPermissions = remember(permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    val hasLocationPermission = remember(permissionRefreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val hasNotificationPermission = remember(permissionRefreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requestBluetoothPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }

    fun requestLocationPermissions() {
        permissionLauncher.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    if (isHudMode) {
        HudScreen(
            telemetry = telemetry,
            driveMetrics = driveMetrics,
            activeAlerts = activeAlerts,
            unitSystem = unitSystem,
            onExitHud = { viewModel.setHudModeEnabled(false) }
        )
        return
    }

    Scaffold(
        containerColor = CockpitBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CockpitSurface,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "OBD Pulse",
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                        Surface(
                            modifier = Modifier.clickable { viewModel.navigateTo(AppDestination.CONNECT) },
                            shape = RoundedCornerShape(999.dp),
                            color = CockpitBackground,
                            border = BorderStroke(1.dp, CockpitBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HealthDot(
                                    isHealthy = connectionStatus != ConnectionStatus.ERROR,
                                    isWarning = connectionStatus == ConnectionStatus.CONNECTING ||
                                        connectionStatus == ConnectionStatus.INITIALIZING ||
                                        connectionStatus == ConnectionStatus.DISCONNECTED
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        connectionStatus == ConnectionStatus.CONNECTED -> "LIVE · ${telemetry.detectedVehicleType.badge}"
                                        connectionStatus == ConnectionStatus.CONNECTING -> "CONN..."
                                        connectionStatus == ConnectionStatus.INITIALIZING -> "INIT..."
                                        connectionStatus == ConnectionStatus.ERROR -> "ERROR"
                                        isShowingCachedData -> "CACHED"
                                        else -> "OFFLINE"
                                    },
                                    color = when {
                                        connectionStatus == ConnectionStatus.CONNECTED -> EmeraldOk
                                        connectionStatus == ConnectionStatus.CONNECTING || connectionStatus == ConnectionStatus.INITIALIZING -> AmberWarn
                                        connectionStatus == ConnectionStatus.ERROR -> CrimsonAlert
                                        isShowingCachedData -> ElectricCyan
                                        else -> TextSecondary
                                    },
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                },
                actions = {
                    Surface(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable { viewModel.toggleUnitSystem() },
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitBackground,
                        border = BorderStroke(1.dp, CockpitBorder)
                    ) {
                        Text(
                            text = unitSystem.shortBadge,
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CockpitSurface,
                contentColor = TextPrimary
            ) {
                AppDestination.entries.forEach { dest ->
                    val selected = currentTab == dest
                    val icon = when (dest) {
                        AppDestination.DASHBOARD -> Icons.Filled.Speed
                        AppDestination.DIAGNOSTICS -> Icons.Filled.Build
                        AppDestination.HISTORY -> Icons.Filled.History
                        AppDestination.ALERTS -> Icons.Filled.Notifications
                        AppDestination.CONNECT -> Icons.Filled.Bluetooth
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.navigateTo(dest) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricCyan,
                            selectedTextColor = ElectricCyan,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = ElectricCyan.copy(alpha = 0.16f)
                        ),
                        icon = {
                            val badgeCount = when (dest) {
                                AppDestination.ALERTS -> activeAlerts.size
                                AppDestination.DIAGNOSTICS -> dtcScanResult.totalCount
                                AppDestination.HISTORY -> savedTrips.size
                                else -> 0
                            }
                            if (badgeCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = if (dest == AppDestination.HISTORY) ElectricCyan else CrimsonAlert,
                                            contentColor = if (dest == AppDestination.HISTORY) Color(0xFF002026) else Color.White
                                        ) {
                                            Text(badgeCount.toString(), fontSize = 10.sp)
                                        }
                                    }
                                ) {
                                    Icon(icon, contentDescription = dest.label, modifier = Modifier.size(21.dp))
                                }
                            } else {
                                Icon(icon, contentDescription = dest.label, modifier = Modifier.size(21.dp))
                            }
                        },
                        label = {
                            Text(
                                text = dest.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppDestination.DASHBOARD -> DashboardScreen(
                    connectionStatus = connectionStatus,
                    adapterType = selectedAdapterType,
                    telemetry = telemetry,
                    history = history,
                    unitSystem = unitSystem,
                    selectedChartMetric = selectedChartMetric,
                    activeAlerts = activeAlerts,
                    alertRules = alertRules,
                    driveMetrics = driveMetrics,
                    evRegenLevel = evRegenLevel,
                    simulatorFaults = simulatorFaults,
                    isShowingCachedData = isShowingCachedData,
                    cachedTimestampMillis = cachedTimestampMillis,
                    cachedDeviceLabel = cachedDeviceLabel,
                    savedTripsCount = savedTrips.size,
                    autoReconnectStatus = autoReconnectStatus,
                    customPidReadings = customPidReadings,
                    onSelectChartMetric = viewModel::selectChartMetric,
                    onSelectEvRegenLevel = viewModel::setEvRegenLevel,
                    onAcknowledgeAllAlerts = viewModel::acknowledgeAllAlerts,
                    onOpenHud = { viewModel.setHudModeEnabled(true) },
                    onOpenAlerts = { viewModel.navigateTo(AppDestination.ALERTS) },
                    onOpenDiagnostics = { viewModel.navigateTo(AppDestination.DIAGNOSTICS) },
                    onOpenUsedCarAudit = viewModel::openUsedCarAudit,
                    onOpenHistory = { viewModel.navigateTo(AppDestination.HISTORY) },
                    onOpenConnect = { viewModel.navigateTo(AppDestination.CONNECT) },
                    onClearCachedMemory = viewModel::clearCachedVehicleMemory,
                    onResetSprintTimer = viewModel::resetSprintTimer,
                    onLaunchSimulator = { simType ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectSimulator(simType)
                    },
                    onSetSimVehicleType = viewModel::setSimulatorVehicleType,
                    onToggleSimOverheat = viewModel::toggleSimOverheat,
                    onToggleSimLowBattery = viewModel::toggleSimLowBattery,
                    onToggleSimHighRpm = viewModel::toggleSimHighRpm,
                    onToggleSimLowFuel = viewModel::toggleSimLowFuel,
                    onToggleSimEvPackOverheat = viewModel::toggleSimEvPackOverheat,
                    onToggleSimEvCellImbalance = viewModel::toggleSimEvCellImbalance,
                    onToggleSimEvLowSoc = viewModel::toggleSimEvLowSoc,
                    onToggleSimEvCharging = viewModel::toggleSimEvCharging,
                    onInjectSimDtc = { viewModel.injectSimDtc("P0300") },
                    onClearSimFaults = viewModel::clearSimFaults
                )

                AppDestination.DIAGNOSTICS -> DiagnosticsScreen(
                    connectionStatus = connectionStatus,
                    telemetry = telemetry,
                    scanResult = dtcScanResult,
                    isShowingCachedData = isShowingCachedData,
                    cachedTimestampMillis = cachedTimestampMillis,
                    cachedDeviceLabel = cachedDeviceLabel,
                    extendedDiagnostics = extendedDiagnostics,
                    selectedDiagTab = selectedDiagTab,
                    usedCarAuditDraft = usedCarAuditDraft,
                    savedCarAudits = savedCarAudits,
                    serviceReminders = serviceReminders,
                    codingBackups = codingBackups,
                    routineLogMessage = routineLogMessage,
                    codingStatusMessage = codingStatusMessage,
                    unitSystem = unitSystem,
                    onSelectDiagTab = viewModel::selectDiagTab,
                    onScanDtcs = viewModel::scanDtcs,
                    onClearDtcs = viewModel::clearDtcs,
                    onRunExtendedScan = viewModel::runExtendedDiagnosticsScan,
                    onUpdateAuditDraft = viewModel::updateUsedCarAuditDraft,
                    onCycleChecklistItem = viewModel::cycleChecklistItem,
                    onResetAuditDraft = viewModel::resetUsedCarAuditDraft,
                    onSaveAuditToVault = viewModel::saveCurrentAuditToVault,
                    onLoadSavedAudit = viewModel::loadSavedAuditToViewer,
                    onDeleteSavedAudit = viewModel::deleteSavedCarAudit,
                    onExportAuditReport = { report ->
                        runCatching {
                            val file = viewModel.exportPrePurchaseAuditFile(report)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "OBD Pulse Used-Car Audit (${report.vin ?: "Vehicle"})")
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Audit Report"))
                        }
                    },
                    onMarkServiceDone = viewModel::markServiceDone,
                    onAddServiceReminder = viewModel::addServiceReminder,
                    onDeleteServiceReminder = viewModel::deleteServiceReminder,
                    onRunServiceRoutine = viewModel::runGuidedServiceRoutine,
                    onApplyCodingOption = viewModel::applyCodingOption,
                    onRevertCoding = viewModel::revertCoding,
                    onDismissRoutineMessage = viewModel::dismissRoutineMessage,
                    onDismissCodingMessage = viewModel::dismissCodingMessage,
                    onOpenConnect = { viewModel.navigateTo(AppDestination.CONNECT) }
                )

                AppDestination.HISTORY -> HistoryScreen(
                    savedTrips = savedTrips,
                    blackboxRecords = blackboxRecords,
                    lifetimeStats = lifetimeStats,
                    activeTripId = activeTripId,
                    lastTelemetry = telemetry,
                    lastCachedTimestampMillis = cachedTimestampMillis,
                    lastCachedDeviceLabel = cachedDeviceLabel,
                    unitSystem = unitSystem,
                    onRenameTrip = viewModel::renameTrip,
                    onDeleteTrip = viewModel::deleteTrip,
                    onClearAllTrips = viewModel::clearAllSavedTrips,
                    onDeleteBlackboxRecord = viewModel::deleteBlackboxRecord,
                    onClearAllBlackboxRecords = viewModel::clearAllBlackboxRecords,
                    onExportTripCsv = { trip ->
                        runCatching {
                            val csvFile = viewModel.exportTripCsvFile(trip)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                csvFile
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "OBD Pulse Trip: ${trip.title}")
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export Trip CSV"))
                        }
                    },
                    onExportTripGpx = { trip ->
                        runCatching {
                            val gpxFile = viewModel.exportTripGpxFile(trip)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                gpxFile
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/gpx+xml"
                                putExtra(Intent.EXTRA_SUBJECT, "OBD Pulse Route GPX: ${trip.title}")
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Export GPX Route"))
                        }
                    },
                    onOpenConnect = { viewModel.navigateTo(AppDestination.CONNECT) }
                )

                AppDestination.ALERTS -> AlertsScreen(
                    activeAlerts = activeAlerts,
                    alertHistory = alertHistory,
                    alertRules = alertRules,
                    alertPreferences = alertPreferences,
                    detectedVehicleType = telemetry.detectedVehicleType,
                    unitSystem = unitSystem,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onAcknowledgeAlert = viewModel::acknowledgeAlert,
                    onAcknowledgeAll = viewModel::acknowledgeAllAlerts,
                    onClearResolvedHistory = viewModel::clearResolvedAlertHistory,
                    onUpdatePreferences = viewModel::updateAlertPreferences,
                    onUpdateRule = viewModel::updateAlertRule
                )

                AppDestination.CONNECT -> ConnectionScreen(
                    selectedAdapterType = selectedAdapterType,
                    powertrainMode = powertrainMode,
                    detectedVehicleType = telemetry.detectedVehicleType,
                    evUdsProfile = evUdsProfile,
                    customEvCanConfig = customEvCanConfig,
                    evRegenLevel = evRegenLevel,
                    connectionStatus = connectionStatus,
                    connectedDeviceLabel = connectedDeviceLabel,
                    lastError = lastError,
                    wifiConfig = wifiConfig,
                    pollingSpeed = pollingSpeed,
                    protocolOption = protocolOption,
                    unitSystem = unitSystem,
                    garageProfiles = garageProfiles,
                    discoveredDevices = discoveredDevices,
                    isScanning = isScanning,
                    scannerStatus = scannerStatus,
                    hasBluetoothPermissions = hasBluetoothPermissions,
                    gpsLoggingEnabled = gpsLoggingEnabled,
                    hasLocationPermission = hasLocationPermission,
                    customPids = customPids,
                    telemetryBridgeConfig = telemetryBridgeConfig,
                    bridgeStatus = bridgeStatus,
                    terminalLogs = terminalLogs,
                    onRequestBluetoothPermissions = ::requestBluetoothPermissions,
                    onToggleGpsLogging = { enabled ->
                        if (enabled && !hasLocationPermission) {
                            requestLocationPermissions()
                        }
                        viewModel.setGpsLoggingEnabled(enabled)
                    },
                    onSelectAdapterType = viewModel::selectAdapterType,
                    onSelectPowertrainMode = viewModel::setPowertrainMode,
                    onSelectEvUdsProfile = viewModel::setEvUdsProfile,
                    onSaveCustomEvCanConfig = viewModel::setCustomEvCanConfig,
                    onSelectEvRegenLevel = viewModel::setEvRegenLevel,
                    onConnectSimulator = { simType ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectSimulator(simType)
                    },
                    onConnectWifi = { host, port ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectWifi(host, port)
                    },
                    onConnectBluetoothDevice = { device, type ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        if (type == AdapterType.USB_OTG) {
                            viewModel.connectUsbDevice(device)
                        } else {
                            viewModel.connectBluetoothDevice(device, type)
                        }
                    },
                    onConnectFromGarage = { profile ->
                        if (!hasNotificationPermission) requestNotificationPermission()
                        viewModel.connectFromGarage(profile)
                    },
                    onUpdateGarageProfile = viewModel::updateGarageProfile,
                    onDeleteGarageProfile = viewModel::deleteGarageProfile,
                    onDisconnect = viewModel::disconnect,
                    onStartScan = { type ->
                        if (type != AdapterType.USB_OTG && !hasBluetoothPermissions) {
                            requestBluetoothPermissions()
                        } else {
                            viewModel.startBluetoothScan(type)
                        }
                    },
                    onStopScan = viewModel::stopBluetoothScan,
                    onRefreshPaired = viewModel::refreshPairedDevices,
                    onSelectPollingSpeed = viewModel::setPollingSpeed,
                    onSelectProtocol = viewModel::setProtocolOption,
                    onToggleUnitSystem = viewModel::toggleUnitSystem,
                    onToggleCustomPidEnabled = viewModel::toggleCustomPidEnabled,
                    onToggleCustomPidPinned = viewModel::toggleCustomPidPinned,
                    onAddOrUpdateCustomPid = viewModel::addOrUpdateCustomPid,
                    onDeleteCustomPid = viewModel::deleteCustomPid,
                    onImportTorqueCsvClick = {
                        csvPickerLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                    },
                    onUpdateTelemetryBridgeConfig = viewModel::updateTelemetryBridgeConfig,
                    onSendRawCommand = viewModel::sendRawCommand,
                    onClearTerminalLogs = viewModel::clearTerminalLogs,
                    onOpenUsedCarAudit = viewModel::openUsedCarAudit
                )
            }
        }
    }
}
