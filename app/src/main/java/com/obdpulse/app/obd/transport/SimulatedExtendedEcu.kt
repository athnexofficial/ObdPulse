package com.obdpulse.app.obd.transport

import com.obdpulse.app.model.ResolvedVehicleType
import java.util.WeakHashMap

/**
 * Stateful simulation handler for v1.4.0 extended OBD-II / Multi-ECU / UDS capabilities
 * inside Demo Mode: Mode $02 Freeze Frame, I/M Readiness & Distance Since Clear, Mode $06 tests,
 * Multi-ECU AT-header routing (ECM/TCM/ABS/SRS/BCM/EPS), and UDS 22/2E Coding Vault read/write/revert.
 */
internal class SimulatedExtendedEcu {
    private var currentTxHeader: String = "7DF"
    private var recentlyCleared: Boolean = false
    private val udsDidStore = mutableMapOf(
        "0901" to "01", // Auto-lock doors at 15 km/h (00=Off, 01=On)
        "0902" to "00", // Needle sweep / gauge staging
        "0903" to "01", // Seatbelt reminder chime
        "0904" to "05", // Comfort turn signal blinks (3 / 5)
        "0905" to "01"  // EV low-speed AVAS chime level
    )

    fun handleCommand(
        cmd: String,
        vehicleType: ResolvedVehicleType
    ): String? {
        // Track CAN TX header and RX filter changes
        if (cmd.startsWith("ATSH")) {
            currentTxHeader = cmd.removePrefix("ATSH").trim().ifBlank { "7DF" }
            return "OK"
        }
        if (cmd.startsWith("ATCRA") || cmd == "ATAR") {
            if (cmd == "ATAR") currentTxHeader = "7DF"
            return "OK"
        }

        // Track DTC clears so Used-Car Pre-Purchase Audit detects a suspicious recent reset!
        if (cmd == "04") {
            recentlyCleared = true
            return null // Let main simulator complete 04 clear response too
        }

        // Route non-default CAN headers (Multi-ECU scanner, Service routines, Coding Vault)
        if (currentTxHeader != "7DF" && currentTxHeader != "7E0") {
            return handleAddressedEcuCommand(cmd, vehicleType)
        }

        // Mode $01 Extended Inspection & Readiness PIDs
        when (cmd) {
            "0101" -> return when {
                recentlyCleared -> "41 01 00 07 FF 00" // 0 DTCs, MIL OFF, Spark ignition, supported but all incomplete
                vehicleType == ResolvedVehicleType.EV -> "41 01 00 00 00 00" // Clean EV, zero emissions monitors
                else -> "41 01 00 07 E5 00" // 0 DTCs, MIL OFF, Spark supported & complete
            }
            "0121" -> return "41 21 00 00" // 0 km traveled with MIL on
            "0130" -> return if (recentlyCleared) "41 30 00" else "41 30 2D" // 45 warm-ups since clear
            "0131" -> return if (recentlyCleared) "41 31 00 00" else "41 31 09 60" // 2400 km since clear
            "0133" -> return "41 33 65" // 101 kPa Barometric pressure
            "013C" -> return "41 3C 1B 58" // 660.0 C Catalyst temp (B1S1)
            "014D" -> return "41 4D 00 00" // 0 min with MIL on
            "014E" -> return if (recentlyCleared) "41 4E 00 00" else "41 4E 03 84" // 900 min since clear
            "015A" -> return "41 5A 26" // 14.9% Relative accelerator pedal
            "01A6" -> return "41 A6 00 04 B2 C0" // 30,790.4 km ECU internal odometer (0.1 km/bit)
        }

        // Mode $02 Freeze Frame snapshot
        if (cmd.startsWith("02")) {
            if (recentlyCleared) return "NO DATA"
            return when (cmd) {
                "020200" -> "42 02 01 71" // P0171 System Too Lean (historical freeze frame)
                "020C00" -> "42 0C 21 48" // 2130 RPM
                "020D00" -> "42 0D 48"    // 72 km/h
                "020500" -> "42 05 83"    // 91 C
                "020400" -> "42 04 A4"    // 64.3% load
                "021100" -> "42 11 52"    // 32.2% throttle
                "020B00" -> "42 0B 54"    // 84 kPa MAP
                "021000" -> "42 10 0B 22" // 28.50 g/s MAF
                "020600" -> "42 06 94"    // +15.6% STFT
                "020700" -> "42 07 8E"    // +10.9% LTFT
                else -> "NO DATA"
            }
        }

        // Mode $06 On-Board Monitoring Tests (Misfire, Catalyst, O2, EVAP)
        if (cmd.startsWith("06")) {
            if (vehicleType == ResolvedVehicleType.EV) return "NO DATA"
            return when (cmd) {
                "0600" -> "46 00 E0 00 00 01"
                "0601" -> "46 01 01 0A 00 4B 00 00 01 2C" // O2 B1S1 Rich-to-Lean: 75 vs 0..300 ms
                "0621" -> "46 21 80 0A 02 76 01 F4 03 E8" // Catalyst Monitor B1: 630 vs 500..1000
                "063A" -> "46 3A 0B 0A 00 01 00 00 00 14" // EVAP 0.020" Leak Test: 1 vs 0..20
                "06A1", "06A2" -> "46 ${cmd.substring(2, 4)} 0B 0A 00 00 00 00 00 32" // Misfire counts: 0 / 50 max
                else -> "NO DATA"
            }
        }

        // Custom UDS reads if addressed on 7E0 directly
        if (cmd.startsWith("22") && cmd.length >= 6) {
            return handleUdsRead(cmd)
        }
        if (cmd.startsWith("2E") && cmd.length >= 8) {
            return handleUdsWrite(cmd)
        }
        if (cmd.startsWith("3101")) {
            return "71 01 ${cmd.substring(4)}"
        }

        return null
    }

