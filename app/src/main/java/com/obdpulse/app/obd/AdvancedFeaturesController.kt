package com.obdpulse.app.obd

import android.content.Context
import com.obdpulse.app.data.SettingsRepository
import com.obdpulse.app.data.VehicleHistoryRepository
import com.obdpulse.app.model.BuyerCheckState
import com.obdpulse.app.model.CarCodingBackupRecord
import com.obdpulse.app.model.CarCodingEntry
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.CustomPidReading
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.ExtendedEcuDiagnostics
import com.obdpulse.app.model.GuidedServiceRoutine
import com.obdpulse.app.model.ObdDeviceItem
import com.obdpulse.app.model.PrePurchaseAuditReport
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.ServiceCategory
import com.obdpulse.app.model.ServiceReminderItem
import com.obdpulse.app.model.TelemetryBridgeConfig
import com.obdpulse.app.model.UsedCarAuditDraft
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.analytics.GpsSnapshot
import com.obdpulse.app.obd.analytics.TripLocationTracker
import com.obdpulse.app.obd.integration.BridgePushStatus
import com.obdpulse.app.obd.integration.TelemetryStreamBridge
import com.obdpulse.app.obd.protocol.BuiltInCommunityPacks
import com.obdpulse.app.obd.protocol.Elm327Client
import com.obdpulse.app.obd.protocol.TorqueCsvParser
import com.obdpulse.app.obd.transport.UsbObdScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Coordinates v1.4.0–v1.5.0 open-source features without bloating ObdSessionManager:
 * - Extended ECU / Freeze Frame / Readiness / Mode 06 / Multi-ECU / Used-Car Buyer Audit Vault
 * - Custom / OEM / Torque CSV PIDs
 * - DIY Service Logbook & Guided UDS Service Routines
 * - Pre-Write Car Coding Vault Backups & 1-Tap Revert
 * - Opt-in GPS Route Tracker
 * - ABRP & Home Assistant / Webhook Live Streamer
 * - USB-OTG Adapter Scanner
 */
