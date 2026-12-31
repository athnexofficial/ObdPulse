package com.obdpulse.app.obd.transport

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.ObdDeviceItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Discovers USB-OTG wired ELM327 / STN1110 / OBDLink EX / vLinker FS adapters via Android UsbManager.
 */
object UsbObdScanner {

    const val ACTION_USB_PERMISSION = "com.obdpulse.app.USB_PERMISSION"

    private val SUPPORTED_VENDOR_IDS = setOf(
        1027, // FTDI FT232R / FT231X
        4292, // Silicon Labs CP210x
        6790, // WCH CH340 / CH341 / CH9102
        1659, // Prolific PL2303
        1155, // STMicroelectronics Virtual COM (CDC)
        1240, // Microchip / OBDLink USB (CDC)
        9025  // Arduino / Generic USB CDC
    )

    fun scanDevices(context: Context): List<ObdDeviceItem> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return usbManager.deviceList.values
            .filter { device -> isLikelySerialAdapter(device) }
            .map { device ->
                val product = device.productName?.takeIf { it.isNotBlank() } ?: chipName(device.vendorId)
                val permTag = if (usbManager.hasPermission(device)) "USB Ready" else "Tap to Grant USB"
                ObdDeviceItem(
                    name = "$product ($permTag)",
                    address = device.deviceName,
                    adapterType = AdapterType.USB_OTG
                )
            }
    }

    fun findDeviceByName(context: Context, deviceName: String): UsbDevice? {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return null
        return usbManager.deviceList.values.firstOrNull { it.deviceName == deviceName }
            ?: usbManager.deviceList.values.firstOrNull { isLikelySerialAdapter(it) }
    }

    fun hasPermission(context: Context, device: UsbDevice): Boolean {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        return usbManager.hasPermission(device)
    }

    fun requestPermission(context: Context, device: UsbDevice) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            device.deviceId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        usbManager.requestPermission(device, pendingIntent)
    }

    private fun isLikelySerialAdapter(device: UsbDevice): Boolean {
        if (device.vendorId in SUPPORTED_VENDOR_IDS) return true
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA ||
                intf.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC
            ) {
                return true
            }
        }
        return false
    }

    private fun chipName(vendorId: Int): String = when (vendorId) {
        1027 -> "USB ELM327 (FTDI)"
        4292 -> "USB ELM327 (CP210x)"
        6790 -> "USB ELM327 (CH340)"
        1659 -> "USB ELM327 (PL2303)"
        1155 -> "USB OBD-II (STM CDC)"
        1240 -> "USB OBDLink / STN"
        else -> "USB-OTG OBD Adapter"
    }
}

/**
 * Pure Android UsbManager serial transport supporting CDC-ACM, FTDI, Silicon Labs CP210x,
 * and WCH CH340 USB-to-UART OBD-II adapters with zero external library dependencies.
 */
