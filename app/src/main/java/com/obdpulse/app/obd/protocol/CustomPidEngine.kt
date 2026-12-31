package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.CarCodingEntry
import com.obdpulse.app.model.CustomPidCategory
import com.obdpulse.app.model.CustomPidDefinition
import com.obdpulse.app.model.EcuModuleDefinition
import com.obdpulse.app.model.GuidedServiceRoutine
import com.obdpulse.app.model.ServiceCategory
import com.obdpulse.app.model.ServiceReminderItem
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Safe recursive-descent math & Torque-compatible formula evaluator for custom/extended OBD-II PIDs.
 * Supports:
 * - Data byte variables A..H (unsigned 0..255)
 * - Operators: +, -, *, /, %, ^, &, |
 * - Functions: SIGNED(x), S8(x), S16(x), ABS(x), MIN(x,y), MAX(x,y), INT(x), ROUND(x), BIT(v,bit), BITS(v,low,len)
 * - Torque bit notation: {A:0} -> bit 0 of byte A (returns 0.0 or 1.0)
 */
object CustomPidFormulaEvaluator {

    fun evaluate(formula: String, dataBytes: List<Int>): Double? {
        if (formula.isBlank() || dataBytes.isEmpty()) return null
        return runCatching {
            val preprocessed = preprocessTorqueBitSyntax(formula.trim())
            val parser = Parser(preprocessed, dataBytes)
            val result = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd() || result.isNaN() || result.isInfinite()) null else result
        }.getOrNull()
    }

    private fun preprocessTorqueBitSyntax(raw: String): String {
        // Convert {A:3} or {B:0} into BIT(A,3)
        return raw.replace(Regex("""\{([A-Za-hH])\s*:\s*(\d+)\}""")) { match ->
            val letter = match.groupValues[1].uppercase(Locale.US)
            val bitIndex = match.groupValues[2]
            "BIT($letter,$bitIndex)"
        }
    }

    private class Parser(
        private val input: String,
        private val bytes: List<Int>
    ) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = input.getOrNull(pos)

        fun parseExpression(): Double = parseBitwiseOr()

        private fun parseBitwiseOr(): Double {
            var value = parseBitwiseAnd()
            while (true) {
                skipWhitespace()
                if (peek() == '|') {
                    pos++
                    val rhs = parseBitwiseAnd()
                    value = (value.toLong() or rhs.toLong()).toDouble()
                } else {
                    return value
                }
            }
        }

        private fun parseBitwiseAnd(): Double {
            var value = parseAddSub()
            while (true) {
                skipWhitespace()
                if (peek() == '&') {
                    pos++
                    val rhs = parseAddSub()
                    value = (value.toLong() and rhs.toLong()).toDouble()
                } else {
                    return value
                }
            }
        }

        private fun parseAddSub(): Double {
            var value = parseMulDiv()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '+' -> {
                        pos++
                        value += parseMulDiv()
                    }
                    '-' -> {
                        pos++
                        value -= parseMulDiv()
                    }
                    else -> return value
                }
            }
        }

        private fun parseMulDiv(): Double {
            var value = parsePower()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '*' -> {
                        pos++
                        value *= parsePower()
                    }
                    '/' -> {
                        pos++
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        value /= divisor
                    }
                    '%' -> {
                        pos++
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Modulo by zero")
                        value %= divisor
                    }
                    else -> return value
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipWhitespace()
            return if (peek() == '^') {
                pos++
                base.pow(parsePower())
            } else {
                base
            }
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            return when (peek()) {
                '+' -> {
                    pos++
                    parseUnary()
                }
                '-' -> {
                    pos++
                    -parseUnary()
                }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            val ch = peek() ?: throw IllegalArgumentException("Unexpected end of formula")
            if (ch == '(') {
                pos++
                val inner = parseExpression()
                skipWhitespace()
                if (peek() != ')') throw IllegalArgumentException("Missing closing parenthesis")
                pos++
                return inner
            }

            if (ch.isDigit() || ch == '.') {
                return parseNumber()
            }

            if (ch.isLetter() || ch == '_') {
                val identStart = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_')) {
                    pos++
                }
                val ident = input.substring(identStart, pos).uppercase(Locale.US)
                skipWhitespace()
                if (peek() == '(') {
                    pos++
                    val args = mutableListOf<Double>()
                    skipWhitespace()
                    if (peek() != ')') {
                        args.add(parseExpression())
                        while (true) {
                            skipWhitespace()
                            if (peek() == ',') {
                                pos++
                                args.add(parseExpression())
                            } else {
                                break
                            }
                        }
                    }
                    skipWhitespace()
                    if (peek() != ')') throw IllegalArgumentException("Missing ')' for $ident")
                    pos++
                    return evaluateFunction(ident, args)
                }

                // Byte variable A..H
                if (ident.length == 1 && ident[0] in 'A'..'H') {
                    val idx = ident[0] - 'A'
                    if (idx >= bytes.size) {
                        throw IndexOutOfBoundsException("Missing byte $ident")
                    }
                    return (bytes[idx] and 0xFF).toDouble()
                }

                // VAL keyword fallback if someone wrote A*256
                throw IllegalArgumentException("Unknown identifier: $ident")
            }

            throw IllegalArgumentException("Unexpected char: $ch")
        }

        private fun parseNumber(): Double {
            val start = pos
            if (input.startsWith("0x", start, ignoreCase = true)) {
                pos += 2
                val hexStart = pos
                while (pos < input.length && input[pos] in "0123456789abcdefABCDEF") pos++
                return input.substring(hexStart, pos).toLong(16).toDouble()
            }
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
            return input.substring(start, pos).toDouble()
        }

        private fun evaluateFunction(name: String, args: List<Double>): Double {
            return when (name) {
                "SIGNED", "S8" -> {
                    val v = args.getOrElse(0) { 0.0 }.toInt()
                    if (v > 255) {
                        val u16 = v and 0xFFFF
                        (if (u16 > 32767) u16 - 65536 else u16).toDouble()
                    } else {
                        val u8 = v and 0xFF
                        (if (u8 > 127) u8 - 256 else u8).toDouble()
                    }
                }
                "S16" -> {
                    val u16 = args.getOrElse(0) { 0.0 }.toInt() and 0xFFFF
                    (if (u16 > 32767) u16 - 65536 else u16).toDouble()
                }
                "ABS" -> abs(args.getOrElse(0) { 0.0 })
                "INT", "FLOOR" -> kotlin.math.floor(args.getOrElse(0) { 0.0 })
                "ROUND" -> args.getOrElse(0) { 0.0 }.roundToLong().toDouble()
                "MIN" -> if (args.size >= 2) min(args[0], args[1]) else args.firstOrNull() ?: 0.0
                "MAX" -> if (args.size >= 2) max(args[0], args[1]) else args.firstOrNull() ?: 0.0
                "BIT" -> {
                    val v = args.getOrElse(0) { 0.0 }.toLong()
                    val bit = args.getOrElse(1) { 0.0 }.toInt().coerceIn(0, 31)
                    if (((v ushr bit) and 1L) == 1L) 1.0 else 0.0
                }
                "BITS" -> {
                    val v = args.getOrElse(0) { 0.0 }.toLong()
                    val lowBit = args.getOrElse(1) { 0.0 }.toInt().coerceIn(0, 31)
                    val len = args.getOrElse(2) { 1.0 }.toInt().coerceIn(1, 31)
                    val mask = (1L shl len) - 1L
                    ((v ushr lowBit) and mask).toDouble()
                }
                else -> throw IllegalArgumentException("Unsupported function: $name")
            }
        }
    }
}