class AdvancedFeaturesController(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val historyRepository: VehicleHistoryRepository
) {
    private val locationTracker = TripLocationTracker(context)
    private val streamBridge = TelemetryStreamBridge()

    private val _extendedDiagnostics = MutableStateFlow(ExtendedEcuDiagnostics())
    val extendedDiagnostics: StateFlow<ExtendedEcuDiagnostics> = _extendedDiagnostics.asStateFlow()

    private val _usedCarAuditDraft = MutableStateFlow(UsedCarAuditDraft())
    val usedCarAuditDraft: StateFlow<UsedCarAuditDraft> = _usedCarAuditDraft.asStateFlow()

    private val _savedCarAudits = MutableStateFlow(historyRepository.loadSavedCarAudits())
    val savedCarAudits: StateFlow<List<PrePurchaseAuditReport>> = _savedCarAudits.asStateFlow()

    private val _customPids = MutableStateFlow(loadInitialCustomPids())
    val customPids: StateFlow<List<CustomPidDefinition>> = _customPids.asStateFlow()

    private val _customPidReadings = MutableStateFlow<List<CustomPidReading>>(emptyList())
    val customPidReadings: StateFlow<List<CustomPidReading>> = _customPidReadings.asStateFlow()

    private val _serviceReminders = MutableStateFlow(loadInitialServiceReminders())
    val serviceReminders: StateFlow<List<ServiceReminderItem>> = _serviceReminders.asStateFlow()

    private val _codingBackups = MutableStateFlow(historyRepository.loadCodingBackups())
    val codingBackups: StateFlow<List<CarCodingBackupRecord>> = _codingBackups.asStateFlow()

    private val _gpsLoggingEnabled = MutableStateFlow(settingsRepository.loadGpsLoggingEnabled())
    val gpsLoggingEnabled: StateFlow<Boolean> = _gpsLoggingEnabled.asStateFlow()

    private val _telemetryBridgeConfig = MutableStateFlow(settingsRepository.loadTelemetryBridgeConfig())
    val telemetryBridgeConfig: StateFlow<TelemetryBridgeConfig> = _telemetryBridgeConfig.asStateFlow()

    private val _bridgeStatus = MutableStateFlow(BridgePushStatus())
    val bridgeStatus: StateFlow<BridgePushStatus> = _bridgeStatus.asStateFlow()

    private val _routineLogMessage = MutableStateFlow<String?>(null)
    val routineLogMessage: StateFlow<String?> = _routineLogMessage.asStateFlow()

    private val _codingStatusMessage = MutableStateFlow<String?>(null)
    val codingStatusMessage: StateFlow<String?> = _codingStatusMessage.asStateFlow()

    @Volatile
    private var lastCustomPidPollMillis: Long = 0L

    private fun loadInitialCustomPids(): List<CustomPidDefinition> {
        val saved = historyRepository.loadCustomPids()
        return if (saved.isNotEmpty()) saved else BuiltInCommunityPacks.defaultCustomPids
    }

    private fun loadInitialServiceReminders(): List<ServiceReminderItem> {
        val saved = historyRepository.loadServiceReminders()
        return if (saved.isNotEmpty()) saved else BuiltInCommunityPacks.defaultServiceReminders()
    }

    fun scanUsbAdapters(): List<ObdDeviceItem> = UsbObdScanner.scanDevices(context)

    fun onSessionConnected() {
        if (_gpsLoggingEnabled.value && locationTracker.hasLocationPermission()) {
            locationTracker.start()
        }
    }

    fun onSessionDisconnected() {
        locationTracker.stop()
        _customPidReadings.value = emptyList()
    }

    fun currentGpsSnapshot(): GpsSnapshot? {
        if (!_gpsLoggingEnabled.value) return null
        if (!locationTracker.hasLocationPermission()) return null
        locationTracker.start()
        return locationTracker.currentSnapshot()
    }

    fun hasLocationPermission(): Boolean = locationTracker.hasLocationPermission()

    fun setGpsLoggingEnabled(enabled: Boolean) {
        _gpsLoggingEnabled.value = enabled
        settingsRepository.saveGpsLoggingEnabled(enabled)
        if (enabled && locationTracker.hasLocationPermission()) {
            locationTracker.start()
        } else if (!enabled) {
            locationTracker.stop()
        }
    }

    fun updateTelemetryBridgeConfig(config: TelemetryBridgeConfig) {
        val sanitized = config.copy(intervalSeconds = config.intervalSeconds.coerceIn(2, 60))
        _telemetryBridgeConfig.value = sanitized
        settingsRepository.saveTelemetryBridgeConfig(sanitized)
    }

    suspend fun pollCustomPidsAndBridge(
        client: Elm327Client?,
        telemetry: VehicleTelemetry,
        dtcSummary: DtcScanResult
    ) {
        val now = System.currentTimeMillis()
        if (client != null && now - lastCustomPidPollMillis >= 1800L) {
            lastCustomPidPollMillis = now
            val readings = runCatching { client.pollCustomPids(_customPids.value) }.getOrNull()
            if (readings != null) {
                _customPidReadings.value = readings
            }
        }

        val gps = currentGpsSnapshot()
        val status = streamBridge.maybePublish(
            config = _telemetryBridgeConfig.value,
            telemetry = telemetry,
            customPidReadings = _customPidReadings.value,
            activeDtcs = dtcSummary.storedCodes.map { it.code },
            lat = gps?.latitude,
            lon = gps?.longitude,
            altitudeMeters = gps?.altitudeMeters
        )
        if (status != null) {
            _bridgeStatus.value = status
        }
    }

    suspend fun runExtendedScan(
        client: Elm327Client?,
        dtcSummary: DtcScanResult,
        telemetry: VehicleTelemetry?,
        vehicleType: ResolvedVehicleType
    ) {
        if (client == null) {
            _extendedDiagnostics.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "Connect an adapter or Demo Mode first to run Second-Hand Car Audit."
                )
            }
            return
        }
        _extendedDiagnostics.update {
            it.copy(isScanning = true, statusMessage = "Auditing ECU, Both Batteries, Odometer, Readiness & Multi-ECU...")
        }
        val result = runCatching {
            client.scanExtendedDiagnostics(
                dtcSummary = dtcSummary,
                telemetry = telemetry,
                vehicleType = vehicleType,
                unitSystem = settingsRepository.loadUnitSystem(),
                buyerDraft = _usedCarAuditDraft.value
            )
        }.getOrElse { err ->
            _extendedDiagnostics.value.copy(
                isScanning = false,
                statusMessage = "Deep audit failed: ${err.message ?: "ECU timeout"}"
            )
        }
        _extendedDiagnostics.value = result
    }

    fun updateUsedCarAuditDraft(transform: (UsedCarAuditDraft) -> UsedCarAuditDraft) {
        _usedCarAuditDraft.update(transform)
    }

    fun cycleChecklistItem(itemId: String) {
        _usedCarAuditDraft.update { draft ->
            val updatedChecklist = draft.checklist.map { item ->
                if (item.id == itemId) {
                    val nextState = when (item.state) {
                        BuyerCheckState.PENDING -> BuyerCheckState.VERIFIED_OK
                        BuyerCheckState.VERIFIED_OK -> BuyerCheckState.ISSUE_FOUND
                        BuyerCheckState.ISSUE_FOUND -> BuyerCheckState.PENDING
                    }
                    item.copy(state = nextState)
                } else {
                    item
                }
            }
            draft.copy(checklist = updatedChecklist)
        }
    }

    fun resetUsedCarAuditDraft() {
        _usedCarAuditDraft.value = UsedCarAuditDraft()
    }

    fun saveCurrentAuditToVault(report: PrePurchaseAuditReport) {
        val draft = _usedCarAuditDraft.value
        val toSave = report.copy(
            vehicleLabel = draft.vehicleLabel.trim().ifBlank { report.vehicleLabel },
            askingPriceOrNotes = draft.askingPriceOrNotes.trim().ifBlank { report.askingPriceOrNotes }
        )
        _savedCarAudits.value = historyRepository.saveCarAudit(toSave)
        _extendedDiagnostics.update {
            it.copy(
                prePurchaseAudit = toSave,
                statusMessage = "Saved '${toSave.vehicleLabel}' to Used-Car Comparison Vault!"
            )
        }
    }

    fun loadSavedAuditToViewer(report: PrePurchaseAuditReport) {
        _extendedDiagnostics.update {
            it.copy(
                prePurchaseAudit = report,
                statusMessage = "Loaded saved buyer audit: ${report.vehicleLabel}"
            )
        }
    }

    fun deleteSavedCarAudit(auditId: String) {
        _savedCarAudits.value = historyRepository.deleteCarAudit(auditId)
    }

    fun toggleCustomPidEnabled(id: String) {
        _customPids.update { list ->
            val updated = list.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
            historyRepository.saveCustomPids(updated)
            updated
        }
    }

    fun toggleCustomPidPinned(id: String) {
        _customPids.update { list ->
            val updated = list.map { if (it.id == id) it.copy(pinnedToDashboard = !it.pinnedToDashboard) else it }
            historyRepository.saveCustomPids(updated)
            updated
        }
    }

    fun addOrUpdateCustomPid(definition: CustomPidDefinition) {
        _customPids.update { list ->
            val existingIdx = list.indexOfFirst { it.id == definition.id }
            val updated = if (existingIdx >= 0) {
                list.toMutableList().apply { set(existingIdx, definition) }
            } else {
                list + definition
            }
            historyRepository.saveCustomPids(updated)
            updated
        }
    }

    fun deleteCustomPid(id: String) {
        _customPids.update { list ->
            val updated = list.filterNot { it.id == id }
            historyRepository.saveCustomPids(updated)
            updated
        }
    }

    fun importTorqueCsv(csvContent: String, tag: String = "Imported Torque CSV"): Int {
        val parsed = TorqueCsvParser.parseCsv(csvContent, defaultTag = tag)
        if (parsed.isEmpty()) return 0
        _customPids.update { current ->
            val byId = current.associateBy { it.id }.toMutableMap()
            parsed.forEach { byId[it.id] = it }
            val merged = byId.values.toList()
            historyRepository.saveCustomPids(merged)
            merged
        }
        return parsed.size
    }

    fun markServiceDone(id: String) {
        val now = System.currentTimeMillis()
        _serviceReminders.update { list ->
            val updated = list.map {
                if (it.id == id) it.copy(lastServicedMillis = now) else it
            }
            historyRepository.saveServiceReminders(updated)
            updated
        }
    }

    fun addServiceReminder(
        title: String,
        category: ServiceCategory,
        intervalDays: Int,
        notes: String
    ) {
        val item = ServiceReminderItem(
            id = "svc_${System.currentTimeMillis()}",
            title = title.trim(),
            category = category,
            intervalDays = intervalDays.coerceIn(7, 3650),
            lastServicedMillis = System.currentTimeMillis(),
            notes = notes.trim()
        )
        _serviceReminders.update { list ->
            val updated = list + item
            historyRepository.saveServiceReminders(updated)
            updated
        }
    }

    fun deleteServiceReminder(id: String) {
        _serviceReminders.update { list ->
            val updated = list.filterNot { it.id == id }
            historyRepository.saveServiceReminders(updated)
            updated
        }
    }

    suspend fun runGuidedServiceRoutine(client: Elm327Client?, routine: GuidedServiceRoutine) {
        if (client == null) {
            _routineLogMessage.value = "Connect to ECU or Demo Mode first."
            return
        }
        val (ok, log) = client.executeServiceRoutine(routine)
        _routineLogMessage.value = if (ok) {
            "${routine.title} succeeded:\n$log"
        } else {
            "${routine.title} incomplete / unsupported:\n$log"
        }
    }

    suspend fun applyCodingWithBackup(
        client: Elm327Client?,
        entry: CarCodingEntry,
        optionLabel: String,
        hexPayload: String
    ) {
        if (client == null) {
            _codingStatusMessage.value = "Connect to ECU or Demo Mode before coding."
            return
        }
        val (ok, backup) = client.writeCodingWithMandatoryBackup(entry, optionLabel, hexPayload)
        if (backup != null) {
            _codingBackups.update { current ->
                // Preserve earliest factory backup if user isn't overriding original OEM baseline
                val existing = current.firstOrNull { it.entryId == entry.id }
                val recordToKeep = existing?.copy(
                    appliedHexPayload = backup.appliedHexPayload,
                    appliedOptionLabel = backup.appliedOptionLabel,
                    timestampMillis = backup.timestampMillis
                ) ?: backup
                val updated = listOf(recordToKeep) + current.filterNot { it.entryId == entry.id }
                historyRepository.saveCodingBackups(updated)
                updated
            }
        }
        _codingStatusMessage.value = when {
            backup == null -> "Aborted safely: ECU DID pre-read failed on CAN ${entry.canTxHeader}; zero bytes written."
            ok -> "${entry.title}: Applied '$optionLabel' (backup ${backup.originalHexPayload} saved)."
            else -> "${entry.title}: Backup ${backup.originalHexPayload} saved, but ECU rejected write."
        }
    }

    suspend fun revertCoding(client: Elm327Client?, entry: CarCodingEntry) {
        if (client == null) {
            _codingStatusMessage.value = "Connect to ECU or Demo Mode to revert coding."
            return
        }
        val backup = _codingBackups.value.firstOrNull { it.entryId == entry.id }
        if (backup == null) {
            _codingStatusMessage.value = "No saved backup found for ${entry.title}."
            return
        }
        val ok = client.revertCodingBackup(entry, backup)
        if (ok) {
            _codingBackups.update { current ->
                val updated = current.filterNot { it.entryId == entry.id }
                historyRepository.saveCodingBackups(updated)
                updated
            }
            _codingStatusMessage.value = "Reverted ${entry.title} back to factory backup (${backup.originalHexPayload})."
        } else {
            _codingStatusMessage.value = "Failed to revert ${entry.title}; factory backup kept (${backup.originalHexPayload})."
        }
    }

    fun dismissRoutineMessage() {
        _routineLogMessage.value = null
    }

    fun dismissCodingMessage() {
        _codingStatusMessage.value = null
    }
}
