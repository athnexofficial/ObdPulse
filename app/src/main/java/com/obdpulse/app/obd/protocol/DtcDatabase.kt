package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.DiagnosticTroubleCode
import com.obdpulse.app.model.DtcCategory
import com.obdpulse.app.model.DtcSeverity

object DtcDatabase {

    private data class DtcEntry(
        val description: String,
        val causes: String,
        val advice: String,
        val severity: DtcSeverity
    )

    private val KNOWN_CODES: Map<String, DtcEntry> = mapOf(
        // Fuel & Air Metering (P01xx)
        "P0100" to DtcEntry("Mass or Volume Air Flow (MAF) Circuit Malfunction", "Dirty or failed MAF sensor, loose connector, wiring damage", "Safe to drive short distance; expect reduced fuel economy or rough idle.", DtcSeverity.WARNING),
        "P0101" to DtcEntry("Mass Air Flow (MAF) Circuit Range/Performance", "Contaminated MAF element, intake air leak, clogged air filter", "Inspect air filter and intake boot; avoid heavy towing.", DtcSeverity.WARNING),
        "P0102" to DtcEntry("MAF Sensor Circuit Low Input", "Disconnected MAF plug, blown fuse, faulty MAF sensor", "Have inspected soon; engine may enter limp mode.", DtcSeverity.WARNING),
        "P0106" to DtcEntry("Manifold Absolute Pressure (MAP) Range/Performance", "Vacuum leak, clogged MAP port, failing MAP sensor", "Check vacuum hoses; drive gently.", DtcSeverity.WARNING),
        "P0107" to DtcEntry("MAP / Barometric Pressure Circuit Low Input", "Short to ground, defective MAP sensor", "Inspect wiring and sensor soon.", DtcSeverity.WARNING),
        "P0113" to DtcEntry("Intake Air Temperature (IAT) Sensor Circuit High", "Unplugged IAT sensor or open wiring circuit", "Safe to drive short term; cold starts may be slightly rough.", DtcSeverity.INFO),
        "P0115" to DtcEntry("Engine Coolant Temperature (ECT) Circuit Malfunction", "Faulty ECT sensor, corroded plug, damaged harness", "Monitor coolant gauge closely; service promptly.", DtcSeverity.WARNING),
        "P0117" to DtcEntry("Engine Coolant Temperature Circuit Low Input", "Shorted ECT sensor or wiring", "Verify real engine temperature and inspect sensor.", DtcSeverity.WARNING),
        "P0118" to DtcEntry("Engine Coolant Temperature Circuit High Input", "Open ECT circuit or unplugged coolant sensor", "Cooling fans may stay on; service soon.", DtcSeverity.WARNING),
        "P0121" to DtcEntry("Throttle Position Sensor (TPS) Range/Performance", "Worn TPS track, throttle body carbon buildup", "Watch for sluggish throttle response.", DtcSeverity.WARNING),
        "P0125" to DtcEntry("Insufficient Coolant Temp for Closed Loop Fuel Control", "Stuck-open thermostat, low coolant level, bad ECT sensor", "Check coolant level; replace thermostat soon.", DtcSeverity.WARNING),
        "P0128" to DtcEntry("Coolant Thermostat Below Regulating Temperature", "Thermostat stuck open or faulty coolant temp sensor", "Safe to drive short distance; heater and MPG may suffer.", DtcSeverity.INFO),
        "P0130" to DtcEntry("O2 Sensor Circuit Malfunction (Bank 1 Sensor 1)", "Aging upstream oxygen sensor, exhaust leak, wiring damage", "Fuel economy may drop; schedule service.", DtcSeverity.WARNING),
        "P0133" to DtcEntry("O2 Sensor Circuit Slow Response (Bank 1 Sensor 1)", "Contaminated O2 sensor or small exhaust leak", "Safe to drive short term; replace O2 sensor soon.", DtcSeverity.INFO),
        "P0135" to DtcEntry("O2 Sensor Heater Circuit Malfunction (Bank 1 Sensor 1)", "Burned-out O2 heater element or blown heater fuse", "Safe to drive; emissions will be higher until warm.", DtcSeverity.INFO),
        "P0141" to DtcEntry("O2 Sensor Heater Circuit (Bank 1 Sensor 2)", "Faulty downstream O2 heater or fuse", "Safe to drive; schedule repair before emissions test.", DtcSeverity.INFO),
        "P0171" to DtcEntry("System Too Lean (Bank 1)", "Vacuum leak, weak fuel pump, dirty MAF, clogged injectors", "Avoid high-load driving; diagnose lean air/fuel mixture promptly.", DtcSeverity.WARNING),
        "P0172" to DtcEntry("System Too Rich (Bank 1)", "Leaking fuel injector, high fuel pressure, faulty MAF/O2", "Avoid prolonged driving to protect catalytic converter.", DtcSeverity.WARNING),
        "P0174" to DtcEntry("System Too Lean (Bank 2)", "Intake manifold gasket leak, cracked PCV hose, MAF issue", "Service soon; watch for rough idle or hesitation.", DtcSeverity.WARNING),
        "P0175" to DtcEntry("System Too Rich (Bank 2)", "Faulty injector, stuck purge valve, bad O2 sensor", "Service soon to prevent catalytic converter damage.", DtcSeverity.WARNING),
        "P0191" to DtcEntry("Fuel Rail Pressure Sensor Range/Performance", "Failing fuel pressure sensor, weak pump, clogged filter", "If engine stalls or surges, stop and inspect.", DtcSeverity.WARNING),

        // Fuel & Air Metering - Injector / Boost (P02xx)
        "P0201" to DtcEntry("Injector Circuit Malfunction - Cylinder 1", "Faulty injector coil or broken injector harness", "Expect misfire/rough running; service immediately.", DtcSeverity.CRITICAL),
        "P0217" to DtcEntry("Engine Coolant Over Temperature Condition", "Low coolant, failed water pump, blown head gasket, stuck thermostat", "PULL OVER SAFELY and shut off engine immediately to avoid severe damage!", DtcSeverity.CRITICAL),
        "P0234" to DtcEntry("Turbocharger / Supercharger Overboost Condition", "Stuck wastegate, faulty boost solenoid, boost leak", "Reduce throttle immediately; avoid boost until inspected.", DtcSeverity.CRITICAL),
        "P0299" to DtcEntry("Turbocharger / Supercharger Underboost", "Charge pipe leak, stuck-open diverter/wastegate, worn turbo", "Reduced power; inspect intake/intercooler hoses.", DtcSeverity.WARNING),

        // Ignition & Misfire (P03xx)
        "P0300" to DtcEntry("Random / Multiple Cylinder Misfire Detected", "Worn spark plugs/coils, vacuum leak, low fuel pressure, compression loss", "If Check Engine light is FLASHING, reduce speed and stop safely ASAP to protect catalytic converter.", DtcSeverity.CRITICAL),
        "P0301" to DtcEntry("Cylinder 1 Misfire Detected", "Bad spark plug, ignition coil, fuel injector, or wiring on cyl 1", "Avoid heavy acceleration; replace plug/coil soon.", DtcSeverity.CRITICAL),
        "P0302" to DtcEntry("Cylinder 2 Misfire Detected", "Bad spark plug, ignition coil, fuel injector, or wiring on cyl 2", "Avoid heavy acceleration; replace plug/coil soon.", DtcSeverity.CRITICAL),
        "P0303" to DtcEntry("Cylinder 3 Misfire Detected", "Bad spark plug, ignition coil, fuel injector, or wiring on cyl 3", "Avoid heavy acceleration; replace plug/coil soon.", DtcSeverity.CRITICAL),
        "P0304" to DtcEntry("Cylinder 4 Misfire Detected", "Bad spark plug, ignition coil, fuel injector, or wiring on cyl 4", "Avoid heavy acceleration; replace plug/coil soon.", DtcSeverity.CRITICAL),
        "P0305" to DtcEntry("Cylinder 5 Misfire Detected", "Bad spark plug, ignition coil, or injector on cyl 5", "Service promptly; do not drive with flashing MIL.", DtcSeverity.CRITICAL),
        "P0306" to DtcEntry("Cylinder 6 Misfire Detected", "Bad spark plug, ignition coil, or injector on cyl 6", "Service promptly; do not drive with flashing MIL.", DtcSeverity.CRITICAL),
        "P0325" to DtcEntry("Knock Sensor 1 Circuit Malfunction", "Failed knock sensor or harness damage", "Avoid high RPM/heavy load; use recommended fuel octane.", DtcSeverity.WARNING),
        "P0335" to DtcEntry("Crankshaft Position Sensor A Circuit Malfunction", "Failing crank sensor, damaged reluctor ring, wiring fault", "Engine may stall or fail to restart — service immediately.", DtcSeverity.CRITICAL),
        "P0340" to DtcEntry("Camshaft Position Sensor A Circuit Malfunction", "Bad cam sensor, timing chain stretch, wiring open/short", "Drive cautiously to repair shop; hard starts likely.", DtcSeverity.CRITICAL),

        // Auxiliary Emissions (P04xx)
        "P0401" to DtcEntry("Exhaust Gas Recirculation (EGR) Flow Insufficient", "Carbon-clogged EGR valve/passages, faulty DPFE sensor", "Safe to drive short term; clean or replace EGR.", DtcSeverity.INFO),
        "P0420" to DtcEntry("Catalyst System Efficiency Below Threshold (Bank 1)", "Degraded catalytic converter, exhaust leak, faulty rear O2", "Safe to drive short term unless power loss occurs.", DtcSeverity.WARNING),
        "P0430" to DtcEntry("Catalyst System Efficiency Below Threshold (Bank 2)", "Degraded catalytic converter or exhaust leak on Bank 2", "Safe to drive short term; inspect exhaust and O2 sensors.", DtcSeverity.WARNING),
        "P0440" to DtcEntry("Evaporative Emission Control System Malfunction", "Loose gas cap, cracked EVAP hose, faulty purge valve", "Check and tighten fuel cap first.", DtcSeverity.INFO),
        "P0442" to DtcEntry("EVAP System Small Leak Detected", "Loose/worn gas cap seal, tiny EVAP line pinhole", "Safe to drive; tighten or replace fuel cap.", DtcSeverity.INFO),
        "P0446" to DtcEntry("EVAP Vent Control Circuit Malfunction", "Stuck vent solenoid or blocked charcoal canister vent", "Safe to drive; inspect vent valve.", DtcSeverity.INFO),
        "P0455" to DtcEntry("EVAP System Large Leak Detected", "Missing/loose gas cap or disconnected EVAP hose", "Check fuel cap tightly clicks shut.", DtcSeverity.INFO),
        "P0456" to DtcEntry("EVAP System Very Small Leak Detected", "Aged fuel cap seal or hairline hose crack", "Safe to drive; inspect gas cap.", DtcSeverity.INFO),

        // Vehicle Speed / Idle / Electrical (P05xx - P06xx)
        "P0500" to DtcEntry("Vehicle Speed Sensor (VSS) Malfunction", "Failed wheel/transmission speed sensor or wiring", "Speedometer/ABS may behave erratically; drive cautiously.", DtcSeverity.WARNING),
        "P0505" to DtcEntry("Idle Control System Malfunction", "Dirty throttle body, faulty IAC valve, vacuum leak", "Watch for stalling at stops.", DtcSeverity.WARNING),
        "P0507" to DtcEntry("Idle Control System RPM Higher Than Expected", "Vacuum leak or dirty electronic throttle body", "Safe to drive carefully; expect high idle.", DtcSeverity.INFO),
        "P0524" to DtcEntry("Engine Oil Pressure Too Low", "Low oil level, worn oil pump, clogged pickup, bad sender", "STOP ENGINE IMMEDIATELY and check oil level!", DtcSeverity.CRITICAL),
        "P0562" to DtcEntry("System Voltage Low", "Weak battery, failing alternator, loose battery terminals", "Electrical systems may shut down; test battery/alternator ASAP.", DtcSeverity.CRITICAL),
        "P0563" to DtcEntry("System Voltage High", "Faulty alternator voltage regulator", "High voltage can damage ECUs; inspect charging system ASAP.", DtcSeverity.CRITICAL),
        "P0606" to DtcEntry("ECM / PCM Processor Fault", "Internal engine computer fault or low voltage glitch", "Have ECU power/grounds and module checked immediately.", DtcSeverity.CRITICAL),

        // Transmission (P07xx)
        "P0700" to DtcEntry("Transmission Control System Malfunction (MIL Request)", "Transmission fault stored in TCM", "Transmission may enter limp mode; scan TCM promptly.", DtcSeverity.WARNING),
        "P0715" to DtcEntry("Input/Turbine Speed Sensor Circuit Malfunction", "Failed transmission input speed sensor or fluid contamination", "Harsh shifting possible; service soon.", DtcSeverity.WARNING),
        "P0730" to DtcEntry("Incorrect Gear Ratio", "Low ATF level, worn clutch packs, failing shift solenoid", "Check transmission fluid; avoid highway stress.", DtcSeverity.CRITICAL),
        "P0741" to DtcEntry("Torque Converter Clutch Circuit Performance/Stuck Off", "Faulty TCC solenoid, low ATF, internal valve body wear", "Watch transmission temps; service soon.", DtcSeverity.WARNING),
        "P0750" to DtcEntry("Shift Solenoid A Malfunction", "Failed shift solenoid, wiring fault, dirty ATF", "Expect limited gears / limp mode; service promptly.", DtcSeverity.WARNING),

        // Manufacturer / Newer P2xxx
        "P2004" to DtcEntry("Intake Manifold Runner Control Stuck Open", "Carbon buildup or broken actuator linkage", "Safe to drive short term; service when convenient.", DtcSeverity.INFO),
        "P2096" to DtcEntry("Post Catalyst Fuel Trim System Too Lean (Bank 1)", "Exhaust leak near O2 sensor or failing rear O2 sensor", "Inspect exhaust gaskets and O2 sensors.", DtcSeverity.WARNING),
        "P2135" to DtcEntry("Throttle/Pedal Position Sensor Voltage Correlation", "Failing electronic throttle body or pedal sensor", "Vehicle may limit power (reduced engine power mode).", DtcSeverity.CRITICAL),
        "P2187" to DtcEntry("System Too Lean at Idle (Bank 1)", "PCV valve leak, intake vacuum leak, purge valve stuck open", "Service soon; check for hissing vacuum leaks.", DtcSeverity.WARNING),
        "P2195" to DtcEntry("O2 Sensor Signal Biased/Stuck Lean (Bank 1 Sensor 1)", "Exhaust/vacuum leak or failing O2 sensor", "Diagnose lean running condition promptly.", DtcSeverity.WARNING),
        "P2270" to DtcEntry("O2 Sensor Signal Biased/Stuck Rich/Lean (Bank 1 Sensor 2)", "Faulty downstream O2 sensor or exhaust leak", "Safe to drive short term.", DtcSeverity.INFO),

        // Chassis / Body / Network (C/B/U)
        "C0035" to DtcEntry("Left Front Wheel Speed Sensor Circuit", "Damaged ABS wheel sensor, debris on tone ring, wiring break", "ABS/Traction Control may be disabled; brake with caution.", DtcSeverity.WARNING),
        "C0040" to DtcEntry("Right Front Wheel Speed Sensor Circuit", "Damaged ABS wheel sensor or wiring", "ABS/Traction Control may be disabled; brake with caution.", DtcSeverity.WARNING),
        "B0100" to DtcEntry("Driver Airbag / Restraint Sensor Circuit Fault", "Clockspring, airbag connector, or crash sensor issue", "Airbag system may not deploy; service safety system ASAP.", DtcSeverity.CRITICAL),
        "U0100" to DtcEntry("Lost Communication With ECM/PCM 'A'", "CAN bus wiring open/short, blown ECU fuse, low battery voltage", "Check battery voltage and CAN wiring; drive with caution.", DtcSeverity.CRITICAL),
        "U0101" to DtcEntry("Lost Communication With TCM", "CAN bus fault or TCM power/ground issue", "Transmission shifting may be affected; service promptly.", DtcSeverity.CRITICAL),
        "U0121" to DtcEntry("Lost Communication With Anti-Lock Brake System (ABS)", "ABS module power/ground or CAN bus issue", "ABS/Stability control likely offline; drive carefully.", DtcSeverity.WARNING),
        "U0140" to DtcEntry("Lost Communication With Body Control Module (BCM)", "BCM fuse/power or CAN network glitch", "Accessory or lighting glitches may occur.", DtcSeverity.WARNING),
        "U0155" to DtcEntry("Lost Communication With Instrument Panel Cluster", "Cluster CAN bus fault or loose connector", "Gauges/warnings may be unreliable; inspect ASAP.", DtcSeverity.WARNING)
    )

