package com.example.network

import android.net.Network
import android.util.Log
import com.example.model.TrafficStats
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Snapshot of an active or recently seen client IP connecting to the local proxy.
 */
data class ProxyClientInfo(
    val ipAddress: String,
    val firstSeenMillis: Long,
    val lastActiveMillis: Long,
    val activeSockets: Int,
)

/**
 * Real multi-threaded HTTP & HTTPS CONNECT proxy server.
 * Relays traffic from Wi-Fi Direct client devices out through the phone's active internet
 * network without requiring root or modifying the system Mobile Hotspot toggle.
 */
class LocalProxyServer(
    private val upstreamNetworkProvider: () -> Network?,
    private val bandwidthLimitBytesPerSecProvider: () -> Long,
    private val onStatsUpdate: (TrafficStats, List<ProxyClientInfo>) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val clientExecutor = Executors.newCachedThreadPool()
    private val statsScheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()

    private val bytesReceived = AtomicLong(0L)
    private val bytesSent = AtomicLong(0L)
    private val activeConnections = AtomicInteger(0)
    private var lastSampleReceived = 0L
    private var lastSampleSent = 0L
    private var lastSampleTimeMillis = 0L
    private var sessionStartedAtMillis = 0L

    @Volatile
    var lastActivityMillis: Long = System.currentTimeMillis()
        private set

    @Volatile
    var boundHost: String = ""
        private set

    @Volatile
    var boundPort: Int = 0
        private set

    private val clients = ConcurrentHashMap<String, MutableClientRecord>()

    // Simple shared window throttle for optional bandwidth cap
    private val throttleLock = Any()
    private var windowStartNanos = System.nanoTime()
    private var windowBytes = 0L

    private data class MutableClientRecord(
        val ipAddress: String,
        val firstSeenMillis: Long,
        @Volatile var lastActiveMillis: Long,
        val activeSockets: AtomicInteger = AtomicInteger(0),
    )

    /**
     * Binds and starts the proxy server on the given address (defaults to all interfaces if blank)
     * and requested port. If the requested port is busy, falls back cleanly with an error.
     */
    fun start(bindAddress: String, port: Int): Result<Pair<String, Int>> {
        if (running.get()) {
            return Result.success(boundHost to boundPort)
        }
        return try {
            val socket = ServerSocket()
            socket.reuseAddress = true
            val address = if (bindAddress.isNotBlank() && bindAddress != "0.0.0.0") {
                InetSocketAddress(InetAddress.getByName(bindAddress), port)
            } else {
                InetSocketAddress(port)
            }
            socket.bind(address, 64)
            serverSocket = socket
            boundHost = if (bindAddress.isNotBlank()) bindAddress else DEFAULT_GO_IP
            boundPort = socket.localPort

            bytesReceived.set(0L)
            bytesSent.set(0L)
            activeConnections.set(0)
            clients.clear()
            lastSampleReceived = 0L
            lastSampleSent = 0L
            sessionStartedAtMillis = System.currentTimeMillis()
            lastSampleTimeMillis = sessionStartedAtMillis
            lastActivityMillis = sessionStartedAtMillis
            running.set(true)

            startAcceptLoop(socket)
            startStatsTicker()

            Result.success(boundHost to boundPort)
        } catch (e: IOException) {
            val message = "Proxy failed to bind on port $port: ${e.localizedMessage ?: "port busy"}"
            Log.e(TAG, message, e)
            stop()
            Result.failure(e)
        }
    }

    /**
     * Updates the displayed group-owner IP once WifiP2pManager reports the actual group address.
     */
    fun updateDisplayHost(host: String) {
        if (host.isNotBlank()) {
            boundHost = host
        }
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        } finally {
            serverSocket = null
        }
        statsScheduler.shutdownNow()
        clientExecutor.shutdownNow()
        clients.clear()
        activeConnections.set(0)
    }

    private fun startAcceptLoop(socket: ServerSocket) {
        clientExecutor.execute {
            while (running.get() && !socket.isClosed) {
                try {
                    val clientSocket = socket.accept()
                    clientSocket.soTimeout = CLIENT_SO_TIMEOUT_MS
                    clientExecutor.execute { handleClient(clientSocket) }
                } catch (e: IOException) {
                    if (running.get()) {
                        Log.w(TAG, "Proxy accept interrupted: ${e.message}")
                        onError("Proxy listener stopped unexpectedly: ${e.localizedMessage}")
                    }
                    break
                }
            }
        }
    }

    private fun startStatsTicker() {
        statsScheduler.scheduleAtFixedRate(
            {
                if (!running.get()) return@scheduleAtFixedRate
                val now = System.currentTimeMillis()
                val elapsedMs = (now - lastSampleTimeMillis).coerceAtLeast(1L)
                val rx = bytesReceived.get()
                val tx = bytesSent.get()
                val downBps = ((rx - lastSampleReceived).coerceAtLeast(0L) * 1000L) / elapsedMs
                val upBps = ((tx - lastSampleSent).coerceAtLeast(0L) * 1000L) / elapsedMs
                lastSampleReceived = rx
                lastSampleSent = tx
                lastSampleTimeMillis = now

                // Drop stale proxy-only client records after 2 minutes of zero sockets/activity
                clients.entries.removeIf { (_, record) ->
                    record.activeSockets.get() <= 0 && (now - record.lastActiveMillis) > STALE_CLIENT_MS
                }

                val snapshot = TrafficStats(
                    bytesReceived = rx,
                    bytesSent = tx,
                    downloadBytesPerSec = downBps,
                    uploadBytesPerSec = upBps,
                    activeConnections = activeConnections.get(),
                    sessionStartedAtMillis = sessionStartedAtMillis,
                )
                val clientList = clients.values.map {
                    ProxyClientInfo(
                        ipAddress = it.ipAddress,
                        firstSeenMillis = it.firstSeenMillis,
                        lastActiveMillis = it.lastActiveMillis,
                        activeSockets = it.activeSockets.get(),
                    )
                }.sortedByDescending { it.lastActiveMillis }

                onStatsUpdate(snapshot, clientList)
            },
            1L,
            1L,
            TimeUnit.SECONDS,
        )
    }

    private fun handleClient(clientSocket: Socket) {
        val clientIp = clientSocket.inetAddress?.hostAddress ?: "unknown"
        val now = System.currentTimeMillis()
        val record = clients.computeIfAbsent(clientIp) {
            MutableClientRecord(clientIp, firstSeenMillis = now, lastActiveMillis = now)
        }
        record.activeSockets.incrementAndGet()
        record.lastActiveMillis = now
        activeConnections.incrementAndGet()
        lastActivityMillis = now

        try {
            val clientIn = BufferedInputStream(clientSocket.getInputStream())
            val clientOut = clientSocket.getOutputStream()

            val requestLine = readAsciiLine(clientIn) ?: return
            val parts = requestLine.trim().split(" ")
            if (parts.size < 3) {
                sendSimpleResponse(clientOut, "400 Bad Request", "Invalid proxy request")
                return
            }

            val method = parts[0].uppercase()
            val target = parts[1]
            val httpVersion = parts[2]

            val headers = mutableListOf<String>()
            var headerLine = readAsciiLine(clientIn)
            while (!headerLine.isNullOrEmpty()) {
                headers.add(headerLine)
                headerLine = readAsciiLine(clientIn)
            }

            if (method == "CONNECT") {
                handleHttpsConnect(clientIn, clientOut, target, record)
            } else {
                handleHttpForward(clientIn, clientOut, method, target, httpVersion, headers, record)
            }
        } catch (_: IOException) {
            // Normal client disconnect or timeout
        } finally {
            record.activeSockets.decrementAndGet()
            record.lastActiveMillis = System.currentTimeMillis()
            activeConnections.decrementAndGet()
            try {
                clientSocket.close()
            } catch (_: IOException) {
            }
        }
    }

    /**
     * Handles HTTPS tunneling via HTTP CONNECT host:port.
     */
    private fun handleHttpsConnect(
        clientIn: InputStream,
        clientOut: OutputStream,
        target: String,
        record: MutableClientRecord,
    ) {
        val hostPort = target.split(":")
        val host = hostPort.firstOrNull()?.trim().orEmpty()
        val port = hostPort.getOrNull(1)?.toIntOrNull() ?: 443
        if (host.isEmpty() || port !in 1..65535) {
            sendSimpleResponse(clientOut, "400 Bad Request", "Invalid CONNECT host")
            return
        }

        val remoteSocket = openUpstreamSocket(host, port) ?: run {
            sendSimpleResponse(clientOut, "502 Bad Gateway", "Unable to reach $host:$port")
            return
        }

        try {
            val established = "HTTP/1.1 200 Connection Established\r\nProxy-Agent: MohasinWiFiShare\r\n\r\n"
            clientOut.write(established.toByteArray(Charsets.US_ASCII))
            clientOut.flush()

            val remoteIn = remoteSocket.getInputStream()
            val remoteOut = remoteSocket.getOutputStream()

            val uplink = clientExecutor.submit {
                relayBytes(clientIn, remoteOut, isDownload = false, record = record)
                try {
                    remoteSocket.shutdownOutput()
                } catch (_: IOException) {
                }
            }
            relayBytes(remoteIn, clientOut, isDownload = true, record = record)
            uplink.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) {
        } finally {
            try {
                remoteSocket.close()
            } catch (_: IOException) {
            }
        }
    }

    /**
     * Handles plain HTTP proxy requests by converting absolute URIs into origin-form
     * requests and forwarding them over the active upstream network.
     */
    private fun handleHttpForward(
        clientIn: InputStream,
        clientOut: OutputStream,
        method: String,
        target: String,
        httpVersion: String,
        headers: List<String>,
        record: MutableClientRecord,
    ) {
        val uri = try {
            URI(target)
        } catch (_: Exception) {
            sendSimpleResponse(clientOut, "400 Bad Request", "Malformed URI")
            return
        }

        val hostHeader = headers.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()
        val host = uri.host ?: hostHeader?.substringBefore(":") ?: run {
            sendSimpleResponse(clientOut, "400 Bad Request", "Missing host")
            return
        }
        val port = when {
            uri.port > 0 -> uri.port
            hostHeader?.contains(":") == true -> hostHeader.substringAfter(":").toIntOrNull() ?: 80
            else -> 80
        }

        val path = buildString {
            append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
            if (!uri.rawQuery.isNullOrEmpty()) {
                append("?")
                append(uri.rawQuery)
            }
        }

        val remoteSocket = openUpstreamSocket(host, port) ?: run {
            sendSimpleResponse(clientOut, "502 Bad Gateway", "Unable to reach $host:$port")
            return
        }

        try {
            val remoteOut = remoteSocket.getOutputStream()
            val remoteIn = remoteSocket.getInputStream()

            val headerBuilder = StringBuilder()
            headerBuilder.append("$method $path $httpVersion\r\n")
            var hasHost = false
            for (line in headers) {
                when {
                    line.startsWith("Proxy-Connection:", ignoreCase = true) -> continue
                    line.startsWith("Connection:", ignoreCase = true) -> continue
                    line.startsWith("Host:", ignoreCase = true) -> {
                        hasHost = true
                        headerBuilder.append(line).append("\r\n")
                    }
                    else -> headerBuilder.append(line).append("\r\n")
                }
            }
            if (!hasHost) {
                headerBuilder.append("Host: ").append(if (port == 80) host else "$host:$port").append("\r\n")
            }
            headerBuilder.append("Connection: close\r\n\r\n")

            val reqBytes = headerBuilder.toString().toByteArray(Charsets.US_ASCII)
            remoteOut.write(reqBytes)
            remoteOut.flush()
            bytesSent.addAndGet(reqBytes.size.toLong())

            val contentLength = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(":")?.trim()?.toLongOrNull() ?: 0L
            if (contentLength > 0L) {
                relayFixedBytes(clientIn, remoteOut, contentLength, isDownload = false, record = record)
            }

            relayBytes(remoteIn, clientOut, isDownload = true, record = record)
        } finally {
            try {
                remoteSocket.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun openUpstreamSocket(host: String, port: Int): Socket? {
        return try {
            val network = upstreamNetworkProvider()
            val socket = network?.socketFactory?.createSocket() ?: Socket()
            socket.soTimeout = UPSTREAM_SO_TIMEOUT_MS
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            socket
        } catch (e: IOException) {
            Log.d(TAG, "Upstream connect failed for $host:$port -> ${e.message}")
            null
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException connecting upstream: ${e.message}")
            null
        }
    }

    private fun relayBytes(
        input: InputStream,
        output: OutputStream,
        isDownload: Boolean,
        record: MutableClientRecord,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        while (running.get()) {
            val read = try {
                input.read(buffer)
            } catch (_: IOException) {
                -1
            }
            if (read <= 0) break
            applyBandwidthThrottle(read)
            try {
                output.write(buffer, 0, read)
                output.flush()
            } catch (_: IOException) {
                break
            }
            if (isDownload) {
                bytesReceived.addAndGet(read.toLong())
            } else {
                bytesSent.addAndGet(read.toLong())
            }
            val now = System.currentTimeMillis()
            record.lastActiveMillis = now
            lastActivityMillis = now
        }
    }

    private fun relayFixedBytes(
        input: InputStream,
        output: OutputStream,
        totalBytes: Long,
        isDownload: Boolean,
        record: MutableClientRecord,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var remaining = totalBytes
        while (running.get() && remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) break
            applyBandwidthThrottle(read)
            output.write(buffer, 0, read)
            output.flush()
            remaining -= read
            if (isDownload) bytesReceived.addAndGet(read.toLong()) else bytesSent.addAndGet(read.toLong())
            val now = System.currentTimeMillis()
            record.lastActiveMillis = now
            lastActivityMillis = now
        }
    }

    private fun applyBandwidthThrottle(chunkBytes: Int) {
        val limit = bandwidthLimitBytesPerSecProvider()
        if (limit <= 0L) return
        val sleepMs: Long
        synchronized(throttleLock) {
            val now = System.nanoTime()
            val elapsedNs = now - windowStartNanos
            if (elapsedNs >= 1_000_000_000L) {
                windowStartNanos = now
                windowBytes = 0L
            }
            windowBytes += chunkBytes
            sleepMs = if (windowBytes > limit) {
                val excess = windowBytes - limit
                ((excess * 1000L) / limit).coerceIn(5L, 250L)
            } else {
                0L
            }
        }
        if (sleepMs > 0L) {
            try {
                Thread.sleep(sleepMs)
            } catch (_: InterruptedException) {
            }
        }
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (b == '\n'.code) {
                if (prev == '\r'.code && sb.isNotEmpty()) {
                    sb.deleteCharAt(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(b.toChar())
            prev = b
            if (sb.length > MAX_HEADER_LINE_LENGTH) {
                return sb.toString()
            }
        }
    }

    private fun sendSimpleResponse(out: OutputStream, status: String, message: String) {
        val body = "$message\r\n"
        val response = "HTTP/1.1 $status\r\nContent-Type: text/plain\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
        try {
            out.write(response.toByteArray(Charsets.US_ASCII))
            out.flush()
        } catch (_: IOException) {
        }
    }

    companion object {
        private const val TAG = "LocalProxyServer"
        const val DEFAULT_GO_IP = "192.168.49.1"
        private const val BUFFER_SIZE = 16 * 1024
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val UPSTREAM_SO_TIMEOUT_MS = 30_000
        private const val CLIENT_SO_TIMEOUT_MS = 30_000
        private const val MAX_HEADER_LINE_LENGTH = 8192
        private const val STALE_CLIENT_MS = 120_000L
    }
}
