package com.obdpulse.app.model

data class VehicleTelemetry(
    val rpm: Double? = null,
    val speedKmh: Double? = null,
    val coolantTempC: Double? = null,
    val intakeAirTempC: Double? = null,
    val oilTempC: Double? = null,
    val engineLoadPct: Double? = null,
    val throttlePct: Double? = null,
    val mapKpa: Double? = null,
    val mafGramsPerSec: Double? = null,
    val fuelLevelPct: Double? = null,
    val shortTermFuelTrimPct: Double? = null,
    val longTermFuelTrimPct: Double? = null,
    val timingAdvanceDeg: Double? = null,
    val batteryVoltage: Double? = null,
    // EV / Hybrid High-Voltage Battery & Motor telemetry
    val hvSocPct: Double? = null,
    val hvSohPct: Double? = null,
    val hvVoltage: Double? = null,
    val hvCurrentAmps: Double? = null,
    val hvPowerKw: Double? = null,
    val hvBatteryMinTempC: Double? = null,
    val hvBatteryMaxTempC: Double? = null,
    val hvCellDeltaMv: Double? = null,
    val motorTempC: Double? = null,
    val inverterTempC: Double? = null,
    val isCharging: Boolean = false,
    val chargingPowerKw: Double? = null,
    val estimatedRangeKm: Double? = null,
    val detectedVehicleType: ResolvedVehicleType = ResolvedVehicleType.ICE,
    // Diagnostics & Metadata
    val milOn: Boolean = false,
    val ecuDtcCount: Int = 0,
    val vin: String? = null,
    val protocolName: String = "Auto",
    val supportedPidCount: Int = 0,
    val lastUpdatedMillis: Long = 0L
) {
    val activeRegenKw: Double?
        get() = hvPowerKw?.let { kw ->
            if (!isCharging && kw < -0.3) -kw else 0.0
        }
}

data class TelemetrySample(
    val timestampMillis: Long,
    val rpm: Float?,
    val speedKmh: Float?,
    val coolantTempC: Float?,
    val batteryVoltage: Float?,
    val engineLoadPct: Float?,
    val mafGramsPerSec: Float?,
    val hvSocPct: Float? = null,
    val hvPowerKw: Float? = null,
    val hvBatteryMaxTempC: Float? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeMeters: Double? = null
)

enum class ChartMetric(
    val label: String,
    val applicability: RuleApplicability
) {
    RPM("Engine RPM", RuleApplicability.ICE_OR_HYBRID),
    SPEED("Vehicle Speed", RuleApplicability.ALL),
    HV_SOC("HV Battery %", RuleApplicability.EV_OR_HYBRID),
    HV_POWER("Power kW", RuleApplicability.EV_OR_HYBRID),
    HV_TEMP("Pack Temp", RuleApplicability.EV_OR_HYBRID),
    COOLANT("Coolant Temp", RuleApplicability.ICE_OR_HYBRID),
    BATTERY("12V Battery", RuleApplicability.ALL),
    LOAD("Engine Load %", RuleApplicability.ICE_OR_HYBRID),
    MAF("Mass Air Flow", RuleApplicability.ICE_OR_HYBRID);

    fun isRelevantFor(type: ResolvedVehicleType): Boolean = when (applicability) {
        RuleApplicability.ALL -> true
        RuleApplicability.ICE_OR_HYBRID -> type == ResolvedVehicleType.ICE || type == ResolvedVehicleType.HYBRID
        RuleApplicability.EV_OR_HYBRID -> type == ResolvedVehicleType.EV || type == ResolvedVehicleType.HYBRID
    }
}
