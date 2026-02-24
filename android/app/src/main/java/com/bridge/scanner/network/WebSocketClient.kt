package com.bridge.scanner.network

import android.util.Log
import com.bridge.scanner.data.ScanResult
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class WebSocketClient {

    companion object {
        private const val TAG = "WebSocketClient"
        private const val RECONNECT_DELAY_MS = 3000L
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var serverUrl: String = ""
    private var shouldReconnect = false
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var reconnectJob: Job? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _lastAck = MutableStateFlow<String?>(null)
    val lastAck: StateFlow<String?> = _lastAck

    fun connect(ip: String, port: Int) {
        val url = "ws://$ip:$port"
        if (url == serverUrl && _connected.value) return

        disconnect()
        serverUrl = url
        shouldReconnect = true
        doConnect()
    }

    private fun doConnect() {
        if (serverUrl.isEmpty()) return

        val request = Request.Builder()
            .url(serverUrl)
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "Connected to $serverUrl")
                _connected.value = true
                reconnectJob?.cancel()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    when (json.optString("type")) {
                        "ack" -> _lastAck.value = json.optString("status", "ok")
                        "error" -> Log.e(TAG, "Server error: ${json.optString("message")}")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Parse error: ${e.message}")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Connection closed: $reason")
                _connected.value = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "Connection failed: ${t.message}")
                _connected.value = false
                scheduleReconnect()
            }
        })
    }

    fun sendScan(scan: ScanResult, scanId: Long? = null) {
        val json = JSONObject().apply {
            put("type", "scan")
            put("data", scan.data)
            put("format", scan.format)
            put("timestamp", scan.timestamp)
            if (scanId != null) put("scan_id", scanId)
        }
        webSocket?.send(json.toString())
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(RECONNECT_DELAY_MS)
            if (shouldReconnect) {
                Log.d(TAG, "Reconnecting...")
                doConnect()
            }
        }
    }

    fun disconnect() {
        shouldReconnect = false
        reconnectJob?.cancel()
        webSocket?.close(1000, "Client disconnecting")
        webSocket = null
        _connected.value = false
    }

    fun destroy() {
        disconnect()
        scope.cancel()
    }
}
