# OBD Pulse (Android OBD-II Live Monitor & Alert App)

**OBD Pulse** (`v1.1.0`) is a Jetpack Compose Android app for monitoring live vehicle telemetry from an ELM327 / OBD-II connector, alerting drivers immediately during a trip, and persisting full vehicle memory and trip history across reconnects and offline viewing.

## Supported Connectors
- **Bluetooth Classic (ELM327 SPP)** — Standard RFCOMM (`00001101-0000-1000-8000-00805F9B34FB`) dongles with clone fallback socket.
- **Bluetooth Low Energy (BLE)** — Modern BLE OBD-II dongles (Veepeak BLE, Vgate iCar Pro BLE, OBDLink CX, Nordic UART, `FFF0`/`FFE0` GATT profiles).
- **Wi-Fi ELM327 (TCP)** — WLAN OBD-II adapters (default `192.168.0.10:35000`).
- **Built-in Demo Simulator** — Virtual ELM327 v1.5 ECU generating live drive telemetry with one-tap fault injection (Overheat, Low Battery, Redline/Overspeed, Low Fuel, and live `P0300` Check Engine DTC).

## Features
- **Live Cockpit Dashboard**:
  - Custom animated radial gauges for **Engine RPM** and **Vehicle Speed**.
  - Live 60-second **Telemetry Trend Chart** (RPM, Speed, Coolant Temp, Battery Voltage, Engine Load, MAF).
  - Full sensor grid: Coolant Temp, Oil Temp, Intake Air Temp, Throttle %, Engine Load %, Intake MAP, Mass Air Flow (MAF), Fuel Tank Level %, STFT/LTFT Fuel Trims, Timing Advance, Battery Voltage, and MIL status.
  - Instant **Metric (`km/h`, `°C`, `kPa`, `g/s`) ↔ Imperial (`mph`, `°F`, `PSI`, `lb/min`)** toggle.
- **Persistent Vehicle Memory & Trip History (`v1.1.0`)**:
  - Automatically restores the last vehicle's gauges, DTC scan results, VIN/protocol, and alert history immediately on cold start (indicated by the `CACHED` badge).
  - Records every drive session (`TripSessionRecorder` + atomic JSON storage) with peak/average telemetry, alert log, and trouble codes seen.
  - **History Tab**: Lifetime vehicle memory stats, editable trip names and notes, interactive telemetry replay charts, and **CSV export/share** via Android `FileProvider`.
- **Real-Time Multi-Channel Alerts**:
  - Configurable Warning & Critical thresholds with hysteresis and cooldown debouncing for Coolant Overheat, Low Battery / Overvoltage, High RPM, Overspeed, High Engine Load, Low Fuel, High Oil Temp, Adapter Disconnected, and **Live Check Engine / New DTC Detection**.
  - Delivers **in-app pulsing alert banner**, **audible warning chimes**, **haptic vibration**, and **high-priority Android pop-up notifications**.
  - **Background Foreground Service** (`connectedDevice`) keeps monitoring alive while using navigation apps or with screen off.
- **ECU Diagnostics (`DTC Scan`)**:
  - Reads **Mode `03`** (Stored), **Mode `07`** (Pending), and **Mode `0A`** (Permanent) codes, decodes VIN (`09 02`), explains causes and driving advice offline, and supports **Mode `04`** Clear DTCs with safety confirmation.
- **ELM327 Raw AT / OBD Terminal**:
  - Send raw `AT` or `01xx` hex commands directly from the Connect screen.

## Building & Testing
```bash
./gradlew testDebugUnitTest assembleRelease
```