    fun lookup(code: String, category: DtcCategory): DiagnosticTroubleCode {
        val normalized = code.trim().uppercase()
        val exact = KNOWN_CODES[normalized]
        if (exact != null) {
            return DiagnosticTroubleCode(
                code = normalized,
                category = category,
                description = exact.description,
                possibleCauses = exact.causes,
                drivingAdvice = exact.advice,
                severity = exact.severity
            )
        }

        val subsystem = inferSubsystem(normalized)
        val isManufacturerSpecific = normalized.getOrNull(1) == '1' || normalized.getOrNull(1) == '3'
        val scopeLabel = if (isManufacturerSpecific) "Manufacturer-specific" else "Generic SAE/ISO"
        val severity = when {
            normalized.startsWith("P03") || normalized.startsWith("U01") -> DtcSeverity.CRITICAL
            normalized.startsWith("P04") || normalized.startsWith("B") -> DtcSeverity.INFO
            else -> DtcSeverity.WARNING
        }

        return DiagnosticTroubleCode(
            code = normalized,
            category = category,
            description = "$scopeLabel $subsystem Code ($normalized)",
            possibleCauses = "Sensor, actuator, wiring harness, or control module fault in $subsystem",
            drivingAdvice = if (severity == DtcSeverity.CRITICAL) {
                "Avoid heavy driving and scan/inspect vehicle promptly."
            } else {
                "Safe for short trips unless drivability issues or flashing Check Engine light occur."
            },
            severity = severity
        )
    }

    private fun inferSubsystem(code: String): String {
        if (code.length < 3) return "Vehicle Subsystem"
        return when (code[0]) {
            'P' -> when (code[2]) {
                '0', '1', '2' -> "Fuel & Air Metering"
                '3' -> "Ignition System / Misfire"
                '4' -> "Auxiliary Emission Control"
                '5' -> "Vehicle Speed & Idle Control"
                '6' -> "Computer & Output Circuit"
                '7', '8', '9' -> "Transmission / Drivetrain"
                else -> "Powertrain"
            }
            'C' -> "Chassis / Braking / Steering"
            'B' -> "Body / Cabin / Restraints"
            'U' -> "CAN / Network Communication"
            else -> "Vehicle Subsystem"
        }
    }
}
