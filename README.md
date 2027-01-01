# OBD Pulse (Android ICE, Hybrid & EV Live Monitor, Diagnostics & Coding Vault)

**OBD Pulse** (`v1.5.0`) is an open-source Jetpack Compose Android app that brings every pro & paid OBD-II capability together for **ICE, Hybrid, and EV** vehicles—with zero paywalls, subscriptions, or VIN locks.

## Supported Connectors
- **USB-C OTG Serial (Wired ELM327 / STN1110 / OBDLink EX / vLinker FS)** — Zero-latency Android USB Host serial (`FTDI`, `CP210x`, `CH340`, `PL2303`, `CDC-ACM`).
- **Bluetooth Classic (ELM327 SPP)** — RFCOMM SPP (`00001101-0000-1000-8000-00805F9B34FB`) with fallback socket + Auto-Reconnect.
- **Bluetooth Low Energy (BLE)** — Modern BLE OBD-II dongles (Veepeak BLE, Vgate iCar Pro BLE, OBDLink CX, Nordic UART, `FFF0`/`FFE0`) + Auto-Reconnect.
- **Wi-Fi ELM327 (TCP)** — WLAN OBD-II adapters (`192.168.0.10:35000`).
- **Built-in ICE / Hybrid / EV Simulator** — Virtual ELM327 + UDS (`22`/`2E`/`31`) + Multi-ECU + Mode `02`/`06` + EV Regen simulator.

## What's New in `v1.5.0` (Second-Hand Car Buyer Audit & All-India OBD-II Support)
1. **Dedicated Used-Car ("Second-Hand") Buyer Audit Mode** — One-tap inspection flow accessible from Dashboard, Connection Hub, and Diagnostics -> *Used-Car Audit*:
   - **Both-Batteries Health Check (Main + Auxiliary)**: Evaluates **Main HV Traction Battery** (SoH%, cell voltage delta `mV`, pack voltage, max thermal reading, estimated range) alongside **Other Battery — 12V Auxiliary** voltage and alternator / DC-DC charging health.
   - **ECU vs Dashboard Cluster Odometer Verification**: Reads ECU Odometer (`PID 01 A6`) and cross-checks against the seller's dashboard odometer reading to flag `> 300 km` rollback discrepancies.
   - **Code-Clear & Tamper Detection**: Checks distance/warm-ups/time since DTC clear (`01 30`/`01 31`/`01 4E`), incomplete I/M monitors, engine fuel trims (`STFT + LTFT`), Mode `$06` fails, and ISO 3779 VIN Model Year decode.
   - **Interactive 3-State Buyer Checklist & Multi-Car Comparison Vault**: Save up to 30 inspected cars offline (`saved_car_audits.json`), re-open side-by-side comparisons, and share detailed `.txt` pre-purchase inspection reports.
2. **All-India Vehicle OBD-II Compatibility (`BS3` / `BS4` / `BS6` / Indian EVs)**:
   - Added `ISO 14230-4 KWP (5-Baud Init, ATSP4)` + adaptive protocol fallback loop (`ATSP6 -> ATSP7 -> ATSP5 -> ATSP3 -> ATSP4 -> ATSP8`) and `ATAT1` adaptive timing when `ATSP0` auto-detect fails on Indian `BS3`/`BS4` ECUs.
   - Added `ISO 14229 UDS 19 02 09` Multi-ECU DTC fallback (`ECM`, `TCM`, `ABS`, `SRS`, `BCM`, `EPS`, `BMS`) and `UDS 22 F1 90` VIN fallback for `BS6` and EV modules, plus Hyundai/Kia EV BMS `22 01 05` Main HV SoH% decoding.

## Previous Highlights (`v1.4.0` Open-Source Paid-Feature Pack)
1. **Mode `$02` Freeze Frame Snapshot Viewer** — Inspect exact RPM, speed, coolant, load, throttle, MAP, MAF, STFT, and LTFT recorded when a fault triggered.
2. **I/M Emissions Readiness (`01 01`) & Mode `$06` On-Board Tests** — Full Spark vs Compression Ignition readiness status and cylinder/O2/catalyst/EVAP self-test pass/fail bounds.
3. **Used-Car Pre-Purchase Tamper Check & Report Export** — Reads PIDs `01 21`/`01 30`/`01 31`/`01 4E`, detects suspicious recent fault clears, evaluates Multi-ECU + 12V + EV SoH/cell imbalance, scores 0–100, and exports shareable inspection reports.
4. **Custom / Extended OEM PID Engine + Torque `.csv` Importer** — Safe recursive-descent math parser (`A..H`, `SIGNED()`, `BITS()`, `{A:bit}`), built-in ICE/EV packs, dashboard pinning, and `.csv` import.
5. **Wired USB-C OTG Serial Support** — Pure Android `UsbManager` transport with USB permission receiver and automatic interface setup.
6. **Multi-ECU CAN Module Scanner** — Probes `ECM`, `TCM`, `ABS`, `SRS Airbag`, `BCM`, `EPS`, and `BMS` via ELM327 `ATSH`/`ATCRA`.
7. **DIY Maintenance Logbook & Guided UDS Service Routines** — Interval countdowns, 1-tap "Done", and guided EPB Service Mode / 12V BMS Reset / Oil Reset / ABS Bleed / SAS Zero routines with safety checklists.
8. **Opt-In GPS Route Map, Elevation Profile & `.gpx` Export** — Privacy-first (OFF by default) local Canvas route & altitude chart + `.gpx` track export.
9. **ABRP Live EV Telemetry Streamer & Local Webhook / Home Assistant Bridge** — Streams live EV SoC, power, temp, and custom PIDs over HTTP JSON.
10. **Open-Source Car Coding Vault with Mandatory Pre-Write Backup** — Always reads and persists OEM DID state via UDS `22` before writing `2E`, with 1-tap factory revert.

## Core Platform Features (`v1.0` – `v1.3`)
- **EV Regen Level Monitor & Range Coach**: 5 Regen Level profiles (`L0 Coast` to `1-Pedal`), live kW recovery meter, `kWh` recaptured, BMS regen-limiting warnings, and live range optimization tips.
- **Windshield HUD Mode**: Full-screen black night cockpit with one-tap horizontal glass mirror.
- **Voice Alert Co-Pilot & Incident Blackbox Vault**: Spoken Android TTS alerts, predictive trend analysis, Eco Score, 0–100 km/h timer, VIN Garage profiles, offline cached memory, and `.csv` + `.gpx` exports.

## Building & Testing
```bash
./gradlew testDebugUnitTest assembleRelease
```
Signed release APK output: `app/build/outputs/apk/release/app-release.apk`

