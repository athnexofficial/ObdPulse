package com.obdpulse.app.obd.transport

import com.obdpulse.app.model.AdapterType

interface ObdTransport {
    val adapterType: AdapterType
    val deviceLabel: String
    suspend fun connect()
    suspend fun disconnect()
    suspend fun sendCommand(command: String, timeoutMs: Long = 3000L): String
    fun isConnected(): Boolean
}
