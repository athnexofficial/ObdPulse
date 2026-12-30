package com.obdpulse.app.obd.transport

import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.protocol.Elm327Client
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedObdTransportTest {

    @Test
    fun `simulator initializes, polls telemetry, injects DTC, and clears DTCs`() = runTest {
        val transport = SimulatedObdTransport()
        transport.connect()
        assertTrue(transport.isConnected())

        val client = Elm327Client(transport)
        val init = client.initialize(ObdProtocolOption.AUTO)
        assertEquals("1HGCM82633A004352", init.vin)
        assertTrue(init.supportedPids.isNotEmpty())

        val normalTelemetry = client.pollTelemetry(VehicleTelemetry())
        assertNotNull(normalTelemetry.rpm)
        assertNotNull(normalTelemetry.coolantTempC)
        assertNotNull(normalTelemetry.batteryVoltage)
        assertFalse(normalTelemetry.milOn)

        // Inject fault and overheat
        transport.toggleCoolantOverheat()
        transport.injectCheckEngineCode("P0300")

        val faultTelemetry = client.pollTelemetry(normalTelemetry)
        assertTrue(faultTelemetry.coolantTempC!! > 108.0)
        assertTrue(faultTelemetry.milOn)

        val scan = client.scanAllDtcs()
        assertTrue(scan.storedCodes.any { it.code == "P0300" })

        val cleared = client.clearDtcs()
        assertTrue(cleared)

        val afterClear = client.scanAllDtcs()
        assertEquals(0, afterClear.totalCount)
        assertFalse(afterClear.milOn)

        transport.disconnect()
        assertFalse(transport.isConnected())
    }
}
