package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.AuditVerdict
import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.DtcScanResult
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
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
}
