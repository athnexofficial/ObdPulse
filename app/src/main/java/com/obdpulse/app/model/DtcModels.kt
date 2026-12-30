package com.obdpulse.app.model

enum class DtcCategory(val title: String, val modeCommand: String) {
    STORED("Stored (Confirmed)", "03"),
    PENDING("Pending", "07"),
    PERMANENT("Permanent", "0A")
}

enum class DtcSeverity(val label: String) {
    INFO("Advisory"),
    WARNING("Service Soon"),
    CRITICAL("Urgent / Stop Safely")
}

data class DiagnosticTroubleCode(
    val code: String,
    val category: DtcCategory,
    val description: String,
    val possibleCauses: String,
    val drivingAdvice: String,
    val severity: DtcSeverity
)

data class DtcScanResult(
    val milOn: Boolean = false,
    val ecuReportedCount: Int = 0,
    val storedCodes: List<DiagnosticTroubleCode> = emptyList(),
    val pendingCodes: List<DiagnosticTroubleCode> = emptyList(),
    val permanentCodes: List<DiagnosticTroubleCode> = emptyList(),
    val lastScannedMillis: Long = 0L,
    val isScanning: Boolean = false,
    val statusMessage: String? = null
) {
    val totalCount: Int
        get() = storedCodes.size + pendingCodes.size + permanentCodes.size
}
