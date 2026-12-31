package com.obdpulse.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.TripSessionRecord
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBackground
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Pure Canvas GPS Route Path + Elevation Profile card for opt-in recorded trips (zero external map SDK needed).
 */
@Composable
fun GpsRouteAndElevationCard(
    trip: TripSessionRecord,
    unitSystem: UnitSystem
) {
    val gpsPoints = remember(trip.samples) {
        trip.samples.mapNotNull { s ->
            val lat = s.latitude
            val lon = s.longitude
            if (lat != null && lon != null) Triple(lat, lon, s.altitudeMeters) else null
        }
    }
    if (gpsPoints.size < 2) return

    val elevations = remember(gpsPoints) {
        gpsPoints.mapNotNull { it.third }
    }

    val elevText = trip.elevationGainMeters?.let { gainM ->
        if (unitSystem == UnitSystem.IMPERIAL) {
            "+${(gainM * 3.28084).roundToInt()} ft"
        } else {
            "+${gainM.roundToInt()} m"
        }
    } ?: "--"

    val gpsDistText = trip.gpsDistanceKm?.let { unitSystem.formatDistance(it) } ?: "--"

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Terrain, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "GPS ROUTE & ELEVATION TRACE",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
                Text(
                    text = "${gpsPoints.size} pts",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = CockpitBackground
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("GPS Distance", color = TextSecondary, fontSize = 11.sp)
                        Text(gpsDistText, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = CockpitBackground
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Elevation Gain", color = TextSecondary, fontSize = 11.sp)
                        Text(elevText, color = EmeraldOk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CockpitBackground,
                border = BorderStroke(1.dp, CockpitBorder)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .padding(14.dp)
                ) {
                    val avgLatRad = Math.toRadians(gpsPoints.map { it.first }.average())
                    val lonScale = cos(avgLatRad).coerceAtLeast(0.1)
                    val xs = gpsPoints.map { it.second * lonScale }
                    val ys = gpsPoints.map { it.first }

                    val minX = xs.minOrNull() ?: 0.0
                    val maxX = xs.maxOrNull() ?: 0.0
                    val minY = ys.minOrNull() ?: 0.0
                    val maxY = ys.maxOrNull() ?: 0.0

                    val spanX = (maxX - minX).coerceAtLeast(1e-5)
                    val spanY = (maxY - minY).coerceAtLeast(1e-5)
                    val scale = minOf(size.width / spanX.toFloat(), size.height / spanY.toFloat())
                    val xPad = (size.width - (spanX.toFloat() * scale)) / 2f
                    val yPad = (size.height - (spanY.toFloat() * scale)) / 2f

                    val pts = gpsPoints.indices.map { i ->
                        val px = xPad + ((xs[i] - minX).toFloat() * scale)
                        val py = size.height - yPad - ((ys[i] - minY).toFloat() * scale)
                        Offset(px, py)
                    }

                    val path = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path = path,
                        color = ElectricCyan,
                        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawCircle(color = EmeraldOk, radius = 8f, center = pts.first())
                    drawCircle(color = AmberWarn, radius = 8f, center = pts.last())
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("● Start", color = EmeraldOk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text("● End", color = AmberWarn, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            if (elevations.size >= 2) {
                val minEl = elevations.minOrNull() ?: 0.0
                val maxEl = elevations.maxOrNull() ?: 0.0
                Text(
                    text = String.format(
                        Locale.US,
                        "ALTITUDE PROFILE (%.0f .. %.0f m)",
                        minEl,
                        maxEl
                    ),
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                LiveTrendChart(
                    values = elevations.map {
                        if (unitSystem == UnitSystem.IMPERIAL) (it * 3.28084).toFloat() else it.toFloat()
                    },
                    unitLabel = if (unitSystem == UnitSystem.IMPERIAL) "ft" else "m",
                    lineColor = EmeraldOk,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
