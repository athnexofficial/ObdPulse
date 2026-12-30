package com.obdpulse.app.alerts

import com.obdpulse.app.model.AlertRule
import com.obdpulse.app.model.AlertRuleType
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import com.obdpulse.app.model.UnitSystem
import com.obdpulse.app.model.VehicleTelemetry
import java.util.UUID
import kotlin.math.roundToInt

data class AlertEvaluationResult(
    val newlyTriggered: List<LiveAlertEvent>,
    val activeAlerts: List<LiveAlertEvent>,
    val history: List<LiveAlertEvent>
)

class LiveAlertEvaluator {

    private val activeByRule = mutableMapOf<AlertRuleType, LiveAlertEvent>()
    private val lastNotifyTimeByRule = mutableMapOf<AlertRuleType, Long>()
    private val historyList = mutableListOf<LiveAlertEvent>()

    private var prevMilOn = false
    private var prevDtcCount = 0

    fun resetSession() {
        activeByRule.clear()
        lastNotifyTimeByRule.clear()
        prevMilOn = false
        prevDtcCount = 0
    }

    fun seedSavedHistory(savedHistory: List<LiveAlertEvent>) {
        historyList.clear()
        historyList.addAll(
            savedHistory
                .map { it.copy(isActive = false) }
                .take(100)
        )
    }

    fun resolveAllActive(nowMillis: Long = System.currentTimeMillis()): List<LiveAlertEvent> {
        activeByRule.keys.toList().forEach { ruleType ->
            resolveRuleIfActive(ruleType, nowMillis)
        }
        return historyList.toList()
    }

    fun clearHistory() {
        historyList.removeAll { !it.isActive }
    }

    fun acknowledgeAll() {
        activeByRule.keys.toList().forEach { key ->
            val current = activeByRule[key] ?: return@forEach
            val updated = current.copy(acknowledged = true)
            activeByRule[key] = updated
            replaceInHistory(updated)
        }
    }

    fun acknowledge(alertId: String) {
        activeByRule.entries.firstOrNull { it.value.id == alertId }?.let { (key, event) ->
            val updated = event.copy(acknowledged = true)
            activeByRule[key] = updated
            replaceInHistory(updated)
        }
    }

    fun triggerConnectionLost(
        rules: List<AlertRule>,
        deviceLabel: String,
        nowMillis: Long = System.currentTimeMillis()
    ): AlertEvaluationResult {
        val rule = rules.firstOrNull { it.type == AlertRuleType.CONNECTION_LOST }
        if (rule == null || !rule.enabled) {
            return snapshot(emptyList())
        }
        val event = LiveAlertEvent(
            id = UUID.randomUUID().toString(),
            ruleType = AlertRuleType.CONNECTION_LOST,
            title = "OBD-II Adapter Disconnected",
            message = "Lost live telemetry link to $deviceLabel while monitoring.",
            severity = AlertSeverity.WARNING,
            currentValueLabel = "Offline",
            thresholdLabel = "Connected",
            timestampMillis = nowMillis,
            acknowledged = false,
            isActive = true
        )
        activeByRule[AlertRuleType.CONNECTION_LOST] = event
        historyList.add(0, event)
        trimHistory()
        return snapshot(listOf(event))
    }