    private fun handleAddressedEcuCommand(cmd: String, vehicleType: ResolvedVehicleType): String? {
        // Let EV BMS handler run when querying BMS headers with standard EV UDS commands
        if ((currentTxHeader == "7E4" || currentTxHeader == "7E2" || currentTxHeader == "744" || currentTxHeader == "7DF") &&
            (cmd == "2101" || cmd == "2240D0" || cmd == "224801" || cmd == "222002" || cmd == "22DD01")
        ) {
            return null
        }

        // Diagnostic session control
        if (cmd.startsWith("10")) {
            val sub = cmd.removePrefix("10").take(2).ifBlank { "01" }
            return "50 $sub 00 32 01 F4"
        }

        // Multi-ECU DTC reads (03 or UDS 19 02 0F)
        if (cmd == "03" || cmd.startsWith("1902")) {
            return when (currentTxHeader) {
                "7E1" -> "43 00" // Transmission TCM healthy
                "760" -> "43 00" // ABS / ESC healthy
                "772" -> if (vehicleType == ResolvedVehicleType.ICE) "43 00" else "43 00" // Airbag / SRS healthy
                "726" -> "43 00" // BCM Body Controller healthy
                "730" -> "43 00" // EPS Electric Power Steering healthy
                "7E4" -> "43 00" // BMS / HV Battery controller healthy
                else -> "43 00"
            }
        }

        if (cmd.startsWith("22") && cmd.length >= 6) {
            return handleUdsRead(cmd)
        }
        if (cmd.startsWith("2E") && cmd.length >= 8) {
            return handleUdsWrite(cmd)
        }
        if (cmd.startsWith("3101") && cmd.length >= 6) {
            return "71 01 ${cmd.drop(4).chunked(2).joinToString(" ")}"
        }
        if (cmd == "010C") return "41 0C 1A F8"
        return null
    }

    private fun handleUdsRead(cmd: String): String {
        val did = cmd.substring(2, 6)
        val payload = udsDidStore[did] ?: "01"
        val hi = did.substring(0, 2)
        val lo = did.substring(2, 4)
        return "62 $hi $lo ${payload.chunked(2).joinToString(" ")}"
    }

    private fun handleUdsWrite(cmd: String): String {
        val did = cmd.substring(2, 6)
        val payload = cmd.substring(6).replace(" ", "")
        if (payload.isNotEmpty()) {
            udsDidStore[did] = payload
        }
        val hi = did.substring(0, 2)
        val lo = did.substring(2, 4)
        return "6E $hi $lo"
    }

    companion object {
        private val instances = WeakHashMap<Any, SimulatedExtendedEcu>()

        @Synchronized
        fun forTransport(transport: Any): SimulatedExtendedEcu {
            return instances.getOrPut(transport) { SimulatedExtendedEcu() }
        }
    }
}
