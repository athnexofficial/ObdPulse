package com.obdpulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.DriveMetricsState
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.ResolvedVehicleType
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import kotlin.math.roundToInt

/**
 * High-contrast Windshield Heads-Up Display (HUD) mode.
 * Supports one-tap horizontal mirroring (`scaleX = -1f`) so placing the phone flat
 * on the dashboard at night reflects telemetry upright on the car windshield.
 */
@Composable
fun HudScreen(
    telemetry: VehicleTelemetry,
    driveMetrics: DriveMetricsState,
    activeAlerts: List<LiveAlertEvent>,
    unitSystem: UnitSystem,
    onExitHud: () -> Unit
) {
    var mirrored by remember { mutableStateOf(false) }
    var useAmberTheme by remember { mutableStateOf(false) }

    val primaryNeon = when {
        activeAlerts.any { it.severity == AlertSeverity.CRITICAL } -> CrimsonAlert
        useAmberTheme -> AmberWarn
        else -> ElectricCyan
    }
    val secondaryNeon = if (useAmberTheme) AmberWarn else EmeraldOk
    val isEv = telemetry.detectedVehicleType == ResolvedVehicleType.EV

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Mirrored Telemetry Display Canvas
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = if (mirrored) -1f else 1f
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (activeAlerts.isNotEmpty()) {
                val top = activeAlerts.first()
                val alertColor = if (top.severity == AlertSeverity.CRITICAL) CrimsonAlert else AmberWarn
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = alertColor.copy(alpha = 0.22f),
                    border = BorderStroke(2.dp, alertColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = alertColor, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${top.title.uppercase()} · ${top.currentValueLabel}",
                            color = alertColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Text(
                    text = "${telemetry.detectedVehicleType.badge} HUD · HEALTH ${driveMetrics.healthScore}/100 · ECO ${driveMetrics.ecoScore}",
                    color = secondaryNeon.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }

            // Giant Speed Readout
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = unitSystem.formatSpeed(telemetry.speedKmh),
                    color = primaryNeon,
                    fontSize = 108.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 108.sp
                )
                Text(
                    text = unitSystem.speedUnit().uppercase(),
                    color = primaryNeon.copy(alpha = 0.8f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
            }

            // Power / RPM Bar
            Column(
                modifier = Modifier.fillMaxWidth(0.9f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEv) {
                    val soc = (telemetry.hvSocPct ?: 0.0).toFloat()
                    val kw = telemetry.hvPowerKw
                    val regenCoaching = driveMetrics.regenCoaching
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "SOC ${telemetry.hvSocPct?.roundToInt() ?: "--"}%",
                            color = secondaryNeon,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = kw?.let {
                                val tag = if (it < -0.5 && !telemetry.isCharging) "REGEN" else if (telemetry.isCharging) "CHG" else "DRAW"
                                "$tag ${"%+.1f".format(it)} kW"
                            } ?: "-- kW",
                            color = if ((kw ?: 0.0) < -0.5) EmeraldOk else primaryNeon,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (soc / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        color = if (soc < 15f) CrimsonAlert else secondaryNeon,
                        trackColor = Color(0xFF1A222F)
                    )
                    if (regenCoaching != null) {
                        Text(
                            text = "${regenCoaching.selectedLevel.shortLabel.uppercase()} · REGEN +${"%.2f".format(regenCoaching.regenRecoveredKwh)} KWH · TIP: ${regenCoaching.recommendedLevel.shortLabel.uppercase()}",
                            color = EmeraldOk.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    val rpm = (telemetry.rpm ?: 0.0).toFloat()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${telemetry.rpm?.roundToInt() ?: "--"} RPM",
                            color = primaryNeon,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        if (telemetry.detectedVehicleType == ResolvedVehicleType.HYBRID && telemetry.hvSocPct != null) {
                            Text(
                                text = "HV ${telemetry.hvSocPct.roundToInt()}%",
                                color = secondaryNeon,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            Text(
                                text = driveMetrics.instantEfficiencyLabel,
                                color = secondaryNeon,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (rpm / 7500f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        color = if (rpm >= 6000f) CrimsonAlert else primaryNeon,
                        trackColor = Color(0xFF1A222F)
                    )
                }
            }

            // Bottom Secondary HUD Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HudMiniMetric(
                    label = if (isEv) "PACK TEMP" else "COOLANT",
                    value = if (isEv) unitSystem.formatTemp(telemetry.hvBatteryMaxTempC) else unitSystem.formatTemp(telemetry.coolantTempC),
                    color = primaryNeon
                )
                HudMiniMetric(
                    label = "12V AUX",
                    value = telemetry.batteryVoltage?.let { "${"%.1f".format(it)}V" } ?: "--",
                    color = secondaryNeon
                )
                HudMiniMetric(
                    label = if (isEv) "RANGE" else "ECONOMY",
                    value = if (isEv) unitSystem.formatDistance(telemetry.estimatedRangeKm) else driveMetrics.tripAvgEfficiencyLabel,
                    color = primaryNeon
                )
            }
        }

        // Un-mirrored Controls Bar so driver can always read/tap buttons cleanly
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { mirrored = !mirrored },
                border = BorderStroke(1.dp, primaryNeon),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Flip, contentDescription = null, tint = primaryNeon, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (mirrored) "Un-Mirror" else "Mirror Glass", color = primaryNeon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { useAmberTheme = !useAmberTheme },
                border = BorderStroke(1.dp, secondaryNeon),
                modifier = Modifier.weight(0.8f)
            ) {
                Text(if (useAmberTheme) "Cyan" else "Amber", color = secondaryNeon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onExitHud,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2A3A), contentColor = Color.White),
                modifier = Modifier.weight(0.9f)
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Exit HUD", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HudMiniMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = color.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = value,
            color = color,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
