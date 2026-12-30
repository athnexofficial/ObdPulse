package com.obdpulse.app.alerts

import android.content.Context
import android.speech.tts.TextToSpeech
import com.obdpulse.app.model.AlertSeverity
import com.obdpulse.app.model.LiveAlertEvent
import java.util.Locale

/**
 * Offline Android Text-to-Speech Voice Co-Pilot so critical vehicle alerts are spoken aloud
 * while keeping eyes on the road.
 */
class VoiceAlertSpeaker(context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null

    @Volatile
    private var initialized = false

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            runCatching {
                val res = tts?.setLanguage(Locale.US)
                initialized = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(1.02f)
            }
        }
    }

    fun speakAlerts(events: List<LiveAlertEvent>) {
        if (!initialized || events.isEmpty()) return
        val top = events.maxByOrNull { it.severity == AlertSeverity.CRITICAL } ?: return
        val prefix = if (top.severity == AlertSeverity.CRITICAL) "Critical vehicle alert." else "Vehicle warning."
        val spokenText = "$prefix ${top.title}. ${top.message}"
        val queueMode = if (top.severity == AlertSeverity.CRITICAL) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        runCatching {
            tts?.speak(spokenText, queueMode, null, "obd_alert_${top.id}")
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        initialized = false
    }
}