/**
 * Parses open-community Torque Pro (.csv) Extended PID files into OBD Pulse CustomPidDefinitions.
 * Expected columns: Name, ShortName, ModeAndPID, Equation, Min Value, Max Value, Units, Header
 */
object TorqueCsvParser {

    fun parseCsv(csvContent: String, defaultTag: String = "Imported CSV"): List<CustomPidDefinition> {
        val lines = csvContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (lines.isEmpty()) return emptyList()

        val result = mutableListOf<CustomPidDefinition>()
        lines.forEachIndexed { idx, line ->
            val cols = parseCsvRow(line)
            if (cols.size < 4) return@forEachIndexed

            val name = cols[0].trim()
            val shortName = cols.getOrNull(1)?.trim().orEmpty().ifBlank { name.take(14) }
            val modeAndPid = cols[2].trim().uppercase(Locale.US).replace(" ", "")
            val equation = cols[3].trim()

            // Skip header row
            if (idx == 0 && (name.equals("Name", ignoreCase = true) ||
                    modeAndPid.contains("MODEANDPID", ignoreCase = true))
            ) {
                return@forEachIndexed
            }

            if (name.isBlank() || modeAndPid.length < 4 || equation.isBlank()) return@forEachIndexed
            if (!modeAndPid.all { it in '0'..'9' || it in 'A'..'F' }) return@forEachIndexed

            val minVal = cols.getOrNull(4)?.trim()?.toDoubleOrNull() ?: 0.0
            val maxVal = cols.getOrNull(5)?.trim()?.toDoubleOrNull() ?: 100.0
            val unit = cols.getOrNull(6)?.trim().orEmpty()
            val header = cols.getOrNull(7)?.trim().orEmpty().uppercase(Locale.US)
                .takeIf { it.isNotBlank() && it != "AUTO" && it != "7DF" } ?: ""

            val stableId = "csv_${modeAndPid}_${name.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")}"
            result.add(
                CustomPidDefinition(
                    id = stableId,
                    name = name,
                    shortName = shortName,
                    modeAndPid = modeAndPid,
                    equation = equation,
                    unit = unit,
                    minValue = minVal,
                    maxValue = maxVal,
                    canTxHeader = header,
                    canRxFilter = "",
                    vehicleTag = defaultTag,
                    category = CustomPidCategory.TORQUE_IMPORTED,
                    enabled = true,
                    pinnedToDashboard = true
                )
            )
        }
        return result.distinctBy { it.id }
    }

    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        cells.add(current.toString())
        return cells
    }
}

