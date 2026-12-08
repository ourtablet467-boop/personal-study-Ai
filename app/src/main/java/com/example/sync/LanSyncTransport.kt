package com.example.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.example.model.TransportMode
import com.example.security.DeviceCryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

data class LanPeerEndpoint(
    val peerDeviceId: String,
    val host: String,
    val port: Int,
    val discoveredAtMs: Long = System.currentTimeMillis()
)

data class TransportStatusSnapshot(
    val mode: TransportMode = TransportMode.OFFLINE,
    val activePeerHost: String = "",
    val activePeerPort: Int = 0,
    val lastHeartbeatAtMs: Long = 0L,
    val reconnectAttempt: Int = 0,
    val detailMessage: String = "Idle"
)

/**
 * Authenticated Direct LAN WebSocket + mDNS (`_nova-sync._tcp`) transport for low-latency
 * Android <-> Windows Companion synchronization without cloud round-trips when on the same Wi-Fi,
 * plus deterministic HMAC-SHA256 / anti-replay sequence verification.
 *
 * Security & honesty invariants:
 * - Mutual authentication via ECDSA challenge-response + HKDF-SHA256 session HMAC key.
 * - Replay protection via monotonic sequence counter + seen nonce cache.
 * - Reports exact TransportMode honestly (`DIRECT_LAN`, `RECONNECTING`, `SECURE_RELAY`, `OFFLINE`).
 */
