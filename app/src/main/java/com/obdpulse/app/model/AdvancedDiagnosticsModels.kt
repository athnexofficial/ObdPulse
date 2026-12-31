package com.obdpulse.app.model

/**
 * Mode $02 Freeze Frame snapshot captured at the exact moment a fault code occurred.
 */
data class FreezeFrameSnapshot(
    val dtcCode: String? = null,
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val coolantTempC: Double? = null,
    val engineLoadPct: Double? = null,
    val throttlePct: Double? = null,
    val mapKpa: Double? = null,
    val mafGramsPerSec: Double? = null,
    val stftPct: Double? = null,
    val ltftPct: Double? = null,
    val capturedTimestampMillis: Long = System.currentTimeMillis()
) {
    val hasData: Boolean
        get() = dtcCode != null || rpm != null || coolantTempC != null || speedKmh != null || engineLoadPct != null
}

/**
 * SAE J1979 PID 01 01 Emissions / Inspection Readiness monitor item.
 */
data class ReadinessMonitorStatus(
    val name: String,
    val isSupported: Boolean,
    val isComplete: Boolean
)

/**
 * Mode $06 (or $05) ECU On-Board Monitoring self-test result (e.g. cylinder misfires, O2 sensor).
 */
data class Mode06TestResult(
    val testIdHex: String,
    val componentIdHex: String,
    val title: String,
    val measuredValue: Double,
    val minLimit: Double,
    val maxLimit: Double,
    val unit: String,
    val passed: Boolean
)

/**
 * Multi-ECU CAN module diagnostic scan entry (Engine, ABS, Airbag/SRS, Transmission, BCM, EPS).
 */
data class EcuModuleDefinition(
    val id: String,
    val name: String,
    val txHeader: String,
    val rxFilter: String,
    val dtcQueryCommand: String = "03"
)

data class EcuModuleScanResult(
    val module: EcuModuleDefinition,
    val responded: Boolean,
    val faultCodes: List<String> = emptyList(),
    val rawStatusNote: String = ""
)

enum class AuditVerdict(val label: String) {
    PASS("PASS — Looks Honest & Healthy"),
    CAUTION("CAUTION — Needs Inspection"),
    FAIL("WARNING — Faults or Recent Reset")
}

enum class AuditCheckSeverity {
    INFO,
    WARNING,
    CRITICAL
}

data class AuditCheckItem(
    val title: String,
    val statusLabel: String,
    val detail: String,
    val severity: AuditCheckSeverity
)

/**
 * Comprehensive Used-Car Pre-Purchase Health & Odometer/MIL Reset Tamper Audit.
 */
data class PrePurchaseAuditReport(
    val timestampMillis: Long = 0L,
    val vin: String? = null,
    val vehicleType: ResolvedVehicleType = ResolvedVehicleType.ICE,
    val verdict: AuditVerdict = AuditVerdict.CAUTION,
    val overallScore: Int = 100,
    val recentResetSuspected: Boolean = false,
    val distanceSinceClearKm: Double? = null,
    val warmupsSinceClear: Int? = null,
    val timeSinceClearMinutes: Int? = null,
    val distanceWithMilKm: Double? = null,
    val readinessCompleteCount: Int = 0,
    val readinessSupportedCount: Int = 0,
    val checks: List<AuditCheckItem> = emptyList(),
    val summaryNarrative: String = ""
)

data class ExtendedEcuDiagnostics(
    val freezeFrame: FreezeFrameSnapshot? = null,
    val isCompressionIgnition: Boolean = false,
    val readinessMonitors: List<ReadinessMonitorStatus> = emptyList(),
    val mode06Results: List<Mode06TestResult> = emptyList(),
    val ecuModules: List<EcuModuleScanResult> = emptyList(),
    val prePurchaseAudit: PrePurchaseAuditReport? = null,
    val isScanning: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val statusMessage: String? = null
)

enum class CustomPidCategory(val label: String) {
    ENGINE_TRANS("Engine & Trans"),
    EV_HYBRID("EV / Hybrid"),
    TORQUE_IMPORTED("Imported CSV"),
    CUSTOM("User Custom")
}

data class CustomPidDefinition(
    val id: String,
    val name: String,
    val shortName: String,
    val modeAndPid: String,
    val equation: String,
    val unit: String,
    val minValue: Double = 0.0,
    val maxValue: Double = 100.0,
    val canTxHeader: String = "",
    val canRxFilter: String = "",
    val vehicleTag: String = "Universal / SAE",
    val category: CustomPidCategory = CustomPidCategory.ENGINE_TRANS,
    val enabled: Boolean = false,
    val pinnedToDashboard: Boolean = true
)

data class CustomPidReading(
    val definition: CustomPidDefinition,
    val numericValue: Double?,
    val formattedValue: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class ServiceCategory(val label: String) {
    OIL("Engine Oil"),
    FILTERS("Air & Cabin Filters"),
    BRAKES("Brakes & Fluid"),
    COOLANT("Coolant & Thermal"),
    TRANSMISSION("Gearbox / EV Reduction"),
    BATTERY_12V("12V Aux Battery"),
    TIRES("Tires & Alignment")
}

data class ServiceReminderItem(
    val id: String,
    val title: String,
    val category: ServiceCategory,
    val intervalDays: Int,
    val lastServicedMillis: Long,
    val notes: String = ""
) {
    val nextDueMillis: Long
        get() = lastServicedMillis + (intervalDays.toLong() * 86_400_000L)

    fun daysRemaining(nowMillis: Long = System.currentTimeMillis()): Int {
        val diff = nextDueMillis - nowMillis
        return (diff / 86_400_000L).toInt()
    }
}

data class GuidedServiceRoutine(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val canTxHeader: String,
    val canRxFilter: String,
    val commandSequence: List<String>,
    val safetyChecklist: String
)

data class CarCodingEntry(
    val id: String,
    val platformTag: String,
    val title: String,
    val description: String,
    val canTxHeader: String,
    val canRxFilter: String,
    val readCommand: String,
    val writePrefix: String,
    val options: List<Pair<String, String>>,
    val safetyWarning: String
)

data class CarCodingBackupRecord(
    val entryId: String,
    val title: String,
    val platformTag: String,
    val originalHexPayload: String,
    val appliedHexPayload: String,
    val appliedOptionLabel: String,
    val timestampMillis: Long
)

data class TelemetryBridgeConfig(
    val abrpEnabled: Boolean = false,
    val abrpToken: String = "",
    val abrpCarModel: String = "",
    val webhookEnabled: Boolean = false,
    val webhookUrl: String = "http://192.168.1.100:8123/api/webhook/obdpulse",
    val intervalSeconds: Int = 5
)