/**
 * Curated open-source Extended PIDs, Multi-ECU modules, Service Reminders,
 * Guided UDS Service Routines, and Car Coding Vault entries.
 */
object BuiltInCommunityPacks {

    val defaultCustomPids: List<CustomPidDefinition> = listOf(
        CustomPidDefinition(
            id = "ext_baro_kpa",
            name = "Barometric Pressure",
            shortName = "Baro Press",
            modeAndPid = "0133",
            equation = "A",
            unit = "kPa",
            minValue = 70.0,
            maxValue = 110.0,
            vehicleTag = "Universal SAE OBD-II",
            category = CustomPidCategory.ENGINE_TRANS,
            enabled = true,
            pinnedToDashboard = true
        ),
        CustomPidDefinition(
            id = "ext_catalyst_temp",
            name = "Catalyst Temp B1S1",
            shortName = "Cat Temp",
            modeAndPid = "013C",
            equation = "((A*256)+B)/10-40",
            unit = "°C",
            minValue = 0.0,
            maxValue = 950.0,
            vehicleTag = "Universal ICE / Hybrid",
            category = CustomPidCategory.ENGINE_TRANS,
            enabled = true,
            pinnedToDashboard = true
        ),
        CustomPidDefinition(
            id = "ext_accel_pedal",
            name = "Accelerator Pedal Depth",
            shortName = "Pedal Pos",
            modeAndPid = "015A",
            equation = "A*100/255",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            vehicleTag = "Universal CAN / EV",
            category = CustomPidCategory.EV_HYBRID,
            enabled = true,
            pinnedToDashboard = true
        ),
        CustomPidDefinition(
            id = "ext_warmups_clear",
            name = "Warm-ups Since Clear",
            shortName = "Warm-ups",
            modeAndPid = "0130",
            equation = "A",
            unit = "cycles",
            minValue = 0.0,
            maxValue = 255.0,
            vehicleTag = "Tamper / Audit SAE",
            category = CustomPidCategory.ENGINE_TRANS,
            enabled = false,
            pinnedToDashboard = false
        ),
        CustomPidDefinition(
            id = "ext_ev_hv_soc",
            name = "HV Pack Displayed SoC (01 5B)",
            shortName = "HV SoC SAE",
            modeAndPid = "015B",
            equation = "A*100/255",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            vehicleTag = "EV / PHEV Standard",
            category = CustomPidCategory.EV_HYBRID,
            enabled = false,
            pinnedToDashboard = true
        ),
        CustomPidDefinition(
            id = "ext_uds_bcm_autolock",
            name = "BCM Auto-Lock Flag (DID 0901)",
            shortName = "Auto-Lock DID",
            modeAndPid = "220901",
            equation = "A",
            unit = "flag",
            minValue = 0.0,
            maxValue = 1.0,
            canTxHeader = "726",
            canRxFilter = "72E",
            vehicleTag = "Demo / UDS Body Ctrl",
            category = CustomPidCategory.CUSTOM,
            enabled = false,
            pinnedToDashboard = false
        )
    )