class UsbSerialObdTransport(
    private val context: Context,
    private val deviceName: String,
    override val deviceLabel: String,
    private val baudRate: Int = 115200
) : ObdTransport {

    override val adapterType: AdapterType = AdapterType.USB_OTG

    private val mutex = Mutex()
    private var connection: UsbDeviceConnection? = null
    private var claimedInterfaces: MutableList<UsbInterface> = mutableListOf()
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var isFtdi: Boolean = false

    @Volatile
    private var connected: Boolean = false

    override suspend fun connect() = withContext(Dispatchers.IO) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw IOException("USB Host service unavailable on this device.")
        val device = UsbObdScanner.findDeviceByName(context, deviceName)
            ?: throw IOException("USB OBD2 adapter not found. Check USB-OTG cable.")
        if (!usbManager.hasPermission(device)) {
            UsbObdScanner.requestPermission(context, device)
            throw IOException("USB permission requested. Approve the popup and tap Connect again.")
        }

        val conn = usbManager.openDevice(device)
            ?: throw IOException("Failed to open USB device connection.")

        try {
            var dataIntf: UsbInterface? = null
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null

            // Prefer CDC_DATA or VENDOR_SPEC interface having bulk IN + OUT endpoints
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM) {
                    if (conn.claimInterface(intf, true)) {
                        claimedInterfaces.add(intf)
                    }
                    continue
                }
                var candIn: UsbEndpoint? = null
                var candOut: UsbEndpoint? = null
                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) candIn = ep
                        else if (ep.direction == UsbConstants.USB_DIR_OUT) candOut = ep
                    }
                }
                if (candIn != null && candOut != null) {
                    dataIntf = intf
                    inEp = candIn
                    outEp = candOut
                    break
                }
            }

            if (dataIntf == null || inEp == null || outEp == null) {
                throw IOException("No bulk serial endpoints found on USB adapter.")
            }
            if (!conn.claimInterface(dataIntf, true)) {
                throw IOException("Could not claim USB serial interface.")
            }
            claimedInterfaces.add(dataIntf)

            connection = conn
            endpointIn = inEp
            endpointOut = outEp
            isFtdi = device.vendorId == 1027

            configureSerialChip(conn, device, baudRate)
            connected = true
        } catch (t: Throwable) {
            claimedInterfaces.forEach { runCatching { conn.releaseInterface(it) } }
            claimedInterfaces.clear()
            runCatching { conn.close() }
            connection = null
            connected = false
            throw t
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        connected = false
        val conn = connection
        connection = null
        endpointIn = null
        endpointOut = null
        if (conn != null) {
            claimedInterfaces.forEach { runCatching { conn.releaseInterface(it) } }
            claimedInterfaces.clear()
            runCatching { conn.close() }
        }
    }

    override fun isConnected(): Boolean = connected && connection != null

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = mutex.withLock {
        withContext(Dispatchers.IO) {
            val conn = connection ?: throw IOException("USB transport not connected")
            val outEp = endpointOut ?: throw IOException("USB OUT endpoint missing")
            val inEp = endpointIn ?: throw IOException("USB IN endpoint missing")

            // Drain any stale RX bytes briefly
            val drainBuf = ByteArray(maxOf(inEp.maxPacketSize, 64))
            while (conn.bulkTransfer(inEp, drainBuf, drainBuf.size, 15) > 0) {
                // discard
            }

            val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
            val written = conn.bulkTransfer(outEp, payload, payload.size, timeoutMs.toInt().coerceIn(500, 5000))
            if (written < 0) {
                connected = false
                throw IOException("USB write failed for command $command")
            }

            val sb = StringBuilder()
            val deadline = System.currentTimeMillis() + timeoutMs
            val readBuf = ByteArray(maxOf(inEp.maxPacketSize, 64))

            while (System.currentTimeMillis() < deadline) {
                val read = conn.bulkTransfer(inEp, readBuf, readBuf.size, 120)
                if (read > 0) {
                    val startOffset = if (isFtdi) 2 else 0
                    if (read > startOffset) {
                        val chunk = String(readBuf, startOffset, read - startOffset, Charsets.US_ASCII)
                        sb.append(chunk)
                        if (sb.indexOf('>') >= 0) break
                    }
                }
            }
            sb.toString()
        }
    }

    private fun configureSerialChip(conn: UsbDeviceConnection, device: UsbDevice, baud: Int) {
        when (device.vendorId) {
            1027 -> {
                // FTDI: Reset (0x00), set latency timer, set baud divisor, DTR/RTS on
                conn.controlTransfer(0x40, 0x00, 0x0000, 0, null, 0, 500)
                conn.controlTransfer(0x40, 0x04, 0x0008, 0, null, 0, 500) // 8N1
                val divisor = (3_000_000 / baud).coerceIn(1, 0xFFFF)
                conn.controlTransfer(0x40, 0x03, divisor, 0, null, 0, 500)
                conn.controlTransfer(0x40, 0x01, 0x0303, 0, null, 0, 500) // DTR+RTS
            }
            4292 -> {
                // CP210x: IFC_ENABLE (0x00=1), SET_BAUDRATE (0x1E)
                conn.controlTransfer(0x41, 0x00, 0x0001, 0, null, 0, 500)
                val baudBytes = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud ushr 8) and 0xFF).toByte(),
                    ((baud ushr 16) and 0xFF).toByte(),
                    ((baud ushr 24) and 0xFF).toByte()
                )
                conn.controlTransfer(0x41, 0x1E, 0, 0, baudBytes, 4, 500)
                conn.controlTransfer(0x41, 0x07, 0x0303, 0, null, 0, 500)
            }
            6790 -> {
                // CH340: Init + baud setup for 115200 (0xCC03) or 38400 (0x9C02)
                conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, 500)
                val baudReg = if (baud >= 115200) 0xCC03 else 0x9C02
                conn.controlTransfer(0x40, 0x9A, 0x1312, baudReg, null, 0, 500)
                conn.controlTransfer(0x40, 0xA4, 0xFF9F, 0, null, 0, 500) // DTR/RTS active
            }
            else -> {
                // Standard USB CDC-ACM: SET_LINE_CODING (0x20) + SET_CONTROL_LINE_STATE (0x22)
                val lineCoding = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud ushr 8) and 0xFF).toByte(),
                    ((baud ushr 16) and 0xFF).toByte(),
                    ((baud ushr 24) and 0xFF).toByte(),
                    0x00, // 1 stop bit
                    0x00, // no parity
                    0x08  // 8 data bits
                )
                conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 500)
                conn.controlTransfer(0x21, 0x22, 0x0003, 0, null, 0, 500)
            }
        }
    }
}
