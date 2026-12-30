package com.obdpulse.app.model

enum class VehiclePowertrainMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO(
        label = "Auto Detect",
        shortLabel = "AUTO",
        description = "Detects ICE, Hybrid, or EV capabilities automatically from ECU PIDs"
    ),
    ICE(
        label = "Petrol / Diesel (ICE)",
        shortLabel = "ICE",
        description = "Combustion gauges: RPM, Coolant, Oil, MAF, Fuel Trims & Fuel Economy"
    ),
    HYBRID(
        label = "Hybrid (HEV / PHEV)",
        shortLabel = "HYBRID",
        description = "Dual view: Combustion Engine + HV Battery SoC, kW Power & Regen"
    ),
    EV(
        label = "Electric Vehicle (EV)",
        shortLabel = "EV",
        description = "EV Cockpit: HV SoC %, kW Power/Regen, Cell Temp/Delta, SoH & 12V Aux"
    )
}

enum class ResolvedVehicleType(val label: String, val badge: String) {
    ICE("Petrol / Diesel (ICE)", "ICE"),
    HYBRID("Hybrid (HEV / PHEV)", "HYBRID"),
    EV("Electric Vehicle (EV)", "EV")
}

enum class EvUdsProfile(
    val title: String,
    val description: String,
    val canTxHeader: String,
    val canRxFilter: String,
    val bmsPollCommand: String
) {
    AUTO_GENERIC_EV(
        title = "Auto / Generic EV UDS",
        description = "Probes standard OBD-II + UDS Mode 22 EV BMS channels and Simulator",
        canTxHeader = "7E4",
        canRxFilter = "7EC",
        bmsPollCommand = "220101"
    ),
    HYUNDAI_KIA_EV(
        title = "Hyundai / Kia EV (e-GMP / Kona / Niro)",
        description = "CAN 7E4 -> 7EC BMS extended Mode 22 PIDs (SoC, Pack V/A, Cell Temps)",
        canTxHeader = "7E4",
        canRxFilter = "7EC",
        bmsPollCommand = "220101"
    ),
    MG_ZS_WINDSOR_EV(
        title = "MG ZS EV / Windsor EV",
        description = "SAIC BMS header 781 -> 789 Mode 22 battery pack telemetry",
        canTxHeader = "781",
        canRxFilter = "789",
        bmsPollCommand = "22B046"
    ),
    TATA_MAHINDRA_CUSTOM(
        title = "Tata / Mahindra / Custom UDS",
        description = "Configurable CAN TX/RX header and UDS Mode 22 command",
        canTxHeader = "7E4",
        canRxFilter = "7EC",
        bmsPollCommand = "220101"
    ),
    NISSAN_LEAF_EV(
        title = "Nissan Leaf (LBC)",
        description = "Lithium Battery Controller header 79B -> 7BB",
        canTxHeader = "79B",
        canRxFilter = "7BB",
        bmsPollCommand = "2101"
    )
}

data class CustomEvCanConfig(
    val txHeader: String = "7E4",
    val rxFilter: String = "7EC",
    val pollCommand: String = "220101"
)

data class VehicleGarageProfile(
    val id: String,
    val displayName: String,
    val vin: String? = null,
    val adapterType: AdapterType,
    val deviceAddress: String? = null,
    val deviceLabel: String,
    val powertrainMode: VehiclePowertrainMode = VehiclePowertrainMode.AUTO,
    val evUdsProfile: EvUdsProfile = EvUdsProfile.AUTO_GENERIC_EV,
    val customEvCanConfig: CustomEvCanConfig = CustomEvCanConfig(),
    val autoReconnect: Boolean = false,
    val bestZeroToTargetSec: Double? = null,
    val lastConnectedMillis: Long = System.currentTimeMillis()
)

enum class ZeroToTargetState(val label: String) {
    IDLE("Stop car (0 km/h) to arm"),
    ARMED("ARMED — Launch when ready"),
    RUNNING("TIMING..."),
    COMPLETED("RUN COMPLETE")
}

data class PredictiveInsight(
    val id: String,
    val title: String,
    val detail: String,
    val severity: AlertSeverity,
    val metricBadge: String
)

data class DriveMetricsState(
    val healthScore: Int = 100,
    val ecoScore: Int = 100,
    val instantEfficiencyLabel: String = "--",
    val tripAvgEfficiencyLabel: String = "--",
    val sprintState: ZeroToTargetState = ZeroToTargetState.IDLE,
    val currentSprintSec: Double? = null,
    val bestSprintSec: Double? = null,
    val predictiveInsights: List<PredictiveInsight> = emptyList()
)

data class IncidentBlackboxRecord(
    val id: String,
    val timestampMillis: Long,
    val triggerTitle: String,
    val severity: AlertSeverity,
    val vehicleLabel: String,
    val vehicleType: ResolvedVehicleType,
    val speedKmh: Double? = null,
    val rpm: Double? = null,
    val coolantTempC: Double? = null,
    val hvSocPct: Double? = null,
    val hvPowerKw: Double? = null,
    val battery12v: Double? = null,
    val samples: List<TelemetrySample> = emptyList()
)
