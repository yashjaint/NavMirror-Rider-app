package com.navmirror.app.data.mirror

import android.os.Build
import com.navmirror.domain.mirror.MirrorProtocolCodec
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.MirrorEnvelope
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.repository.MirrorTransport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full-duplex WebSocket implementation of [MirrorTransport] supporting both:
 * - Primary Client mode (OkHttp WebSocket + NSD discovery + 2s PING/PONG heartbeat)
 * - Secondary Host mode (Java-WebSocket server + NSD advertisement + watchdog)
 */
@Singleton
class WebSocketMirrorTransport @Inject constructor(
    private val nsdDiscovery: DisplayDiscoveryBridge,
    private val codec: MirrorProtocolCodec,
) : MirrorTransport {

    private var deviceNameProvider: () -> String = { NsdDisplayDiscovery.defaultDeviceName() }

    internal constructor(
        nsdDiscovery: DisplayDiscoveryBridge,
        codec: MirrorProtocolCodec,
        deviceNameProvider: () -> String,
    ) : this(nsdDiscovery, codec) {
        this.deviceNameProvider = deviceNameProvider
    }

    private val transportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    override val discoveredDisplays: StateFlow<List<DisplayInfo>> = nsdDiscovery.discoveredDisplays

    private val _incomingMessages = MutableSharedFlow<MirrorEnvelope>(extraBufferCapacity = 64)
    override val incomingMessages: Flow<MirrorEnvelope> = _incomingMessages.asSharedFlow()

    private val _hostingEndpoint = MutableStateFlow<DisplayInfo?>(null)
    override val hostingEndpoint: StateFlow<DisplayInfo?> = _hostingEndpoint.asStateFlow()

    private var activeClientSocket: WebSocket? = null
    private var serverInstance: EmbeddedMirrorServer? = null
    private var activeServerClient: org.java_websocket.WebSocket? = null

    private var heartbeatJob: Job? = null
    private var watchdogJob: Job? = null
    @Volatile
    private var lastActivityMs: Long = 0L

    private var hostedDisplayName: String = "Vehicle Cluster"
    private var hostedWidthPx: Int = 0
    private var hostedHeightPx: Int = 0

    override fun startDiscovery() {
        if (_connectionState.value is ConnectionState.Disconnected) {
            _connectionState.value = ConnectionState.Discovering
        }
        nsdDiscovery.startDiscovery()
    }

    override fun stopDiscovery() {
        nsdDiscovery.stopDiscovery()
        if (_connectionState.value is ConnectionState.Discovering) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    override suspend fun connectToDisplay(display: DisplayInfo): Result<Unit> =
        withContext(Dispatchers.IO) {
            closeClientResources()
            nsdDiscovery.stopDiscovery()
            _connectionState.value = ConnectionState.Connecting(display.name)

            val handshakeDeferred = CompletableDeferred<Result<DisplayInfo>>()
            val url = "ws://${display.host}:${display.port}"
            val request = Request.Builder().url(url).build()

            val socket = okHttpClient.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        lastActivityMs = System.currentTimeMillis()
                        val hello = codec.encode(
                            MirrorMessage.Hello(deviceName = deviceNameProvider()),
                        )
                        webSocket.send(hello)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        lastActivityMs = System.currentTimeMillis()
                        val envelope = codec.decode(text).getOrNull() ?: return
                        when (val msg = envelope.payload) {
                            is MirrorMessage.Welcome -> {
                                val confirmed = display.copy(
                                    name = msg.displayName.ifBlank { display.name },
                                    widthPx = msg.widthPx,
                                    heightPx = msg.heightPx,
                                )
                                if (!handshakeDeferred.isCompleted) {
                                    handshakeDeferred.complete(Result.success(confirmed))
                                }
                            }
                            is MirrorMessage.Pong -> Unit
                            is MirrorMessage.Ping -> {
                                webSocket.send(codec.encode(MirrorMessage.Pong(msg.sentAtMs)))
                            }
                            is MirrorMessage.Disconnect -> {
                                _incomingMessages.tryEmit(envelope)
                                handleClientTerminated(msg.reason)
                            }
                            else -> {
                                _incomingMessages.tryEmit(envelope)
                            }
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(1000, null)
                        handleClientTerminated(reason.ifBlank { "Display closed connection" })
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        handleClientTerminated(reason.ifBlank { "Connection closed" })
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        val msg = t.message ?: "Unable to reach ${display.host}:${display.port}"
                        if (!handshakeDeferred.isCompleted) {
                            handshakeDeferred.complete(Result.failure(IllegalStateException(msg, t)))
                        }
                        handleClientTerminated(msg, isError = true)
                    }
                },
            )

            activeClientSocket = socket

            return@withContext try {
                val confirmedResult = withTimeout(HANDSHAKE_TIMEOUT_MS) {
                    handshakeDeferred.await()
                }
                confirmedResult.onSuccess { confirmedDisplay ->
                    _connectionState.value = ConnectionState.Connected(confirmedDisplay)
                    startClientHeartbeat()
                }.onFailure { err ->
                    closeClientResources()
                    _connectionState.value = ConnectionState.Error(
                        err.message ?: "Handshake timed out",
                    )
                }
                confirmedResult.map { }
            } catch (e: Exception) {
                closeClientResources()
                val errMsg = "Timed out connecting to ${display.host}:${display.port}"
                _connectionState.value = ConnectionState.Error(errMsg)
                Result.failure(IllegalStateException(errMsg, e))
            }
        }

    override suspend fun startHosting(
        displayName: String,
        port: Int,
        widthPx: Int,
        heightPx: Int,
    ): Result<DisplayInfo> = withContext(Dispatchers.IO) {
        stopHosting()
        hostedDisplayName = displayName
        hostedWidthPx = widthPx
        hostedHeightPx = heightPx

        return@withContext runCatching {
            val server = startServerWithFallback(port)
            serverInstance = server
            val boundPort = server.port
            val localIp = resolveLocalIpv4Address() ?: "127.0.0.1"
            val endpoint = DisplayInfo(
                id = "host_$boundPort",
                name = displayName,
                host = localIp,
                port = boundPort,
                widthPx = widthPx,
                heightPx = heightPx,
            )
            _hostingEndpoint.value = endpoint
            nsdDiscovery.registerService(displayName, boundPort, widthPx, heightPx)
            endpoint
        }
    }

    private suspend fun startServerWithFallback(preferredPort: Int): EmbeddedMirrorServer {
        val firstTry = EmbeddedMirrorServer(preferredPort)
        val startedPreferred = firstTry.startAndAwait()
        if (startedPreferred.isSuccess) return firstTry

        firstTry.stopSafely()
        val fallback = EmbeddedMirrorServer(0)
        fallback.startAndAwait().getOrThrow()
        return fallback
    }

    override fun stopHosting() {
        watchdogJob?.cancel()
        watchdogJob = null
        nsdDiscovery.unregisterService()
        runCatching { activeServerClient?.close(1000, "Host stopped") }
        activeServerClient = null
        serverInstance?.stopSafely()
        serverInstance = null
        _hostingEndpoint.value = null
        _connectionState.value = ConnectionState.Disconnected
    }

    override suspend fun send(message: MirrorMessage): Result<Unit> = withContext(Dispatchers.IO) {
        val encoded = codec.encode(message)
        val client = activeClientSocket
        if (client != null) {
            val queued = client.send(encoded)
            return@withContext if (queued) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("WebSocket send queue closed"))
            }
        }
        val serverClient = activeServerClient
        if (serverClient != null && serverClient.isOpen) {
            return@withContext runCatching { serverClient.send(encoded) }
        }
        Result.failure(IllegalStateException("No active display connection"))
    }

    override suspend fun disconnect(reason: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val frame = codec.encode(MirrorMessage.Disconnect(reason))
                activeClientSocket?.send(frame)
                activeServerClient?.send(frame)
            }
            closeClientResources()
            runCatching { activeServerClient?.close(1000, reason) }
            activeServerClient = null
            watchdogJob?.cancel()
            watchdogJob = null
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    private fun startClientHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = transportScope.launch {
            while (isActive && activeClientSocket != null) {
                delay(HEARTBEAT_INTERVAL_MS)
                val now = System.currentTimeMillis()
                if (now - lastActivityMs > WATCHDOG_TIMEOUT_MS) {
                    handleClientTerminated("Display heartbeat timed out", isError = true)
                    break
                }
                activeClientSocket?.send(codec.encode(MirrorMessage.Ping(now)))
            }
        }
    }

    private fun startServerWatchdog() {
        watchdogJob?.cancel()
        lastActivityMs = System.currentTimeMillis()
        watchdogJob = transportScope.launch {
            while (isActive && activeServerClient != null) {
                delay(HEARTBEAT_INTERVAL_MS)
                if (System.currentTimeMillis() - lastActivityMs > WATCHDOG_TIMEOUT_MS) {
                    val stale = activeServerClient
                    activeServerClient = null
                    _connectionState.value = ConnectionState.Disconnected
                    runCatching { stale?.closeConnection(1001, "Heartbeat timeout") }
                    break
                }
            }
        }
    }

    private fun handleClientTerminated(reason: String, isError: Boolean = false) {
        closeClientResources()
        _connectionState.value = if (isError && _connectionState.value is ConnectionState.Connected) {
            ConnectionState.Error(reason)
        } else {
            ConnectionState.Disconnected
        }
    }

    private fun closeClientResources() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        runCatching { activeClientSocket?.close(1000, "Closing") }
        activeClientSocket = null
    }

    private fun resolveLocalIpv4Address(): String? {
        val candidates = mutableListOf<Pair<String, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses.toList()) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        candidates.add(iface.name.orEmpty() to ip)
                    }
                }
            }
        }
        return candidates.firstOrNull { (name, _) ->
            name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")
        }?.second ?: candidates.firstOrNull()?.second
    }

    private inner class EmbeddedMirrorServer(port: Int) :
        WebSocketServer(InetSocketAddress(port)) {

        private val startDeferred = CompletableDeferred<Result<Unit>>()

        init {
            isReuseAddr = true
            connectionLostTimeout = 3
        }

        suspend fun startAndAwait(): Result<Unit> {
            start()
            return withTimeout(3000L) { startDeferred.await() }
        }

        override fun onStart() {
            if (!startDeferred.isCompleted) {
                startDeferred.complete(Result.success(Unit))
            }
        }

        override fun onOpen(conn: org.java_websocket.WebSocket, handshake: ClientHandshake?) {
            // Replace stale connection if primary reconnects cleanly.
            val previous = activeServerClient
            if (previous != null && previous !== conn) {
                runCatching { previous.close(1000, "Replaced by new session") }
            }
            activeServerClient = conn
            lastActivityMs = System.currentTimeMillis()
            startServerWatchdog()
        }

        override fun onMessage(conn: org.java_websocket.WebSocket, message: String) {
            lastActivityMs = System.currentTimeMillis()
            val envelope = codec.decode(message).getOrNull() ?: return
            when (val payload = envelope.payload) {
                is MirrorMessage.Hello -> {
                    val peer = DisplayInfo(
                        id = conn.remoteSocketAddress?.hostString ?: "primary",
                        name = payload.deviceName.ifBlank { "Driver Phone" },
                        host = conn.remoteSocketAddress?.hostString.orEmpty(),
                        port = conn.remoteSocketAddress?.port ?: 0,
                    )
                    _connectionState.value = ConnectionState.Connected(peer)
                    val welcome = MirrorMessage.Welcome(
                        displayName = hostedDisplayName,
                        widthPx = hostedWidthPx,
                        heightPx = hostedHeightPx,
                    )
                    conn.send(codec.encode(welcome))
                    _incomingMessages.tryEmit(envelope)
                }
                is MirrorMessage.Ping -> {
                    conn.send(codec.encode(MirrorMessage.Pong(payload.sentAtMs)))
                }
                is MirrorMessage.Pong -> Unit
                is MirrorMessage.Disconnect -> {
                    _incomingMessages.tryEmit(envelope)
                    if (activeServerClient === conn) {
                        activeServerClient = null
                        watchdogJob?.cancel()
                        _connectionState.value = ConnectionState.Disconnected
                    }
                }
                else -> {
                    _incomingMessages.tryEmit(envelope)
                }
            }
        }

        override fun onClose(
            conn: org.java_websocket.WebSocket,
            code: Int,
            reason: String?,
            remote: Boolean,
        ) {
            if (activeServerClient === conn) {
                activeServerClient = null
                watchdogJob?.cancel()
                _connectionState.value = ConnectionState.Disconnected
            }
        }

        override fun onError(conn: org.java_websocket.WebSocket?, ex: Exception?) {
            if (!startDeferred.isCompleted) {
                startDeferred.complete(
                    Result.failure(ex ?: IllegalStateException("Server failed to bind")),
                )
            }
            if (conn != null && activeServerClient === conn) {
                activeServerClient = null
                watchdogJob?.cancel()
                _connectionState.value = ConnectionState.Disconnected
            }
        }

        fun stopSafely() {
            runCatching { stop(500) }
        }
    }

    companion object {
        const val DEFAULT_PORT = 8765
        private const val CONNECT_TIMEOUT_MS = 5_000L
        private const val HANDSHAKE_TIMEOUT_MS = 5_000L
        private const val HEARTBEAT_INTERVAL_MS = 1_500L
        private const val WATCHDOG_TIMEOUT_MS = 4_000L
    }
}
