package com.obdpulse.app.obd.analytics

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat

data class GpsSnapshot(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timestampMillis: Long
)

/**
 * Opt-in GPS + altitude tracker for Trip Route mapping and .GPX track export.
 * Only registers Android LocationManager updates when the user explicitly toggles GPS Route Logging ON
 * and grants location permission.
 */
class TripLocationTracker(private val context: Context) {

    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    @Volatile
    private var latest: GpsSnapshot? = null

    @Volatile
    private var started = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            latest = GpsSnapshot(
                latitude = location.latitude,
                longitude = location.longitude,
                altitudeMeters = if (location.hasAltitude()) location.altitude else null,
                timestampMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        }

        @Deprecated("Deprecated in Android API")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (started || !hasLocationPermission()) return
        val lm = locationManager ?: return
        runCatching {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER
            ).filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

            providers.forEach { provider ->
                lm.getLastKnownLocation(provider)?.let { loc ->
                    if (latest == null) {
                        latest = GpsSnapshot(
                            latitude = loc.latitude,
                            longitude = loc.longitude,
                            altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
                            timestampMillis = loc.time.takeIf { it > 0L } ?: System.currentTimeMillis()
                        )
                    }
                }
                lm.requestLocationUpdates(provider, 2000L, 5f, listener, Looper.getMainLooper())
            }
            if (providers.isNotEmpty()) {
                started = true
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        if (!started) return
        started = false
        runCatching { locationManager?.removeUpdates(listener) }
        latest = null
    }

    fun currentSnapshot(): GpsSnapshot? {
        if (!started) return null
        val snap = latest ?: return null
        // Expire stale fixes older than 60s
        if (System.currentTimeMillis() - snap.timestampMillis > 60_000L) return null
        return snap
    }
}
