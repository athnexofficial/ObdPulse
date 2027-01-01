package com.obdpulse.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.obdpulse.app.ObdPulseApplication
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AlertPreferences
import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.ChartMetric
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.PollingSpeed
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.VehicleGarageProfile
import com.obdpulse.app.model.VehiclePowertrainMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class AppDestination(val route: String, val label: String) {
    DASHBOARD("dashboard", "Live"),
    DIAGNOSTICS("diagnostics", "DTCs"),
    HISTORY("history", "History"),
    ALERTS("alerts", "Alerts"),
    CONNECT("connect", "Connect")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val app = application as ObdPulseApplication
    val session = app.sessionManager
    val scanner = app.bluetoothScanner
    val advancedFeatures = session.advancedFeatures

    private val _currentTab = MutableStateFlow(AppDestination.DASHBOARD)
    val currentTab: StateFlow<AppDestination> = _currentTab.asStateFlow()

    private val _selectedDiagTab = MutableStateFlow(0)
    val selectedDiagTab: StateFlow<Int> = _selectedDiagTab.asStateFlow()

    private val _selectedChartMetric = MutableStateFlow(ChartMetric.RPM)
    val selectedChartMetric: StateFlow<ChartMetric> = _selectedChartMetric.asStateFlow()

    private val _isHudModeEnabled = MutableStateFlow(false)
    val isHudModeEnabled: StateFlow<Boolean> = _isHudModeEnabled.asStateFlow()

    fun navigateTo(destination: AppDestination) {
        _currentTab.value = destination
        if (destination == AppDestination.CONNECT) {
            val type = session.selectedAdapterType.value
            if (type == AdapterType.BLUETOOTH_CLASSIC || type == AdapterType.BLUETOOTH_LE) {
                scanner.loadPairedDevices(type)
            } else if (type == AdapterType.USB_OTG) {
                scanner.startScan(AdapterType.USB_OTG)
            }
        }
    }

    fun selectDiagTab(tabIndex: Int) {
        _selectedDiagTab.value = tabIndex.coerceIn(0, 3)
    }

    fun openUsedCarAudit() {
        _selectedDiagTab.value = 2
        _currentTab.value = AppDestination.DIAGNOSTICS
    }

    fun setHudModeEnabled(enabled: Boolean) {
        _isHudModeEnabled.value = enabled
    }

    fun selectChartMetric(metric: ChartMetric) {
        _selectedChartMetric.value = metric
    }

    fun selectAdapterType(type: AdapterType) {
        session.selectAdapterType(type)
        if (type == AdapterType.USB_OTG) {
            scanner.startScan(AdapterType.USB_OTG)
        }
    }

    fun setPowertrainMode(mode: VehiclePowertrainMode) {
        session.setPowertrainMode(mode)
        if (mode == VehiclePowertrainMode.EV && !_selectedChartMetric.value.isRelevantFor(ResolvedVehicleType.EV)) {
            _selectedChartMetric.value = ChartMetric.HV_POWER
        } else if (mode == VehiclePowertrainMode.ICE && !_selectedChartMetric.value.isRelevantFor(ResolvedVehicleType.ICE)) {
            _selectedChartMetric.value = ChartMetric.RPM
        }
    }

    fun setEvUdsProfile(profile: EvUdsProfile) = session.setEvUdsProfile(profile)
    fun setCustomEvCanConfig(tx: String, rx: String, cmd: String) = session.setCustomEvCanConfig(tx, rx, cmd)
    fun setEvRegenLevel(level: EvRegenLevel) = session.setEvRegenLevel(level)
    fun setSimulatorVehicleType(type: ResolvedVehicleType) {
        session.setSimulatorVehicleType(type)
        if (type == ResolvedVehicleType.EV) {
            _selectedChartMetric.value = ChartMetric.HV_POWER
        } else if (_selectedChartMetric.value == ChartMetric.HV_POWER || _selectedChartMetric.value == ChartMetric.HV_SOC) {
            _selectedChartMetric.value = ChartMetric.RPM
        }
    }

    fun toggleUnitSystem() = session.toggleUnitSystem()
    fun connectSimulator(typeOverride: ResolvedVehicleType? = null) = session.connectSimulator(typeOverride)
    fun connectWifi(host: String, port: Int) = session.connectWifi(host, port)
    fun connectBluetoothDevice(device: ObdDeviceItem, preferredType: AdapterType) =
        session.connectDevice(device, preferredType)

    fun connectUsbDevice(device: ObdDeviceItem) = session.connectUsbDevice(device)

    fun connectFromGarage(profile: VehicleGarageProfile) = session.connectFromGarage(profile)
    fun updateGarageProfile(profile: VehicleGarageProfile) = session.updateGarageProfile(profile)
    fun deleteGarageProfile(profileId: String) = session.deleteGarageProfile(profileId)

    fun disconnect() = session.disconnect()
    fun startBluetoothScan(type: AdapterType) = scanner.startScan(type)
    fun stopBluetoothScan() = scanner.stopScan()
    fun refreshPairedDevices(type: AdapterType) {
        if (type == AdapterType.USB_OTG) scanner.startScan(type) else scanner.loadPairedDevices(type)
    }

    fun setPollingSpeed(speed: PollingSpeed) = session.setPollingSpeed(speed)
    fun setProtocolOption(option: ObdProtocolOption) = session.setProtocolOption(option)
    fun updateAlertPreferences(transform: (AlertPreferences) -> AlertPreferences) =
        session.updateAlertPreferences(transform)

    fun updateAlertRule(rule: AlertRule) = session.updateAlertRule(rule)

    fun scanDtcs() = session.scanDtcs()
    fun clearDtcs() = session.clearDtcs()
    fun runExtendedDiagnosticsScan() = session.runExtendedDiagnosticsScan()
    fun exportPrePurchaseAuditFile(report: com.obdpulse.app.model.PrePurchaseAuditReport): File =
        session.exportPrePurchaseAuditFile(report)

    fun updateUsedCarAuditDraft(transform: (com.obdpulse.app.model.UsedCarAuditDraft) -> com.obdpulse.app.model.UsedCarAuditDraft) =
        advancedFeatures.updateUsedCarAuditDraft(transform)

    fun cycleChecklistItem(id: String) = advancedFeatures.cycleChecklistItem(id)
    fun resetUsedCarAuditDraft() = advancedFeatures.resetUsedCarAuditDraft()
    fun saveCurrentAuditToVault(report: com.obdpulse.app.model.PrePurchaseAuditReport) =
        advancedFeatures.saveCurrentAuditToVault(report)

    fun loadSavedAuditToViewer(report: com.obdpulse.app.model.PrePurchaseAuditReport) =
        advancedFeatures.loadSavedAuditToViewer(report)

    fun deleteSavedCarAudit(id: String) = advancedFeatures.deleteSavedCarAudit(id)

    fun acknowledgeAlert(id: String) = session.acknowledgeAlert(id)
    fun acknowledgeAllAlerts() = session.acknowledgeAllAlerts()
    fun clearResolvedAlertHistory() = session.clearResolvedAlertHistory()

    fun renameTrip(tripId: String, title: String, notes: String) = session.renameTrip(tripId, title, notes)
    fun deleteTrip(tripId: String) = session.deleteTrip(tripId)
    fun clearAllSavedTrips() = session.clearAllSavedTrips()
    fun clearCachedVehicleMemory() = session.clearCachedVehicleMemory()
    fun exportTripCsvFile(trip: TripSessionRecord): File = session.exportTripCsvFile(trip)
    fun exportTripGpxFile(trip: TripSessionRecord): File = session.exportTripGpxFile(trip)

    fun toggleCustomPidEnabled(id: String) = advancedFeatures.toggleCustomPidEnabled(id)
    fun toggleCustomPidPinned(id: String) = advancedFeatures.toggleCustomPidPinned(id)
    fun addOrUpdateCustomPid(def: com.obdpulse.app.model.CustomPidDefinition) = advancedFeatures.addOrUpdateCustomPid(def)
    fun deleteCustomPid(id: String) = advancedFeatures.deleteCustomPid(id)
    fun importTorqueCsv(csv: String, tag: String): Int = advancedFeatures.importTorqueCsv(csv, tag)

    fun markServiceDone(id: String) = advancedFeatures.markServiceDone(id)
    fun addServiceReminder(title: String, category: com.obdpulse.app.model.ServiceCategory, days: Int, notes: String) =
        advancedFeatures.addServiceReminder(title, category, days, notes)

    fun deleteServiceReminder(id: String) = advancedFeatures.deleteServiceReminder(id)
    fun runGuidedServiceRoutine(routine: com.obdpulse.app.model.GuidedServiceRoutine) =
        session.runGuidedServiceRoutine(routine)

    fun applyCodingOption(entry: com.obdpulse.app.model.CarCodingEntry, label: String, hex: String) =
        session.applyCodingOption(entry, label, hex)

    fun revertCoding(entry: com.obdpulse.app.model.CarCodingEntry) = session.revertCoding(entry)
    fun setGpsLoggingEnabled(enabled: Boolean) = advancedFeatures.setGpsLoggingEnabled(enabled)
    fun updateTelemetryBridgeConfig(cfg: com.obdpulse.app.model.TelemetryBridgeConfig) =
        advancedFeatures.updateTelemetryBridgeConfig(cfg)

    fun dismissRoutineMessage() = advancedFeatures.dismissRoutineMessage()
    fun dismissCodingMessage() = advancedFeatures.dismissCodingMessage()

    fun deleteBlackboxRecord(id: String) = session.deleteBlackboxRecord(id)
    fun clearAllBlackboxRecords() = session.clearAllBlackboxRecords()
    fun resetSprintTimer() = session.resetSprintTimer()

    fun sendRawCommand(command: String) = session.sendRawCommand(command)
    fun clearTerminalLogs() = session.clearTerminalLogs()

    fun toggleSimOverheat() = session.toggleSimOverheat()
    fun toggleSimLowBattery() = session.toggleSimLowBattery()
    fun toggleSimHighRpm() = session.toggleSimHighRpm()
    fun toggleSimLowFuel() = session.toggleSimLowFuel()
    fun toggleSimEvPackOverheat() = session.toggleSimEvPackOverheat()
    fun toggleSimEvCellImbalance() = session.toggleSimEvCellImbalance()
    fun toggleSimEvLowSoc() = session.toggleSimEvLowSoc()
    fun toggleSimEvCharging() = session.toggleSimEvCharging()
    fun injectSimDtc(code: String) = session.injectSimDtc(code)
    fun clearSimFaults() = session.clearSimFaults()
}
