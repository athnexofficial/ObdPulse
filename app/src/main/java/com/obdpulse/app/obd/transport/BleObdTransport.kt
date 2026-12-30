package com.obdpulse.app.obd.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.obdpulse.app.model.AdapterType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Bluetooth Low Energy (BLE) GATT transport for modern ELM327 BLE dongles
 * (Veepeak BLE, Vgate iCar Pro BLE, OBDLink CX, HM-10, Nordic UART, etc.).
 */
class BleObdTransport(
    private val context: Context,
    private val deviceAddress: String,
    deviceName: String
) : ObdTransport {

    companion object {
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Known BLE OBD-II UART service/characteristic profiles
        private val SERVICE_FFF0: UUID = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb")
        private val CHAR_FFF1: UUID = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb")
        private val CHAR_FFF2: UUID = UUID.fromString("0000fff2-0000-1000-8000-00805f9b34fb")

        private val SERVICE_FFE0: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        private val CHAR_FFE1: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

        private val SERVICE_NUS: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val CHAR_NUS_WRITE: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val CHAR_NUS_NOTIFY: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")

        private val SERVICE_ISSC: UUID = UUID.fromString("49535343-fe7d-4ae5-8fa9-9fafd205e455")
    }

    override val adapterType: AdapterType = AdapterType.BLUETOOTH_LE
    override val deviceLabel: String = deviceName.ifBlank { deviceAddress }

    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null

    @Volatile
    private var connected = false

    private var connectDeferred: CompletableDeferred<Unit>? = null
    private var responseDeferred: CompletableDeferred<String>? = null
    private var writeDeferred: CompletableDeferred<Unit>? = null
    private val responseBuffer = StringBuilder()
    private val bufferLock = Any()

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        ensureConnectPermission()
        disconnectInternal()

        val bluetoothAdapter =
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                ?: throw IOException("Bluetooth is not supported on this device")

        if (!bluetoothAdapter.isEnabled) {
            throw IOException("Bluetooth is turned off. Please enable Bluetooth.")
        }

        val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
        val ready = CompletableDeferred<Unit>()
        connectDeferred = ready

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    runCatching { gatt.requestMtu(247) }
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    connected = false
                    responseDeferred?.completeExceptionally(IOException("BLE OBD adapter disconnected"))
                    ready.completeExceptionally(IOException("BLE connection failed (status=$status)"))
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    ready.completeExceptionally(IOException("BLE service discovery failed ($status)"))
                    return
                }
                val resolved = resolveUartCharacteristics(gatt)
                if (resolved == null) {
                    ready.completeExceptionally(IOException("No compatible ELM327 BLE UART GATT service found"))
                    return
                }
                writeChar = resolved.first
                notifyChar = resolved.second

                val notifySuccess = enableNotifications(gatt, resolved.second)
                if (!notifySuccess) {
                    // Some adapters still emit notifications even without CCCD descriptor write
                    connected = true
                    ready.complete(Unit)
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                connected = true
                if (!ready.isCompleted) {
                    ready.complete(Unit)
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    writeDeferred?.complete(Unit)
                } else {
                    writeDeferred?.completeExceptionally(IOException("BLE write failed ($status)"))
                }
            }

            // Android 13+ (API 33+)
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingBytes(value)
            }

            // Android < 13
            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                @Suppress("DEPRECATION")
                val bytes = characteristic.value ?: return
                handleIncomingBytes(bytes)
            }
        }

        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)

        try {
            withTimeout(12_000L) {
                ready.await()
            }
        } catch (e: Exception) {
            disconnectInternal()
            throw IOException("BLE connection timed out or failed: ${e.message}", e)
        }
    }

    private fun handleIncomingBytes(bytes: ByteArray) {
        val chunk = String(bytes, StandardCharsets.US_ASCII)
        synchronized(bufferLock) {
            responseBuffer.append(chunk)
            val promptIdx = responseBuffer.indexOf('>')
            if (promptIdx >= 0) {
                val complete = responseBuffer.substring(0, promptIdx)
                responseBuffer.clear()
                responseDeferred?.complete(complete)
            }
        }
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    @SuppressLint("MissingPermission")
    private fun disconnectInternal() {
        connected = false
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
        writeChar = null
        notifyChar = null
    }

    override fun isConnected(): Boolean = connected

    @SuppressLint("MissingPermission")
    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val activeGatt = gatt ?: throw IOException("BLE GATT not connected")
        val targetWrite = writeChar ?: throw IOException("BLE write characteristic missing")
        if (!connected) throw IOException("BLE OBD adapter not connected")

        synchronized(bufferLock) {
            responseBuffer.clear()
        }
        val deferred = CompletableDeferred<String>()
        responseDeferred = deferred

        val bytes = "${command.trim()}\r".toByteArray(StandardCharsets.US_ASCII)
        val chunkSize = 20
        var offset = 0
        while (offset < bytes.size) {
            val end = (offset + chunkSize).coerceAtMost(bytes.size)
            val chunk = bytes.copyOfRange(offset, end)
            val wDeferred = CompletableDeferred<Unit>()
            writeDeferred = wDeferred

            val writeType = if ((targetWrite.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }

            val initiated = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activeGatt.writeCharacteristic(targetWrite, chunk, writeType) == BluetoothGatt.GATT_SUCCESS ||
                    activeGatt.writeCharacteristic(targetWrite, chunk, writeType) == 0
            } else {
                @Suppress("DEPRECATION")
                targetWrite.value = chunk
                targetWrite.writeType = writeType
                @Suppress("DEPRECATION")
                activeGatt.writeCharacteristic(targetWrite)
            }

            if (!initiated) {
                throw IOException("Failed to write command chunk to BLE adapter")
            }

            if (writeType == BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) {
                withTimeout(2000L) { wDeferred.await() }
            }
            offset = end
        }

        try {
            withTimeout(timeoutMs) {
                deferred.await()
            }
        } finally {
            if (responseDeferred === deferred) {
                responseDeferred = null
            }
        }
    }

    private fun resolveUartCharacteristics(
        gatt: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        gatt.getService(SERVICE_FFF0)?.let { svc ->
            val notify = svc.getCharacteristic(CHAR_FFF1) ?: findNotifyChar(svc.characteristics)
            val write = svc.getCharacteristic(CHAR_FFF2) ?: findWriteChar(svc.characteristics)
            if (notify != null && write != null) return write to notify
        }

        gatt.getService(SERVICE_FFE0)?.let { svc ->
            val c = svc.getCharacteristic(CHAR_FFE1)
            if (c != null) return c to c
        }

        gatt.getService(SERVICE_NUS)?.let { svc ->
            val write = svc.getCharacteristic(CHAR_NUS_WRITE)
            val notify = svc.getCharacteristic(CHAR_NUS_NOTIFY)
            if (write != null && notify != null) return write to notify
        }

        gatt.getService(SERVICE_ISSC)?.let { svc ->
            val write = findWriteChar(svc.characteristics)
            val notify = findNotifyChar(svc.characteristics)
            if (write != null && notify != null) return write to notify
        }

        // Fallback: inspect any vendor service having both write and notify/indicate
        for (service in gatt.services) {
            val uuidStr = service.uuid.toString().lowercase()
            if (uuidStr.startsWith("00001800") || uuidStr.startsWith("00001801") || uuidStr.startsWith("0000180a")) {
                continue
            }
            val write = findWriteChar(service.characteristics)
            val notify = findNotifyChar(service.characteristics)
            if (write != null && notify != null) {
                return write to notify
            }
        }
        return null
    }

    private fun findWriteChar(chars: List<BluetoothGattCharacteristic>): BluetoothGattCharacteristic? {
        return chars.firstOrNull {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                (it.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        }
    }

    private fun findNotifyChar(chars: List<BluetoothGattCharacteristic>): BluetoothGattCharacteristic? {
        return chars.firstOrNull {
            (it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0 ||
                (it.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic): Boolean {
        gatt.setCharacteristicNotification(characteristic, true)
        val cccd = characteristic.getDescriptor(CCCD_UUID) ?: return false
        val value = if ((characteristic.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, value) == 0
        } else {
            @Suppress("DEPRECATION")
            cccd.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
    }

    private fun ensureConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                throw SecurityException("BLUETOOTH_CONNECT permission is required for BLE OBD adapters")
            }
        }
    }
}
