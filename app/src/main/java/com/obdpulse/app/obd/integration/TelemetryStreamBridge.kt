package com.obdpulse.app.obd.integration

import com.obdpulse.app.model.CustomPidReading
import com.obdpulse.app.model.TelemetryBridgeConfig
import com.obdpulse.app.model.VehicleTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class BridgePushStatus(
    val lastAttemptMillis: Long = 0L,
    val lastSuccess: Boolean? = null,
    val summary: String = "Bridge idle"
)

/**
 * Opt-in Live Telemetry Streamer supporting:
 * 1) ABRP (A Better Routeplanner) IGeneric EV API `/1/tlm/send`
 * 2) Local Home Assistant / Custom Webhook JSON POST endpoint
 */
class TelemetryStreamBridge {

    @Volatile
    private var lastPushMillis: Long = 0L

    suspend fun maybePublish(
        config: TelemetryBridgeConfig,
        telemetry: VehicleTelemetry,
        customPidReadings: List<CustomPidReading>,
        activeDtcs: List<String>,
        lat: Double?,
        lon: Double?,
        altitudeMeters: Double?
    ): BridgePushStatus? {
        if (!config.abrpEnabled && !config.webhookEnabled) return null
        val now = System.currentTimeMillis()
        val intervalMs = config.intervalSeconds.coerceIn(2, 60) * 1000L
        if (now - lastPushMillis < intervalMs) return null
        lastPushMillis = now

        val results = mutableListOf<String>()
        var allOk = true

        if (config.abrpEnabled && config.abrpToken.isNotBlank()) {
            val payload = buildAbrpTlmJson(telemetry, lat, lon, config.abrpCarModel)
            val res = postAbrp(config.abrpToken, payload)
            if (!res.first) allOk = false
            results.add("ABRP: ${res.second}")
        }

        if (config.webhookEnabled && config.webhookUrl.startsWith("http", ignoreCase = true)) {
            val payload = buildWebhookPayloadJson(
                telemetry = telemetry,
                customPids = customPidReadings,
                dtcs = activeDtcs,
                lat = lat,
                lon = lon,
                altitudeMeters = altitudeMeters
            )
            val res = postWebhookJson(config.webhookUrl, payload)
            if (!res.first) allOk = false
            results.add("Webhook: ${res.second}")
        }

        if (results.isEmpty()) return null
        return BridgePushStatus(
            lastAttemptMillis = now,
            lastSuccess = allOk,
            summary = results.joinToString(" • ")
        )
    }

    private suspend fun postAbrp(token: String, tlmJson: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val encodedToken = URLEncoder.encode(token, "UTF-8")
                val encodedTlm = URLEncoder.encode(tlmJson, "UTF-8")
                val url = URL("https://api.iternio.com/1/tlm/send?token=$encodedToken&tlm=$encodedTlm")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3000
                    readTimeout = 3000
                    doOutput = true
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) true to "OK ($code)" else false to "HTTP $code"
            }.getOrElse { err ->
                false to (err.message?.take(40) ?: "Network error")
            }
        }

    private suspend fun postWebhookJson(targetUrl: String, jsonBody: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL(targetUrl)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3000
                    readTimeout = 3000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(jsonBody)
                    writer.flush()
                }
                val code = conn.responseCode
                conn.disconnect()
                if (code in 200..299) true to "OK ($code)" else false to "HTTP $code"
            }.getOrElse { err ->
                false to (err.message?.take(40) ?: "Network error")
            }
        }

    companion object {
        fun buildAbrpTlmJson(
            telemetry: VehicleTelemetry,
            lat: Double?,
            lon: Double?,
            carModel: String = ""
        ): String {
            return JSONObject().apply {
                put("utc", telemetry.lastUpdatedMillis / 1000L)
                telemetry.hvSocPct?.let { put("soc", String.format(Locale.US, "%.1f", it).toDouble()) }
                telemetry.hvPowerKw?.let { put("power", String.format(Locale.US, "%.2f", it).toDouble()) }
                telemetry.speedKmh?.let { put("speed", it) }
                put("is_charging", telemetry.isCharging)
                telemetry.hvBatteryMaxTempC?.let { put("batt_temp", it) }
                telemetry.hvSohPct?.let { put("soh", it) }
                telemetry.hvVoltage?.let { put("voltage", it) }
                if (lat != null && lon != null) {
                    put("lat", lat)
                    put("lon", lon)
                }
                if (carModel.isNotBlank()) {
                    put("car_model", carModel)
                }
            }.toString()
        }

        fun buildWebhookPayloadJson(
            telemetry: VehicleTelemetry,
            customPids: List<CustomPidReading>,
            dtcs: List<String>,
            lat: Double?,
            lon: Double?,
            altitudeMeters: Double?
        ): String {
            return JSONObject().apply {
                put("source", "obd_pulse")
                put("timestampMillis", telemetry.lastUpdatedMillis)
                put("vin", telemetry.vin ?: JSONObject.NULL)
                put("vehicleType", telemetry.detectedVehicleType.name)
                telemetry.speedKmh?.let { put("speedKmh", it) }
                telemetry.rpm?.let { put("rpm", it) }
                telemetry.coolantTempC?.let { put("coolantTempC", it) }
                telemetry.batteryVoltage?.let { put("voltage12V", it) }
                telemetry.hvSocPct?.let { put("evSocPct", it) }
                telemetry.hvPowerKw?.let { put("evPowerKw", it) }
                telemetry.hvBatteryMaxTempC?.let { put("evBatteryTempC", it) }
                telemetry.hvSohPct?.let { put("evSohPct", it) }
                telemetry.activeRegenKw?.let { put("evRegenPowerKw", it) }
                if (lat != null && lon != null) {
                    put("lat", lat)
                    put("lon", lon)
                    altitudeMeters?.let { put("altitudeMeters", it) }
                }
                put("dtcs", JSONArray(dtcs))
                if (customPids.isNotEmpty()) {
                    val customObj = JSONObject()
                    customPids.forEach { reading ->
                        reading.numericValue?.let { customObj.put(reading.definition.shortName, it) }
                    }
                    put("customPids", customObj)
                }
            }.toString()
        }
    }
}