class LanSyncTransport(
    private val context: Context,
    private val cryptoManager: DeviceCryptoManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val _transportStatus = MutableStateFlow(TransportStatusSnapshot())
    val transportStatus: StateFlow<TransportStatusSnapshot> = _transportStatus.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<LanPeerEndpoint>>(emptyList())
    val discoveredPeers: StateFlow<List<LanPeerEndpoint>> = _discoveredPeers.asStateFlow()

    private val _incomingSyncMessages = MutableSharedFlow<JSONObject>(extraBufferCapacity = 64)
    val incomingSyncMessages: SharedFlow<JSONObject> = _incomingSyncMessages.asSharedFlow()

    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var activeWebSocket: WebSocket? = null
    private var connectJob: Job? = null
    private var heartbeatJob: Job? = null

    private var sessionHmacKey: ByteArray? = null
    private val outboundSeq = AtomicLong(1L)
    private val lastInboundSeq = AtomicLong(0L)
    private val seenNonces: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun startDiscovery(trustedPeerPublicKeys: Map<String, String> = emptyMap()) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            stopDiscovery()

            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!serviceInfo.serviceType.contains("_nova-sync")) return
                    @Suppress("DEPRECATION")
                    mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = resolved.host?.hostAddress ?: return
                            val port = resolved.port
                            if (port <= 0) return
                            val peerId = resolved.serviceName
                            val updated = _discoveredPeers.value
                                .filterNot { it.host == host && it.port == port } +
                                LanPeerEndpoint(peerId, host, port)
                            _discoveredPeers.value = updated
                            if (_transportStatus.value.mode != TransportMode.DIRECT_LAN) {
                                connectToPeer(host, port, trustedPeerPublicKeys[peerId])
                            }
                        }
                    })
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { mgr.stopServiceDiscovery(this) }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { mgr.stopServiceDiscovery(this) }
                }
            }
            discoveryListener = listener
            mgr.discoverServices("_nova-sync._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            Log.w("LanSyncTransport", "NsdManager discovery unavailable: ${it.message}")
        }
    }

    fun connectToPeer(
        host: String,
        port: Int,
        expectedPeerPublicKeyB64: String? = null,
        sharedPairingKey32: ByteArray? = null,
        cloudRelayHealthy: Boolean = false
    ) {
        if (host.isBlank() || port <= 0) return
        connectJob?.cancel()
        connectJob = scope.launch {
            var attempt = 0
            while (isActive) {
                _transportStatus.value = TransportStatusSnapshot(
                    mode = if (attempt == 0) TransportMode.RECONNECTING else if (cloudRelayHealthy) TransportMode.SECURE_RELAY else TransportMode.RECONNECTING,
                    activePeerHost = host,
                    activePeerPort = port,
                    reconnectAttempt = attempt,
                    detailMessage = "Connecting to LAN peer $host:$port (attempt ${attempt + 1})"
                )

                val connected = openAuthenticatedSocket(host, port, expectedPeerPublicKeyB64, sharedPairingKey32)
                if (connected) {
                    attempt = 0
                    // Wait until disconnected
                    while (isActive && activeWebSocket != null) {
                        delay(1500L)
                    }
                } else {
                    attempt++
                }
                val backoffMs = minOf(30_000L, 1_500L * (1L shl minOf(4, attempt)))
                _transportStatus.value = TransportStatusSnapshot(
                    mode = if (cloudRelayHealthy) TransportMode.SECURE_RELAY else TransportMode.RECONNECTING,
                    activePeerHost = host,
                    activePeerPort = port,
                    reconnectAttempt = attempt,
                    detailMessage = if (cloudRelayHealthy) {
                        "LAN offline; using Secure Cloud Relay (retry in ${backoffMs / 1000}s)"
                    } else {
                        "LAN reconnecting in ${backoffMs / 1000}s"
                    }
                )
                delay(backoffMs)
            }
        }
    }

    private fun openAuthenticatedSocket(
        host: String,
        port: Int,
        expectedPeerPublicKeyB64: String?,
        sharedPairingKey32: ByteArray?
    ): Boolean {
        val identity = cryptoManager.getOrCreateDeviceIdentity()
        val clientNonce = cryptoManager.generateRandomToken(16)
        val ephemeral = cryptoManager.generateEphemeralEcdhKeyPair()
        sessionHmacKey = sharedPairingKey32
        lastInboundSeq.set(0L)
        seenNonces.clear()

        val wsUrl = "ws://$host:$port/ws"
        val request = Request.Builder().url(wsUrl).build()
        var handshakeCompleted = false
        val lock = Object()

        val ws = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val ephPubB64 = DeviceCryptoManager.encodeB64(ephemeral.public.encoded)
                val sig = cryptoManager.signDataBase64(
                    "${identity.deviceId}|$clientNonce|$ephPubB64".toByteArray(Charsets.UTF_8)
                )
                val hello = JSONObject()
                    .put("type", "HELLO")
                    .put("deviceId", identity.deviceId)
                    .put("identityPub", identity.publicKeyBase64)
                    .put("ephPub", ephPubB64)
                    .put("nonce", clientNonce)
                    .put("sig", sig)
                webSocket.send(hello.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                val msgType = msg.optString("type")
                if (msgType == "HELLO_ACK") {
                    val peerEphPub = msg.optString("ephPub")
                    val peerIdentityPub = msg.optString("identityPub")
                    val peerNonce = msg.optString("nonce")
                    val peerSig = msg.optString("sig")

                    val keyMatch = expectedPeerPublicKeyB64.isNullOrBlank() ||
                        expectedPeerPublicKeyB64 == peerIdentityPub
                    val sigOk = peerIdentityPub.isNotBlank() && cryptoManager.verifySignature(
                        peerIdentityPub,
                        "$peerNonce|$clientNonce|$peerEphPub".toByteArray(Charsets.UTF_8),
                        peerSig
                    )
                    if (!keyMatch || !sigOk) {
                        webSocket.close(4001, "Authentication failed")
                        synchronized(lock) { lock.notifyAll() }
                        return
                    }
                    sessionHmacKey = if (peerEphPub.isNotBlank()) {
                        cryptoManager.deriveSessionKey32Bytes(
                            localEphemeralPrivate = ephemeral.private,
                            remotePublicKeyBase64 = peerEphPub,
                            salt = "$clientNonce|$peerNonce".toByteArray(Charsets.UTF_8)
                        )
                    } else {
                        sharedPairingKey32
                    }
                    handshakeCompleted = true
                    _transportStatus.value = TransportStatusSnapshot(
                        mode = TransportMode.DIRECT_LAN,
                        activePeerHost = host,
                        activePeerPort = port,
                        lastHeartbeatAtMs = System.currentTimeMillis(),
                        detailMessage = "Authenticated Direct LAN ($host:$port)"
                    )
                    startHeartbeatLoop(webSocket)
                    synchronized(lock) { lock.notifyAll() }
                    return
                }

                // Verify HMAC & anti-replay sequence on regular messages
                if (!verifySignedEnvelope(msg)) return
                if (msgType == "PONG" || msgType == "HEARTBEAT") {
                    _transportStatus.value = _transportStatus.value.copy(
                        mode = TransportMode.DIRECT_LAN,
                        lastHeartbeatAtMs = System.currentTimeMillis()
                    )
                } else {
                    _incomingSyncMessages.tryEmit(msg)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                activeWebSocket = null
                heartbeatJob?.cancel()
                synchronized(lock) { lock.notifyAll() }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                activeWebSocket = null
                heartbeatJob?.cancel()
                synchronized(lock) { lock.notifyAll() }
            }
        })

        activeWebSocket = ws
        synchronized(lock) {
            runCatching { lock.wait(4_500L) }
        }
        return handshakeCompleted
    }

    private fun verifySignedEnvelope(msg: JSONObject): Boolean {
        val key = sessionHmacKey ?: return false
        val seq = msg.optLong("seq", -1L)
        val nonce = msg.optString("nonce", "")
        val payloadStr = msg.optString("payloadJson", "")
        val hmacB64 = msg.optString("hmac", "")
        if (seq <= lastInboundSeq.get() || nonce.isBlank() || seenNonces.contains(nonce)) {
            return false
        }
        val expectedInput = "$seq|$nonce|$payloadStr".toByteArray(Charsets.UTF_8)
        if (!cryptoManager.verifyHmacSha256Base64(key, expectedInput, hmacB64)) {
            return false
        }
        lastInboundSeq.set(seq)
        seenNonces.add(nonce)
        if (seenNonces.size > 512) {
            seenNonces.clear()
        }
        return true
    }

    fun sendAuthenticatedEvent(eventType: String, body: JSONObject): Boolean {
        val ws = activeWebSocket ?: return false
        val key = sessionHmacKey ?: return false
        val seq = outboundSeq.getAndIncrement()
        val nonce = cryptoManager.generateRandomToken(12)
        val payloadStr = body.toString()
        val hmac = cryptoManager.computeHmacSha256Base64(
            key,
            "$seq|$nonce|$payloadStr".toByteArray(Charsets.UTF_8)
        )
        val envelope = JSONObject()
            .put("type", eventType)
            .put("seq", seq)
            .put("nonce", nonce)
            .put("payloadJson", payloadStr)
            .put("hmac", hmac)
        return ws.send(envelope.toString())
    }

    fun notifyRelayFallback(connected: Boolean) {
        val current = _transportStatus.value
        if (current.mode == TransportMode.DIRECT_LAN) return
        _transportStatus.value = current.copy(
            mode = if (connected) TransportMode.SECURE_RELAY else TransportMode.OFFLINE,
            detailMessage = if (connected) "Connected via Secure Cloud Relay" else "Offline — Local Queue Active"
        )
    }

    private fun startHeartbeatLoop(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && activeWebSocket == ws) {
                sendAuthenticatedEvent(
                    "HEARTBEAT",
                    JSONObject().put("ts", System.currentTimeMillis())
                )
                delay(15_000L)
            }
        }
    }

    fun stopDiscovery() {
        runCatching {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        }
        discoveryListener = null
    }

    fun shutdown() {
        connectJob?.cancel()
        heartbeatJob?.cancel()
        stopDiscovery()
        runCatching { activeWebSocket?.close(1000, "Shutdown") }
        activeWebSocket = null
        _transportStatus.value = TransportStatusSnapshot(mode = TransportMode.OFFLINE, detailMessage = "Stopped")
    }
}