    val multiEcuModules: List<EcuModuleDefinition> = listOf(
        EcuModuleDefinition(
            id = "ecm",
            name = "ECM / VCU (Engine & Powertrain)",
            txHeader = "7E0",
            rxFilter = "7E8",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "tcm",
            name = "TCM (Transmission / Inverter Control)",
            txHeader = "7E1",
            rxFilter = "7E9",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "abs",
            name = "ABS / ESC (Braking & Stability)",
            txHeader = "760",
            rxFilter = "768",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "srs",
            name = "SRS (Airbags & Restraints)",
            txHeader = "772",
            rxFilter = "77A",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "bcm",
            name = "BCM (Body Control & Doors)",
            txHeader = "726",
            rxFilter = "72E",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "eps",
            name = "EPS (Electric Power Steering)",
            txHeader = "730",
            rxFilter = "738",
            dtcQueryCommand = "03"
        ),
        EcuModuleDefinition(
            id = "bms",
            name = "BMS (HV Battery Management)",
            txHeader = "7E4",
            rxFilter = "7EC",
            dtcQueryCommand = "03"
        )
    )

    fun defaultServiceReminders(nowMillis: Long = System.currentTimeMillis()): List<ServiceReminderItem> {
        val day = 86_400_000L
        return listOf(
            ServiceReminderItem(
                id = "svc_oil",
                title = "Engine Oil & Filter (ICE / Hybrid)",
                category = ServiceCategory.OIL,
                intervalDays = 180,
                lastServicedMillis = nowMillis - (140L * day),
                notes = "Replace full-synthetic oil + OEM filter every 6 months or 10,000 km."
            ),
            ServiceReminderItem(
                id = "svc_cabin_filter",
                title = "Cabin HEPA / HVAC Air Filter",
                category = ServiceCategory.FILTERS,
                intervalDays = 365,
                lastServicedMillis = nowMillis - (210L * day),
                notes = "Improves EV HVAC efficiency and defogging airflow."
            ),
            ServiceReminderItem(
                id = "svc_brake_fluid",
                title = "Brake Fluid Moisture & Pads Inspection",
                category = ServiceCategory.BRAKES,
                intervalDays = 730,
                lastServicedMillis = nowMillis - (600L * day),
                notes = "Regen saves pads, but DOT4 absorbs moisture and calipers need lubrication."
            ),
            ServiceReminderItem(
                id = "svc_12v_aux",
                title = "12V Auxiliary Battery Load Check",
                category = ServiceCategory.BATTERY_12V,
                intervalDays = 180,
                lastServicedMillis = nowMillis - (170L * day),
                notes = "EVs & Hybrids still depend on 12V to close HV contactors."
            ),
            ServiceReminderItem(
                id = "svc_tires",
                title = "Tire Rotation & Wheel Alignment",
                category = ServiceCategory.TIRES,
                intervalDays = 180,
                lastServicedMillis = nowMillis - (90L * day),
                notes = "EV instant torque wears front/drive tires faster if unrotated."
            )
        )
    }

    val guidedServiceRoutines: List<GuidedServiceRoutine> = listOf(
        GuidedServiceRoutine(
            id = "routine_epb_service",
            title = "EPB Rear Brake Pad Service Mode",
            category = "Brakes / EPB",
            description = "Retracts electronic parking brake actuators via UDS Routine Control for safe rear brake pad replacement.",
            canTxHeader = "760",
            canRxFilter = "768",
            commandSequence = listOf("10 03", "31 01 F0 01"),
            safetyChecklist = "Park on level ground, chock front wheels, disengage foot brake, and ensure 12V battery > 12.2V before running."
        ),
        GuidedServiceRoutine(
            id = "routine_12v_bms_reset",
            title = "12V Aux Battery Replacement Reset",
            category = "12V Battery / BMS",
            description = "Resets learned 12V internal resistance & age counters after installing a fresh auxiliary battery.",
            canTxHeader = "726",
            canRxFilter = "72E",
            commandSequence = listOf("10 03", "31 01 F0 02"),
            safetyChecklist = "Run ONLY immediately after physically installing a new 12V AGM/Lead-acid/LFP battery."
        ),
        GuidedServiceRoutine(
            id = "routine_oil_reset",
            title = "Oil & Inspection Interval Reset",
            category = "Maintenance Counter",
            description = "Sends UDS maintenance reset request to Instrument Cluster (IPC).",
            canTxHeader = "720",
            canRxFilter = "728",
            commandSequence = listOf("10 03", "31 01 F0 03"),
            safetyChecklist = "Ignition ON, engine OFF. Confirm oil & filter service was actually performed."
        ),
        GuidedServiceRoutine(
            id = "routine_abs_bleed",
            title = "ABS Hydraulic Valve Bleed Routine",
            category = "Brakes / ABS",
            description = "Cycles ABS solenoid valves to purge trapped air after brake fluid or caliper replacement.",
            canTxHeader = "760",
            canRxFilter = "768",
            commandSequence = listOf("10 03", "31 01 F0 04"),
            safetyChecklist = "Keep brake reservoir topped up with DOT4 fluid and have bleeder catch bottle attached."
        ),
        GuidedServiceRoutine(
            id = "routine_sas_zero",
            title = "Steering Angle Sensor (SAS) Zeroing",
            category = "Steering / EPS",
            description = "Calibrates straight-ahead steering center after wheel alignment or 12V disconnect.",
            canTxHeader = "730",
            canRxFilter = "738",
            commandSequence = listOf("10 03", "31 01 F0 05"),
            safetyChecklist = "Point front wheels dead straight on flat ground before executing calibration."
        )
    )

