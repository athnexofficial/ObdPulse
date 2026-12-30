package com.obdpulse.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.ui.theme.AmberWarn
import com.obdpulse.app.ui.theme.CockpitBorder
import com.obdpulse.app.ui.theme.CockpitSurface
import com.obdpulse.app.ui.theme.CockpitSurfaceElevated
import com.obdpulse.app.ui.theme.CrimsonAlert
import com.obdpulse.app.ui.theme.ElectricCyan
import com.obdpulse.app.ui.theme.EmeraldOk
import com.obdpulse.app.ui.theme.TextPrimary
import com.obdpulse.app.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun RadialGauge(
    title: String,
    value: Float?,
    maxValue: Float,
    unitLabel: String,
    warningThreshold: Float? = null,
    criticalThreshold: Float? = null,
    accentColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    val safeVal = (value ?: 0f).coerceIn(0f, maxValue)
    val animatedValue by animateFloatAsState(
        targetValue = safeVal,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "gaugeAnim"
    )

    val dynamicColor = when {
        value == null -> TextSecondary
        criticalThreshold != null && safeVal >= criticalThreshold -> CrimsonAlert
        warningThreshold != null && safeVal >= warningThreshold -> AmberWarn
        else -> accentColor
    }
    val animatedColor by animateColorAsState(targetValue = dynamicColor, label = "gaugeColor")

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = CockpitSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (dynamicColor == CrimsonAlert || dynamicColor == AmberWarn) dynamicColor.copy(alpha = 0.6f) else CockpitBorder
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = size.minDimension * 0.095f
                val inset = strokePx * 0.7f
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                val topLeft = Offset(inset, inset)
                val startAngle = 135f
                val sweepTotal = 270f

                // Track background
                drawArc(
                    color = CockpitSurfaceElevated,
                    startAngle = startAngle,
                    sweepAngle = sweepTotal,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Redline / warning zone indicator arc
                if (criticalThreshold != null && maxValue > 0f) {
                    val critFraction = (criticalThreshold / maxValue).coerceIn(0f, 1f)
                    drawArc(
                        color = CrimsonAlert.copy(alpha = 0.25f),
                        startAngle = startAngle + sweepTotal * critFraction,
                        sweepAngle = sweepTotal * (1f - critFraction),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx * 0.45f, cap = StrokeCap.Butt)
                    )
                }

                // Tick marks around outer dial
                val center = Offset(size.width / 2f, size.height / 2f)
                val tickOuter = (size.minDimension / 2f) - inset - strokePx * 0.65f
                val tickInner = tickOuter - strokePx * 0.45f
                val tickCount = 8
                for (i in 0..tickCount) {
                    val deg = startAngle + (sweepTotal / tickCount) * i
                    val rad = Math.toRadians(deg.toDouble())
                    val p1 = Offset(
                        center.x + (tickInner * cos(rad)).toFloat(),
                        center.y + (tickInner * sin(rad)).toFloat()
                    )
                    val p2 = Offset(
                        center.x + (tickOuter * cos(rad)).toFloat(),
                        center.y + (tickOuter * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = TextSecondary.copy(alpha = 0.35f),
                        start = p1,
                        end = p2,
                        strokeWidth = 2f
                    )
                }

                // Active value sweep arc
                val fraction = if (maxValue > 0f) (animatedValue / maxValue).coerceIn(0f, 1f) else 0f
                if (value != null && fraction > 0.005f) {
                    drawArc(
                        color = animatedColor,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal * fraction,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title.uppercase(),
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value?.roundToInt()?.toString() ?: "--",
                    color = if (value == null) TextSecondary else TextPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = unitLabel,
                    color = animatedColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun LiveTrendChart(
    values: List<Float>,
    unitLabel: String,
    lineColor: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    val minVal = values.minOrNull() ?: 0f
    val maxVal = values.maxOrNull() ?: 1f
    val latest = values.lastOrNull()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, CockpitBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (latest != null) "Current: ${"%.1f".format(latest)} $unitLabel" else "Waiting for telemetry...",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
                if (values.isNotEmpty()) {
                    Text(
                        text = "Min ${"%.0f".format(minVal)} · Max ${"%.0f".format(maxVal)} $unitLabel",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val w = size.width
                val h = size.height

                // Horizontal reference grid lines
                for (i in 0..3) {
                    val y = h * (i / 3f)
                    drawLine(
                        color = CockpitBorder.copy(alpha = 0.6f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                if (values.size < 2) return@Canvas

                val span = (maxVal - minVal).takeIf { it > 0.001f } ?: 1f
                val paddedMin = minVal - span * 0.1f
                val paddedSpan = span * 1.2f

                val linePath = Path()
                val fillPath = Path()

                values.forEachIndexed { index, v ->
                    val x = (index.toFloat() / (values.size - 1)) * w
                    val y = h - (((v - paddedMin) / paddedSpan).coerceIn(0f, 1f) * h)
                    if (index == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (index == values.lastIndex) {
                        fillPath.lineTo(x, h)
                        fillPath.close()
                    }
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.35f),
                            lineColor.copy(alpha = 0.02f)
                        )
                    )
                )

                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 4f, cap = StrokeCap.Round)
                )

                // Highlight latest sample point
                val lastY = h - (((values.last() - paddedMin) / paddedSpan).coerceIn(0f, 1f) * h)
                drawCircle(
                    color = lineColor,
                    radius = 7f,
                    center = Offset(w, lastY)
                )
            }
        }
    }
}

@Composable
fun LiveAlertBanner(
    activeAlerts: List<LiveAlertEvent>,
    onAcknowledgeAll: () -> Unit,
    onOpenAlerts: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeAlerts.isEmpty()) return

    val topAlert = activeAlerts.first()
    val isCritical = activeAlerts.any { it.severity == AlertSeverity.CRITICAL }
    val baseColor = if (isCritical) CrimsonAlert else AmberWarn

    val pulseTransition = rememberInfiniteTransition(label = "alertPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenAlerts() },
        shape = RoundedCornerShape(16.dp),
        color = baseColor.copy(alpha = 0.16f),
        border = BorderStroke(1.5.dp, baseColor.copy(alpha = pulseAlpha))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isCritical) Icons.Filled.NotificationsActive else Icons.Filled.Warning,
                contentDescription = null,
                tint = baseColor,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeAlerts.size > 1) {
                        "${topAlert.title} (+${activeAlerts.size - 1} more)"
                    } else {
                        topAlert.title
                    },
                    color = baseColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = topAlert.message,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            TextButton(
                onClick = onAcknowledgeAll,
                colors = ButtonDefaults.textButtonColors(contentColor = baseColor)
            ) {
                Text("ACK", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun SensorMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    statusColor: Color = ElectricCyan,
    isAlerting: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CockpitSurface,
        border = BorderStroke(
            width = if (isAlerting) 1.5.dp else 1.dp,
            color = if (isAlerting) statusColor else CockpitBorder
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                color = if (isAlerting) statusColor else TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HealthDot(isHealthy: Boolean, isWarning: Boolean = false) {
    val color = when {
        !isHealthy -> CrimsonAlert
        isWarning -> AmberWarn
        else -> EmeraldOk
    }
    Canvas(modifier = Modifier.size(10.dp)) {
        drawCircle(color = color)
    }
}
