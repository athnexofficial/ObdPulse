package com.obdpulse.app.obd.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.obdpulse.app.model.AdapterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID

class BluetoothClassicObdTransport(
    private val context: Context,
    private val deviceAddress: String,
    deviceName: String
) : ObdTransport {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    override val adapterType: AdapterType = AdapterType.BLUETOOTH_CLASSIC
    override val deviceLabel: String = deviceName.ifBlank { deviceAddress }

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        ensureBluetoothConnectPermission()
        disconnectInternal()

        val bluetoothAdapter: BluetoothAdapter =
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                ?: throw IOException("Bluetooth is not supported on this device")

        if (!bluetoothAdapter.isEnabled) {
            throw IOException("Bluetooth is turned off. Please enable Bluetooth and try again.")
        }

        if (hasScanPermission()) {
            runCatching { bluetoothAdapter.cancelDiscovery() }
        }

        val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
        val btSocket = try {
            val primary = device.createRfcommSocketToServiceRecord(SPP_UUID)
            primary.connect()
            primary
        } catch (primaryError: IOException) {
            // Fallback RFCOMM channel 1 for certain ELM327 clones
            try {
                val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                val fallback = method.invoke(device, 1) as BluetoothSocket
                fallback.connect()
                fallback
            } catch (fallbackError: Exception) {
                throw IOException("Unable to connect to Bluetooth OBD adapter: ${primaryError.message}", primaryError)
            }
        }

        socket = btSocket
        input = btSocket.inputStream
        output = btSocket.outputStream
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    private fun disconnectInternal() {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }

    override fun isConnected(): Boolean = socket?.isConnected == true

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val inp = input ?: throw IOException("Bluetooth input stream not open")
        val out = output ?: throw IOException("Bluetooth output stream not open")

        // Flush any stale buffered characters
        while (inp.available() > 0) {
            inp.read()
        }

        val payload = "${command.trim()}\r".toByteArray(StandardCharsets.US_ASCII)
        out.write(payload)
        out.flush()

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (inp.available() > 0) {
                val byteRead = inp.read()
                if (byteRead == -1) {
                    throw IOException("Bluetooth SPP connection closed")
                }
                val ch = byteRead.toChar()
                if (ch == '>') {
                    break
                }
                sb.append(ch)
            } else {
                if (socket?.isConnected != true) {
                    throw IOException("Bluetooth SPP socket disconnected")
                }
                delay(10L)
            }
        }
        sb.toString()
    }

    private fun ensureBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                throw SecurityException("BLUETOOTH_CONNECT permission is required to connect to OBD-II adapters")
            }
        }
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