    val carCodingEntries: List<CarCodingEntry> = listOf(
        CarCodingEntry(
            id = "code_auto_lock",
            platformTag = "Universal UDS / Demo BCM",
            title = "Auto-Lock Doors Above 15 km/h",
            description = "Reads DID 0901, saves an automatic restore backup, then toggles speed-sensing central locking.",
            canTxHeader = "726",
            canRxFilter = "72E",
            readCommand = "22 09 01",
            writePrefix = "2E 09 01",
            options = listOf(
                "Enabled (Auto-Lock ON)" to "01",
                "Disabled (Manual Only)" to "00"
            ),
            safetyWarning = "Always keep ignition ON, engine/drive OFF. Pre-write backup is saved locally so you can revert in 1 tap."
        ),
        CarCodingEntry(
            id = "code_needle_sweep",
            platformTag = "IPC Cluster / Demo",
            title = "Cluster Welcome Sweep / Staging",
            description = "Reads DID 0902 and toggles startup gauge/welcome animation on Ignition ON.",
            canTxHeader = "720",
            canRxFilter = "728",
            readCommand = "22 09 02",
            writePrefix = "2E 09 02",
            options = listOf(
                "Enabled (Staging ON)" to "01",
                "Disabled (Standard)" to "00"
            ),
            safetyWarning = "Non-safety cluster customization. Only supported on UDS clusters responding to DID 0902."
        ),
        CarCodingEntry(
            id = "code_turn_blinks",
            platformTag = "BCM / Comfort Lighting",
            title = "One-Touch Lane Turn Signal Blinks",
            description = "Reads DID 0904 and adjusts tap-to-signal highway blink count between 3 and 5 flashes.",
            canTxHeader = "726",
            canRxFilter = "72E",
            readCommand = "22 09 04",
            writePrefix = "2E 09 04",
            options = listOf(
                "3 Blinks (Factory)" to "03",
                "5 Blinks (Highway)" to "05"
            ),
            safetyWarning = "Requires ignition ON and unlocked BCM write session on compatible vehicles."
        ),
        CarCodingEntry(
            id = "code_seatbelt_chime",
            platformTag = "IPC Cluster / Off-Road",
            title = "Seatbelt Reminder Chime",
            description = "Reads DID 0903 (keep enabled for public road safety; useful for farm/paddock use).",
            canTxHeader = "720",
            canRxFilter = "728",
            readCommand = "22 09 03",
            writePrefix = "2E 09 03",
            options = listOf(
                "Chime Active (Factory)" to "01",
                "Visual Only (Muted)" to "00"
            ),
            safetyWarning = "Warning: Always wear seatbelts on public roads. Revert to factory before inspection."
        ),
        CarCodingEntry(
            id = "code_ev_avas",
            platformTag = "EV VESS / AVAS Module",
            title = "EV Low-Speed AVAS Pedestrian Sound",
            description = "Reads DID 0905 for low-speed pedestrian alert tone configuration.",
            canTxHeader = "726",
            canRxFilter = "72E",
            readCommand = "22 09 05",
            writePrefix = "2E 09 05",
            options = listOf(
                "Active (Standard Compliant)" to "01",
                "Soft / Quiet Profile" to "00"
            ),
            safetyWarning = "Consult local EV regulations before modifying pedestrian alert acoustic settings."
        )
    )
}
