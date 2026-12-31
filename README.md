# OBD Pulse (Android ICE, Hybrid & EV Live Monitor & Alert App)

**OBD Pulse** (`v1.3.0`) is a Jetpack Compose Android app for monitoring live vehicle telemetry from an ELM327 / OBD-II / UDS connector, alerting drivers with voice and push notifications during a trip, adapting dynamically to connector and car powertrain type (**ICE / Hybrid / EV**), coaching EV regenerative braking levels for maximum driving range, and saving trip logs, vehicle memory, and incident blackbox traces locally.

## Supported Connectors
- **Bluetooth Classic (ELM327 SPP)** — RFCOMM SPP (`00001101-0000-1000-8000-00805F9B34FB`) with fallback socket + Auto-Reconnect.
- **Bluetooth Low Energy (BLE)** — Modern BLE OBD-II dongles (Veepeak BLE, Vgate iCar Pro BLE, OBDLink CX, Nordic UART, `FFF0`/`FFE0`) + Auto-Reconnect.
- **Wi-Fi ELM327 (TCP)** — WLAN OBD-II adapters (default `192.168.0.10:35000`).
- **Built-in ICE / Hybrid / EV Simulator** — Virtual ELM327 + UDS Mode `22` ECU with live fault injection and level-scaled EV regenerative braking simulation.

## Adaptive Car Type & Futuristic Features
- **EV Regen Level Monitor & Range Coach (`v1.3.0`)**:
  - **5 Regen Level Profiles (`L0 Coast` / `L1 Low` / `L2 Med` / `L3 High` / `1-Pedal`)** synced with vehicle Garage profiles, Trip history, and the EV Simulator.
  - **Live Regen Power Capture Meter**: Tracks real-time negative HV kW recovery, cumulative regenerated `kWh`, recovery percentage (`%`), and estimated extra `km`/`mi` gained per trip.
  - **BMS Regen-Limiting Alerts & Smart Level Recommendations**: Warns when high SoC (`>= 95%`) or extreme battery pack temps limit regen, and suggests Coast (`L0`/`L1`) on highways vs Strong Regen (`L3`/`1-Pedal`) in city traffic with live range tips.
- **Car Type & UDS EV Mode (`AUTO` / `ICE` / `HYBRID` / `EV`)**:
  - Auto-detects powertrain capabilities from Mode `01` PIDs and UDS Mode `22` BMS frames, or lets you pick EV BMS profiles (`Hyundai/Kia EV`, `MG ZS/Windsor EV`, `Tata/Mahindra Custom UDS`, `Nissan Leaf`).
  - **EV Cockpit**: HV Battery SoC %, State of Health (SoH %), Pack Voltage & Amps, Instant Power Draw / Regen (kW), Cell Min/Max Temp & Voltage Imbalance (mV), Motor/Inverter Temp, Estimated Range, and Charging Power.
- **Windshield HUD Mode**:
  - Full-screen pure-black night cockpit with one-tap horizontal glass mirror (`scaleX = -1f`), Cyan/Amber neon modes, giant Speed, RPM/kW bar, live EV regen recovery summary, and flashing live alert strip.
- **Voice Alert Co-Pilot (Offline TTS)** & **Multi-Channel Alerts**:
  - Speaks critical and warning alerts aloud via Android TextToSpeech alongside pulsing banners, chimes, vibration, heads-up notifications, and a `connectedDevice` foreground service.
  - Filters alert rules dynamically by active car type (Coolant/RPM/Oil/Fuel for ICE vs Pack Temp/Cell Imbalance/Low SoC/Motor Temp for EV).
- **On-Device Predictive Diagnostics**:
  - Detects early Fuel Trim Drift (`|STFT+LTFT| >= 12%`), Slow Thermostat Warmup, Weak 12V Charging, and HV Cell Imbalance trends with a live **Vehicle Health Score (0–100)**.
- **Eco Score, Fuel/EV Efficiency & 0–100 km/h (0–60 mph) Timer**:
  - Real-time `L/100km` / `MPG` or `Wh/km`, driving Eco Score, and automatic wheel-speed sprint timer.
- **Multi-Vehicle Garage & Incident Blackbox Vault**:
  - VIN-matched vehicle profiles remember powertrain settings, EV UDS headers, EV Regen Level, Auto-Reconnect, and personal-best sprint times.
  - Rolling 20-second Blackbox ring buffer automatically freezes snapshots on Critical Alerts or sudden hard braking.
- **Saved Vehicle Memory, Trip History & CSV Export**:
  - Retains last known telemetry, VIN, DTC scan results, regen `kWh` recovered, and alert timeline offline, auto-saves trips, and exports `.csv` files.

## Building & Testing
```bash
./gradlew testDebugUnitTest assembleRelease
```
Signed release APK output: `app/build/outputs/apk/release/app-release.apk`
