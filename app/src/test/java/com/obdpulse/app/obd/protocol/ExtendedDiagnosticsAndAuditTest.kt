package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.BuyerCheckState
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.UsedCarAuditDraft
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.transport.ObdTransport
import com.obdpulse.app.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtendedDiagnosticsAndAuditTest {

    @Test
    fun `deep scan populates Freeze Frame, Readiness, Mode 06, Multi-ECU, and catches post-clear reset tamper`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.ICE)
        transport.connect()
        val client = Elm327Client(transport)
        client.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO,
            evProfile = EvUdsProfile.AUTO_GENERIC_EV,
            customEvConfig = CustomEvCanConfig()
        )
        val telemetry = client.pollTelemetry(VehicleTelemetry(vin = "1HGCM82633A004352"))
        val cleanDtcs = client.scanAllDtcs()

        val extClean = client.scanExtendedDiagnostics(
            dtcSummary = cleanDtcs,
            telemetry = telemetry,
            vehicleType = ResolvedVehicleType.ICE,
            unitSystem = UnitSystem.METRIC
        )

        assertTrue(extClean.freezeFrame?.hasData == true)
        assertEquals("P0171", extClean.freezeFrame?.dtcCode)
        assertTrue(extClean.readinessMonitors.isNotEmpty())
        assertTrue(extClean.readinessMonitors.all { it.isComplete })
        assertTrue(extClean.mode06Results.isNotEmpty())
        assertTrue(extClean.mode06Results.all { it.passed })
        assertTrue(extClean.ecuModules.count { it.responded } >= 6)
        assertEquals(AuditVerdict.PASS, extClean.prePurchaseAudit?.verdict)
        assertFalse(extClean.prePurchaseAudit?.recentResetSuspected ?: true)

        // Simulate seller clearing DTCs with Mode 04 right before test drive
        assertTrue(client.clearDtcs())
        val afterClear = client.scanExtendedDiagnostics(
            dtcSummary = DtcScanResult(),
            telemetry = telemetry,
            vehicleType = ResolvedVehicleType.ICE,
            unitSystem = UnitSystem.METRIC
        )
        assertTrue(afterClear.prePurchaseAudit?.recentResetSuspected == true)
        assertEquals(AuditVerdict.CAUTION, afterClear.prePurchaseAudit?.verdict)
        assertEquals(0.0, afterClear.prePurchaseAudit?.distanceSinceClearKm ?: -1.0, 0.1)
    }

    @Test
    fun `car coding enforces pre-write backup, writes new value, and reverts cleanly`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.ICE)
        transport.connect()
        val client = Elm327Client(transport)
        val entry = BuiltInCommunityPacks.carCodingEntries.first() // Auto-Lock 22 09 01

        val (writeOk, backup) = client.writeCodingWithMandatoryBackup(
            entry = entry,
            optionLabel = "Disabled (Manual Only)",
            newHexPayload = "00"
        )
        assertTrue(writeOk)
        assertNotNull(backup)
        assertEquals("01", backup!!.originalHexPayload)
        assertEquals("00", backup.appliedHexPayload)

        // Verify read-back now reports 00
        client.sendRawCommand("ATSH ${entry.canTxHeader}")
        val afterWriteHex = ExtendedObdParsers.extractUdsReadDidHex(
            client.sendRawCommand(entry.readCommand),
            entry.readCommand
        )
        client.sendRawCommand("ATSH 7DF")
        assertEquals("00", afterWriteHex)

        // Revert to OEM factory backup
        assertTrue(client.revertCodingBackup(entry, backup))

        client.sendRawCommand("ATSH ${entry.canTxHeader}")
        val revertedHex = ExtendedObdParsers.extractUdsReadDidHex(
            client.sendRawCommand(entry.readCommand),
            entry.readCommand
        )
        client.sendRawCommand("ATSH 7DF")
        assertEquals("01", revertedHex)
    }

    @Test
    fun `executes guided UDS service routine cleanly`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.EV)
        transport.connect()
        val client = Elm327Client(transport)
        val epbRoutine = BuiltInCommunityPacks.guidedServiceRoutines.first()

        val (ok, log) = client.executeServiceRoutine(epbRoutine)
        assertTrue(ok)
        assertTrue(log.contains("71 01"))
    }

    @Test
    fun `parses 01A6 ECU odometer, UDS 1902 DTCs, 22F190 VIN, ISO3779 year, and Hyundai 220105 SoH`() {
        val odoKm = ExtendedObdParsers.parseOdometer01A6Km("41 A6 00 04 B2 C0")
        assertNotNull(odoKm)
        assertEquals(30790.4, odoKm!!, 0.1)

        val udsDtcs = ExtendedObdParsers.parseUds1902Dtcs("59 02 FF 40 35 13 2F")
        assertEquals(listOf("C0035"), udsDtcs)

        val udsVin = ExtendedObdParsers.parseUdsF190Vin(
            "62 F1 90 31 48 47 43 4D 38 32 36 33 33 41 30 30 34 33 35 32"
        )
        assertEquals("1HGCM82633A004352", udsVin)

        assertEquals(2022, ExtendedObdParsers.decodeIso3779VinYear("5YJ3E1EA1NF098765"))

        val bms0105Payload = "62 01 05 " + List(24) { "00" }.joinToString(" ") + " 03 C6 00 00"
        val sohPct = EvUdsResponseParser.parseHyundaiKiaBms0105Soh(bms0105Payload)
        assertNotNull(sohPct)
        assertEquals(96.6, sohPct!!, 0.1)
    }

    @Test
    fun `used-car buyer audit detects cluster odometer rollback and checks both EV HV and 12V batteries`() = runTest {
        // 1. ICE car with cluster odometer rolled back far below ECU 01 A6 (30,790.4 km)
        val iceTransport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.ICE)
        iceTransport.connect()
        val iceClient = Elm327Client(iceTransport)
        iceClient.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO,
            evProfile = EvUdsProfile.AUTO_GENERIC_EV,
            customEvConfig = CustomEvCanConfig()
        )
        val iceTelemetry = iceClient.pollTelemetry(VehicleTelemetry(vin = "1HGCM82633A004352"))
        val buyerDraft = UsedCarAuditDraft(
            vehicleLabel = "2020 Maruti Swift VXi",
            askingPriceOrNotes = "Rs 5.2L",
            clusterOdometerInput = "12000",
            checklist = UsedCarAuditDraft.defaultChecklist().map { item ->
                if (item.id == "body_flood") item.copy(state = BuyerCheckState.ISSUE_FOUND) else item
            }
        )
        val iceExt = iceClient.scanExtendedDiagnostics(
            dtcSummary = DtcScanResult(),
            telemetry = iceTelemetry,
            vehicleType = ResolvedVehicleType.ICE,
            unitSystem = UnitSystem.METRIC,
            buyerDraft = buyerDraft
        )
        val iceAudit = iceExt.prePurchaseAudit
        assertNotNull(iceAudit)
        assertTrue(iceAudit!!.odometerMismatchSuspected)
        assertEquals(AuditVerdict.FAIL, iceAudit.verdict)
        assertEquals("2020 Maruti Swift VXi", iceAudit.vehicleLabel)
        assertEquals(12000.0, iceAudit.clusterOdometerKm ?: 0.0, 0.1)

        // 2. EV car validates both Main HV Traction Battery and Other 12V Auxiliary Battery
        val evTransport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.EV)
        evTransport.connect()
        val evClient = Elm327Client(evTransport)
        evClient.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO,
            evProfile = EvUdsProfile.HYUNDAI_KIA_EV,
            customEvConfig = CustomEvCanConfig()
        )
        val evTelemetry = evClient.pollTelemetry(VehicleTelemetry(vin = "5YJ3E1EA1NF098765"))
        val evExt = evClient.scanExtendedDiagnostics(
            dtcSummary = DtcScanResult(),
            telemetry = evTelemetry,
            vehicleType = ResolvedVehicleType.EV,
            unitSystem = UnitSystem.METRIC
        )
        val evAudit = evExt.prePurchaseAudit
        assertNotNull(evAudit)
        assertNotNull(evAudit!!.evSohPct)
        assertNotNull(evAudit.voltage12V)
        assertTrue(evAudit.checks.any { it.title.contains("Main HV", ignoreCase = true) })
        assertTrue(evAudit.checks.any { it.title.contains("12V", ignoreCase = true) })
    }

    @Test
    fun `Indian BS3 KWP 5-Baud fallback selects ATSP4 when ATSP0 auto-detect fails`() = runTest {
        val sent = mutableListOf<String>()
        var currentProtocol = "ATSP0"
        val fakeKwpTransport = object : ObdTransport {
            override val adapterType = AdapterType.BLUETOOTH_CLASSIC
            override val deviceLabel = "ELM327 BS3 K-Line Test"
            private var open = true
            override suspend fun connect() { open = true }
            override suspend fun disconnect() { open = false }
            override fun isConnected() = open
            override suspend fun sendCommand(command: String, timeoutMs: Long): String {
                val cmd = command.trim().uppercase()
                sent += cmd
                if (cmd.startsWith("ATSP")) {
                    currentProtocol = cmd
                    return "OK"
                }
                if (cmd.startsWith("AT")) return "OK"
                if (cmd == "0100") {
                    return if (currentProtocol == "ATSP4") "41 00 BE 3E B8 11" else "UNABLE TO CONNECT"
                }
                return "NO DATA"
            }
        }
        val client = Elm327Client(fakeKwpTransport)
        val result = client.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO,
            evProfile = EvUdsProfile.AUTO_GENERIC_EV,
            customEvConfig = CustomEvCanConfig()
        )
        assertTrue(result.supportedPids.isNotEmpty())
        assertTrue(sent.contains("ATAT1"))
        assertTrue(sent.contains("ATSP4"))
    }
}