    fun evaluate(
        telemetry: VehicleTelemetry,
        rules: List<AlertRule>,
        unitSystem: UnitSystem,
        discoveredDtcCodes: List<String> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): AlertEvaluationResult {
        val newlyTriggered = mutableListOf<LiveAlertEvent>()
        val ruleMap = rules.associateBy { it.type }

        resolveRuleIfActive(AlertRuleType.CONNECTION_LOST, nowMillis)

        ruleMap[AlertRuleType.COOLANT_OVERHEAT]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.coolantTempC,
                hysteresis = 2.0,
                formatValue = { unitSystem.formatTemp(it) },
                buildMessage = { sev, valStr, thrStr ->
                    if (sev == AlertSeverity.CRITICAL) {
                        "CRITICAL: Engine coolant reached $valStr (limit $thrStr). Pull over safely and check cooling system!"
                    } else {
                        "Coolant temperature elevated at $valStr (warning $thrStr)."
                    }
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.LOW_BATTERY]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.batteryVoltage,
                hysteresis = 0.2,
                formatValue = { "${"%.1f".format(it)} V" },
                buildMessage = { sev, valStr, thrStr ->
                    if (sev == AlertSeverity.CRITICAL) {
                        "CRITICAL: System voltage dropped to $valStr (limit $thrStr). Alternator or battery may fail soon."
                    } else {
                        "Low battery / charging voltage at $valStr (threshold $thrStr)."
                    }
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.OVERVOLTAGE]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.batteryVoltage,
                hysteresis = 0.2,
                formatValue = { "${"%.1f".format(it)} V" },
                buildMessage = { _, valStr, thrStr ->
                    "High charging voltage detected at $valStr (limit $thrStr). Check alternator regulator."
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.HIGH_RPM]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.rpm,
                hysteresis = 250.0,
                formatValue = { "${it.roundToInt()} RPM" },
                buildMessage = { sev, valStr, thrStr ->
                    if (sev == AlertSeverity.CRITICAL) {
                        "Redline alert: Engine speed at $valStr (critical $thrStr)!"
                    } else {
                        "High engine RPM at $valStr (warning $thrStr)."
                    }
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.OVERSPEED]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.speedKmh,
                hysteresis = 4.0,
                formatValue = { "${unitSystem.formatSpeed(it)} ${unitSystem.speedUnit()}" },
                buildMessage = { _, valStr, thrStr ->
                    "Speed alert: Driving at $valStr (limit $thrStr)."
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.HIGH_ENGINE_LOAD]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.engineLoadPct,
                hysteresis = 4.0,
                formatValue = { "${it.roundToInt()}%" },
                buildMessage = { _, valStr, thrStr ->
                    "Sustained high engine load at $valStr (limit $thrStr)."
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.LOW_FUEL]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.fuelLevelPct,
                hysteresis = 2.0,
                formatValue = { "${it.roundToInt()}%" },
                buildMessage = { sev, valStr, thrStr ->
                    if (sev == AlertSeverity.CRITICAL) {
                        "Critically low fuel remaining ($valStr, limit $thrStr). Refuel immediately."
                    } else {
                        "Fuel tank level low at $valStr (warning $thrStr)."
                    }
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.HIGH_OIL_TEMP]?.let { rule ->
            evaluateNumericRule(
                rule = rule,
                value = telemetry.oilTempC,
                hysteresis = 2.5,
                formatValue = { unitSystem.formatTemp(it) },
                buildMessage = { _, valStr, thrStr ->
                    "Engine oil temperature high at $valStr (limit $thrStr)."
                },
                nowMillis = nowMillis,
                newlyTriggered = newlyTriggered
            )
        }

        ruleMap[AlertRuleType.CHECK_ENGINE_DTC]?.let { rule ->
            if (!rule.enabled) {
                resolveRuleIfActive(AlertRuleType.CHECK_ENGINE_DTC, nowMillis)
            } else {
                val hasFault = telemetry.milOn || telemetry.ecuDtcCount > 0 || discoveredDtcCodes.isNotEmpty()
                if (hasFault) {
                    val isNewTrigger = (!prevMilOn && telemetry.milOn) ||
                        (telemetry.ecuDtcCount > prevDtcCount) ||
                        (AlertRuleType.CHECK_ENGINE_DTC !in activeByRule)

                    val codesText = if (discoveredDtcCodes.isNotEmpty()) {
                        discoveredDtcCodes.joinToString(", ")
                    } else {
                        "${telemetry.ecuDtcCount.coerceAtLeast(1)} fault code(s)"
                    }
                    val existing = activeByRule[AlertRuleType.CHECK_ENGINE_DTC]
                    if (isNewTrigger) {
                        val event = LiveAlertEvent(
                            id = UUID.randomUUID().toString(),
                            ruleType = AlertRuleType.CHECK_ENGINE_DTC,
                            title = "Check Engine Alert ($codesText)",
                            message = "Live fault detected during drive: $codesText. Open Diagnostics for details.",
                            severity = AlertSeverity.CRITICAL,
                            currentValueLabel = codesText,
                            thresholdLabel = "0 faults",
                            timestampMillis = nowMillis,
                            acknowledged = false,
                            isActive = true
                        )
                        activeByRule[AlertRuleType.CHECK_ENGINE_DTC] = event
                        historyList.add(0, event)
                        trimHistory()
                        lastNotifyTimeByRule[AlertRuleType.CHECK_ENGINE_DTC] = nowMillis
                        newlyTriggered += event
                    } else if (existing != null && existing.currentValueLabel != codesText) {
                        val updated = existing.copy(
                            title = "Check Engine Alert ($codesText)",
                            message = "Active fault code(s): $codesText.",
                            currentValueLabel = codesText
                        )
                        activeByRule[AlertRuleType.CHECK_ENGINE_DTC] = updated
                        replaceInHistory(updated)
                    }
                } else {
                    resolveRuleIfActive(AlertRuleType.CHECK_ENGINE_DTC, nowMillis)
                }
            }
        }

        prevMilOn = telemetry.milOn
        prevDtcCount = telemetry.ecuDtcCount

        return snapshot(newlyTriggered)
    }

