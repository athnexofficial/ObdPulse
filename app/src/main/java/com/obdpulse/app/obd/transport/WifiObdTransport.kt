package com.obdpulse.app.obd.transport

import com.obdpulse.app.model.AdapterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

class WifiObdTransport(
    private val host: String,
    private val port: Int
) : ObdTransport {

    override val adapterType: AdapterType = AdapterType.WIFI
    override val deviceLabel: String = "Wi-Fi $host:$port"

    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override suspend fun connect() = withContext(Dispatchers.IO) {
        disconnectInternal()
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(host.trim(), port), 4500)
        s.soTimeout = 3000
        socket = s
        input = s.getInputStream()
        output = s.getOutputStream()
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    private fun disconnectInternal() {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }

    override fun isConnected(): Boolean = socket?.let { it.isConnected && !it.isClosed } == true

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val sock = socket ?: throw IOException("Wi-Fi socket is not connected")
        val out = output ?: throw IOException("Wi-Fi output stream unavailable")
        val inp = input ?: throw IOException("Wi-Fi input stream unavailable")

        sock.soTimeout = timeoutMs.toInt().coerceAtLeast(500)
        // Drain any stale bytes
        while (inp.available() > 0) {
            inp.read()
        }

        val payload = "${command.trim()}\r".toByteArray(StandardCharsets.US_ASCII)
        out.write(payload)
        out.flush()

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val byteRead = inp.read()
            if (byteRead == -1) {
                throw IOException("Wi-Fi OBD connection closed by adapter")
            }
            val ch = byteRead.toChar()
            if (ch == '>') {
                break
            }
            sb.append(ch)
        }
        sb.toString()
    }
}
