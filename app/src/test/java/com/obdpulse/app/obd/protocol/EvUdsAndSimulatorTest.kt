package com.obdpulse.app.obd.protocol

import com.obdpulse.app.model.CustomEvCanConfig
import com.obdpulse.app.model.EvRegenLevel
import com.obdpulse.app.model.EvUdsProfile
import com.obdpulse.app.model.ObdProtocolOption
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.VehiclePowertrainMode
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EvUdsAndSimulatorTest {

    @Test
    fun `parses standard PID 015B battery percentage`() {
        val soc = EvUdsResponseParser.parseStandardPid015B("41 5B CC")
        assertEquals(80.0, soc!!, 0.5)
        assertNull(EvUdsResponseParser.parseStandardPid015B("NO DATA"))
    }

    @Test
    fun `auto-detects EV simulator and decodes UDS BMS pack telemetry and EV faults`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.EV)
        transport.connect()
        val client = Elm327Client(transport)

        val init = client.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO,
            evProfile = EvUdsProfile.AUTO_GENERIC_EV,
            customEvConfig = CustomEvCanConfig()
        )
        assertEquals(ResolvedVehicleType.EV, init.resolvedVehicleType)
        assertEquals("5YJ3E1EA1NF098765", init.vin)

        val t = client.pollTelemetry(VehicleTelemetry(detectedVehicleType = ResolvedVehicleType.EV))
        assertNull(t.rpm)
        assertNotNull(t.hvSocPct)
        assertNotNull(t.hvVoltage)
        assertNotNull(t.hvPowerKw)
        assertNotNull(t.hvBatteryMaxTempC)
        assertNotNull(t.hvCellDeltaMv)
        assertNotNull(t.estimatedRangeKm)
        assertFalse(t.isCharging)

        // Inject EV Pack Overheat, Cell Imbalance, Low SoC, DC Charging, and Regen Level selection
        transport.setEvRegenLevel(EvRegenLevel.ONE_PEDAL)
        assertEquals(EvRegenLevel.ONE_PEDAL, transport.faults.value.evRegenLevel)
        transport.toggleEvPackOverheat()
        transport.toggleEvCellImbalance()
        transport.toggleEvLowSoc()
        transport.toggleEvChargingActive()

        val faulted = client.pollTelemetry(t)
        assertTrue(faulted.hvBatteryMaxTempC!! >= 52.0)
        assertTrue(faulted.hvCellDeltaMv!! >= 100.0)
        assertTrue(faulted.hvSocPct!! <= 8.0)
        assertTrue(faulted.isCharging)
        assertTrue(faulted.chargingPowerKw!! > 30.0)

        transport.disconnect()
    }

    @Test
    fun `auto-detects Hybrid simulator with both RPM and HV battery`() = runTest {
        val transport = SimulatedObdTransport(initialVehicleType = ResolvedVehicleType.HYBRID)
        transport.connect()
        val client = Elm327Client(transport)

        val init = client.initialize(
            protocol = ObdProtocolOption.AUTO,
            powertrainMode = VehiclePowertrainMode.AUTO
        )
        assertEquals(ResolvedVehicleType.HYBRID, init.resolvedVehicleType)

        val t = client.pollTelemetry(VehicleTelemetry(detectedVehicleType = ResolvedVehicleType.HYBRID))
        assertNotNull(t.rpm)
        assertNotNull(t.hvSocPct)
        assertNotNull(t.coolantTempC)

        transport.disconnect()
    }
}