    private fun evaluateNumericRule(
        rule: AlertRule,
        value: Double?,
        hysteresis: Double,
        formatValue: (Double) -> String,
        buildMessage: (AlertSeverity, String, String) -> String,
        nowMillis: Long,
        newlyTriggered: MutableList<LiveAlertEvent>
    ) {
        if (!rule.enabled || value == null) {
            if (!rule.enabled) resolveRuleIfActive(rule.type, nowMillis)
            return
        }

        val severity = if (rule.type.isLessThanRule) {
            when {
                value <= rule.criticalThreshold -> AlertSeverity.CRITICAL
                value <= rule.warningThreshold -> AlertSeverity.WARNING
                else -> null
            }
        } else {
            when {
                value >= rule.criticalThreshold -> AlertSeverity.CRITICAL
                value >= rule.warningThreshold -> AlertSeverity.WARNING
                else -> null
            }
        }

        val existing = activeByRule[rule.type]

        if (severity == null) {
            if (existing != null) {
                val recovered = if (rule.type.isLessThanRule) {
                    value >= (rule.warningThreshold + hysteresis)
                } else {
                    value <= (rule.warningThreshold - hysteresis)
                }
                if (recovered) {
                    resolveRuleIfActive(rule.type, nowMillis)
                }
            }
            return
        }

        val valStr = formatValue(value)
        val thrValue = if (severity == AlertSeverity.CRITICAL) rule.criticalThreshold else rule.warningThreshold
        val thrStr = formatValue(thrValue)
        val message = buildMessage(severity, valStr, thrStr)

        if (existing == null) {
            val lastNotified = lastNotifyTimeByRule[rule.type]
            val cooldownElapsed = lastNotified == null || (nowMillis - lastNotified) >= (rule.cooldownSeconds * 1000L)
            val event = LiveAlertEvent(
                id = UUID.randomUUID().toString(),
                ruleType = rule.type,
                title = rule.type.title,
                message = message,
                severity = severity,
                currentValueLabel = valStr,
                thresholdLabel = thrStr,
                timestampMillis = nowMillis,
                acknowledged = false,
                isActive = true
            )
            activeByRule[rule.type] = event
            historyList.add(0, event)
            trimHistory()
            if (cooldownElapsed) {
                lastNotifyTimeByRule[rule.type] = nowMillis
                newlyTriggered += event
            }
        } else {
            val escalated = severity == AlertSeverity.CRITICAL && existing.severity == AlertSeverity.WARNING
            val updated = existing.copy(
                severity = if (escalated) AlertSeverity.CRITICAL else existing.severity,
                message = message,
                currentValueLabel = valStr,
                thresholdLabel = thrStr,
                acknowledged = if (escalated) false else existing.acknowledged
            )
            activeByRule[rule.type] = updated
            replaceInHistory(updated)
            if (escalated) {
                lastNotifyTimeByRule[rule.type] = nowMillis
                newlyTriggered += updated
            }
        }
    }

    private fun resolveRuleIfActive(ruleType: AlertRuleType, nowMillis: Long) {
        val active = activeByRule.remove(ruleType) ?: return
        val resolved = active.copy(isActive = false, resolvedAtMillis = nowMillis)
        replaceInHistory(resolved)
    }

    private fun replaceInHistory(updated: LiveAlertEvent) {
        val idx = historyList.indexOfFirst { it.id == updated.id }
        if (idx >= 0) {
            historyList[idx] = updated
        }
    }

    private fun trimHistory() {
        while (historyList.size > 100) {
            historyList.removeAt(historyList.lastIndex)
        }
    }

    private fun snapshot(newlyTriggered: List<LiveAlertEvent>): AlertEvaluationResult {
        val active = activeByRule.values.sortedWith(
            compareByDescending<LiveAlertEvent> { it.severity == AlertSeverity.CRITICAL }
                .thenByDescending { it.timestampMillis }
        )
        return AlertEvaluationResult(
            newlyTriggered = newlyTriggered,
            activeAlerts = active,
            history = historyList.toList()
        )
    }
}
