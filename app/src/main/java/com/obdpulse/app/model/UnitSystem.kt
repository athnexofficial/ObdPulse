package com.obdpulse.app.model

import kotlin.math.roundToInt

enum class UnitSystem(val displayName: String, val shortBadge: String) {
    METRIC("Metric (km/h, °C, kPa)", "km/h · °C"),
    IMPERIAL("Imperial (mph, °F, PSI)", "mph · °F");

    fun formatSpeed(kmh: Double?): String {
        if (kmh == null) return "--"
        val value = convertSpeed(kmh)
        return "${value.roundToInt()}"
    }

    fun convertSpeed(kmh: Double): Double = when (this) {
        METRIC -> kmh
        IMPERIAL -> kmh * 0.621371
    }

    fun speedUnit(): String = when (this) {
        METRIC -> "km/h"
        IMPERIAL -> "mph"
    }

    fun maxDisplaySpeed(): Float = when (this) {
        METRIC -> 240f
        IMPERIAL -> 150f
    }

    fun convertTemp(celsius: Double): Double = when (this) {
        METRIC -> celsius
        IMPERIAL -> (celsius * 9.0 / 5.0) + 32.0
    }

    fun formatTemp(celsius: Double?): String {
        if (celsius == null) return "--"
        return "${convertTemp(celsius).roundToInt()}${tempUnit()}"
    }

    fun tempUnit(): String = when (this) {
        METRIC -> "°C"
        IMPERIAL -> "°F"
    }

    fun convertPressure(kpa: Double): Double = when (this) {
        METRIC -> kpa
        IMPERIAL -> kpa * 0.1450377
    }

    fun formatPressure(kpa: Double?): String {
        if (kpa == null) return "--"
        val v = convertPressure(kpa)
        return when (this) {
            METRIC -> "${v.roundToInt()} kPa"
            IMPERIAL -> "${"%.1f".format(v)} PSI"
        }
    }

    fun convertMaf(gramsPerSec: Double): Double = when (this) {
        METRIC -> gramsPerSec
        IMPERIAL -> gramsPerSec * 0.132277
    }

    fun formatMaf(gramsPerSec: Double?): String {
        if (gramsPerSec == null) return "--"
        val v = convertMaf(gramsPerSec)
        return when (this) {
            METRIC -> "${"%.1f".format(v)} g/s"
            IMPERIAL -> "${"%.2f".format(v)} lb/min"
        }
    }
}
