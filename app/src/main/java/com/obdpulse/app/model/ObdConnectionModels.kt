package com.obdpulse.app.model

enum class AdapterType(
    val title: String,
    val subtitle: String,
    val supportsBackgroundReconnect: Boolean,
    val supportsCustomEvUdsHeaders: Boolean,
    val connectorCapabilitiesNote: String
) {
    SIMULATOR(
        title = "Demo Simulator",
        subtitle = "Virtual ECU with ICE, Hybrid & EV drive & fault injection",
        supportsBackgroundReconnect = false,
        supportsCustomEvUdsHeaders = true,
        connectorCapabilitiesNote = "Full ICE, Hybrid & EV virtual simulation with live fault injection."
    ),
    BLUETOOTH_CLASSIC(
        title = "Bluetooth Classic (ELM327)",
        subtitle = "Standard SPP RFCOMM OBD-II dongles",
        supportsBackgroundReconnect = true,
        supportsCustomEvUdsHeaders = true,
        connectorCapabilitiesNote = "Supports Mode 01/03/07/09 + Auto-Reconnect. Genuine v1.5 / STN / OBDLink adapters recommended for EV UDS Mode 22."
    ),
    BLUETOOTH_LE(
        title = "Bluetooth Low Energy (BLE)",
        subtitle = "Veepeak BLE, Vgate iCar Pro BLE, OBDLink CX",
        supportsBackgroundReconnect = true,
        supportsCustomEvUdsHeaders = true,
        connectorCapabilitiesNote = "Low-power BLE GATT + Auto-Reconnect + fast ISO-TP EV UDS Mode 22 BMS polling."
    ),
    WIFI(
        title = "Wi-Fi ELM327 (TCP)",
        subtitle = "WLAN OBD-II adapters (e.g. 192.168.0.10:35000)",
        supportsBackgroundReconnect = false,
        supportsCustomEvUdsHeaders = true,
        connectorCapabilitiesNote = "High-bandwidth TCP stream; connect phone to the adapter's Wi-Fi SSID first."
    ),
    USB_OTG(
        title = "USB-C / OTG Serial (ELM327)",
        subtitle = "Direct wired FTDI / CP210x / CH340 / CDC adapters",
        supportsBackgroundReconnect = false,
        supportsCustomEvUdsHeaders = true,
        connectorCapabilitiesNote = "Fastest zero-dropout wired CAN link (OBDLink EX, vLinker FS, ELS27 USB) for Mode 06, Multi-ECU & Coding."
    )
}

enum class ConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting..."),
    INITIALIZING("Initializing ECU..."),
    CONNECTED("Connected"),
    ERROR("Connection Error")
}

data class ObdDeviceItem(
    val name: String,
    val address: String,
    val adapterType: AdapterType,
    val isPaired: Boolean = false,
    val rssi: Int? = null
)

data class WifiConfig(
    val host: String = "192.168.0.10",
    val port: Int = 35000
)

enum class PollingSpeed(val label: String, val intervalMs: Long) {
    FAST_250MS("Fast (4 Hz)", 250L),
    BALANCED_500MS("Balanced (2 Hz)", 500L),
    ECO_1000MS("Battery Saver (1 Hz)", 1000L)
}

enum class ObdProtocolOption(val title: String, val atCommand: String) {
    AUTO("Automatic (ATSP0)", "ATSP0"),
    ISO_15765_4_CAN_11_500("ISO 15765-4 CAN (11-bit 500k)", "ATSP6"),
    ISO_15765_4_CAN_29_500("ISO 15765-4 CAN (29-bit 500k)", "ATSP7"),
    ISO_15765_4_CAN_11_250("ISO 15765-4 CAN (11-bit 250k)", "ATSP8"),
    ISO_14230_4_KWP_FAST("ISO 14230-4 KWP Fast", "ATSP5"),
    ISO_14230_4_KWP_5BAUD("ISO 14230-4 KWP (5-baud BS3/BS4)", "ATSP4"),
    ISO_9141_2("ISO 9141-2", "ATSP3")
}

data class TerminalEntry(
    val id: Long,
    val command: String,
    val response: String,
    val timestampMillis: Long,
    val isError: Boolean = false
)
