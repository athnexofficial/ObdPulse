package com.obdpulse.app.obd.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.obdpulse.app.model.AdapterType
import com.obdpulse.app.model.ObdDeviceItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class BluetoothDeviceScanner(private val context: Context) {

    private val bluetoothAdapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val _devices = MutableStateFlow<List<ObdDeviceItem>>(emptyList())
    val devices: StateFlow<List<ObdDeviceItem>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scannerStatus = MutableStateFlow<String?>(null)
    val scannerStatus: StateFlow<String?> = _scannerStatus.asStateFlow()

    private var classicReceiverRegistered = false
    private var bleScanner: BluetoothLeScanner? = null

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null && hasConnectPermission()) {
                        val name = device.name ?: "Bluetooth Device"
                        val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE).toInt()
                        val type = if (device.type == BluetoothDevice.DEVICE_TYPE_LE) {
                            AdapterType.BLUETOOTH_LE
                        } else {
                            AdapterType.BLUETOOTH_CLASSIC
                        }
                        upsertDevice(
                            ObdDeviceItem(
                                name = name,
                                address = device.address,
                                adapterType = type,
                                isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
                                rssi = if (rssi == Short.MIN_VALUE.toInt()) null else rssi
                            )
                        )
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            if (!hasConnectPermission()) return
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: "BLE Device"
            upsertDevice(
                ObdDeviceItem(
                    name = name,
                    address = device.address,
                    adapterType = AdapterType.BLUETOOTH_LE,
                    isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
                    rssi = result.rssi
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            _scannerStatus.value = "BLE scan failed (code $errorCode)"
        }
    }

    fun hasScanPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasConnectPermission() &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun loadPairedDevices(adapterTypeFilter: AdapterType? = null) {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _scannerStatus.value = "Bluetooth hardware unavailable on this device"
            return
        }
        if (!hasConnectPermission()) {
            _scannerStatus.value = "Grant Bluetooth permission to list paired OBD adapters"
            return
        }
        val paired = adapter.bondedDevices.orEmpty().map { device ->
            val inferredType = when (device.type) {
                BluetoothDevice.DEVICE_TYPE_LE -> AdapterType.BLUETOOTH_LE
                else -> AdapterType.BLUETOOTH_CLASSIC
            }
            ObdDeviceItem(
                name = device.name ?: "Paired OBD Device",
                address = device.address,
                adapterType = adapterTypeFilter ?: inferredType,
                isPaired = true
            )
        }.sortedByDescending { isLikelyObdName(it.name) }

        _devices.value = paired
        _scannerStatus.value = if (paired.isEmpty()) "No paired Bluetooth devices found" else null
    }

    @SuppressLint("MissingPermission")
    fun startScan(targetType: AdapterType) {
        if (targetType == AdapterType.USB_OTG) {
            stopScan()
            val usbDevices = UsbObdScanner.scanDevices(context)
            _devices.value = usbDevices
            _scannerStatus.value = if (usbDevices.isEmpty()) {
                "No USB-OTG ELM327 adapter detected. Check USB-OTG cable."
            } else {
                "Found ${usbDevices.size} USB-OTG serial adapter(s)."
            }
            return
        }

        val adapter = bluetoothAdapter ?: run {
            _scannerStatus.value = "Bluetooth hardware unavailable"
            return
        }
        if (!adapter.isEnabled) {
            _scannerStatus.value = "Turn on Bluetooth in system settings first"
            return
        }
        if (!hasScanPermissions()) {
            _scannerStatus.value = "Bluetooth scan permission is required"
            return
        }

        stopScan()
        loadPairedDevices(targetType)
        _isScanning.value = true
        _scannerStatus.value = "Scanning for ${targetType.title}..."

        if (targetType == AdapterType.BLUETOOTH_LE) {
            val scanner = adapter.bluetoothLeScanner
            if (scanner == null) {
                _isScanning.value = false
                _scannerStatus.value = "BLE scanner unavailable"
                return
            }
            bleScanner = scanner
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, bleScanCallback)
        } else if (targetType == AdapterType.BLUETOOTH_CLASSIC) {
            if (!classicReceiverRegistered) {
                val filter = IntentFilter().apply {
                    addAction(BluetoothDevice.ACTION_FOUND)
                    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                }
                ContextCompat.registerReceiver(
                    context,
                    classicReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                classicReceiverRegistered = true
            }
            adapter.startDiscovery()
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        _isScanning.value = false
        if (hasScanPermissions()) {
            runCatching { bleScanner?.stopScan(bleScanCallback) }
            runCatching { bluetoothAdapter?.cancelDiscovery() }
        }
        if (classicReceiverRegistered) {
            runCatching { context.unregisterReceiver(classicReceiver) }
            classicReceiverRegistered = false
        }
    }

    private fun upsertDevice(item: ObdDeviceItem) {
        _devices.update { existing ->
            val filtered = existing.filterNot { it.address == item.address }
            (filtered + item).sortedWith(
                compareByDescending<ObdDeviceItem> { isLikelyObdName(it.name) }
                    .thenByDescending { it.isPaired }
                    .thenByDescending { it.rssi ?: Int.MIN_VALUE }
            )
        }
    }

    private fun isLikelyObdName(name: String): Boolean {
        val u = name.uppercase()
        return u.contains("OBD") ||
            u.contains("ELM") ||
            u.contains("VGATE") ||
            u.contains("VEEPEAK") ||
            u.contains("ICAR") ||
            u.contains("KONNWEI") ||
            u.contains("CARISTA") ||
            u.contains("BLUEDRIVER") ||
            u.contains("FIXD") ||
            u.contains("V-LINK")
    }
}
