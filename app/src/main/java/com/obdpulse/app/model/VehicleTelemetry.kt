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
    val milOn: Boolean = false,
    val ecuDtcCount: Int = 0,
    val vin: String? = null,
    val protocolName: String = "Auto",
    val supportedPidCount: Int = 0,
    val lastUpdatedMillis: Long = 0L
)

data class TelemetrySample(
    val timestampMillis: Long,
    val rpm: Float?,
    val speedKmh: Float?,
    val coolantTempC: Float?,
    val batteryVoltage: Float?,
    val engineLoadPct: Float?,
    val mafGramsPerSec: Float?
)

enum class ChartMetric(val label: String) {
    RPM("Engine RPM"),
    SPEED("Vehicle Speed"),
    COOLANT("Coolant Temp"),
    BATTERY("Battery Voltage"),
    LOAD("Engine Load %"),
    MAF("Mass Air Flow")
}
