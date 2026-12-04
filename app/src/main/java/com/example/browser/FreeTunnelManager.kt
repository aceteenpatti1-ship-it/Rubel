package com.example.browser

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class TunnelProtocol(val label: String) {
    HTTP("HTTP"),
    HTTPS("HTTPS"),
    SOCKS5("SOCKS5")
}

data class TunnelNode(
    val host: String,
    val port: Int,
    val protocol: TunnelProtocol = TunnelProtocol.HTTP,
    val username: String = "",
    val password: String = "",
    val latencyMs: Long = 0L,
    val country: String = "",
    val countryCode: String = "",
    val city: String = "",
    val lat: Double? = null,
    val lon: Double? = null,
    val timezone: String = "",
    val isp: String = "",
    val isHostingOrProxy: Boolean = false
) {
    val hasCredentials: Boolean
        get() = username.isNotBlank() || password.isNotBlank()

    val displayHostPort: String
        get() = "$host:$port"

    val uniqueKey: String
        get() = "${protocol.name}:$host:$port:$username"

    val flagEmoji: String
        get() = countryCodeToFlag(countryCode)

    val countryDisplay: String
        get() = when {
            country.isNotBlank() && flagEmoji.isNotBlank() -> "$flagEmoji $country"
            country.isNotBlank() -> country
            countryCode.isNotBlank() && flagEmoji.isNotBlank() -> "$flagEmoji ${countryCode.uppercase()}"
            else -> ""
        }

    val shortCountryDisplay: String
        get() = when {
            countryCode.isNotBlank() && flagEmoji.isNotBlank() -> "$flagEmoji ${countryCode.uppercase()}"
            country.isNotBlank() -> country.take(10)
            else -> ""
        }
}

private fun countryCodeToFlag(code: String): String {
    val upper = code.trim().uppercase()
    if (upper.length != 2 || !upper[0].isLetter() || !upper[1].isLetter()) return ""
    val first = Character.toChars(0x1F1E6 + (upper[0].code - 'A'.code))
    val second = Character.toChars(0x1F1E6 + (upper[1].code - 'A'.code))
    return String(first) + String(second)
}

sealed interface TunnelState {
    data object Off : TunnelState
    data class Connecting(val progress: Int = 0, val summary: String = "Finding fast IP...") : TunnelState
    data class Connected(
        val localHttpPort: Int,
        val activeNode: TunnelNode,
        val ipChangeCount: Int = 1,
        val poolSize: Int = 1
    ) : TunnelState
    data class Error(val message: String) : TunnelState
}

class FreeTunnelManager(
    private val appContext: Context,
    private val scopeKey: String = "global"
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _tunnelState = MutableStateFlow<TunnelState>(TunnelState.Off)
    val tunnelState: StateFlow<TunnelState> = _tunnelState.asStateFlow()

    private val activeNodeRef = AtomicReference<TunnelNode?>(null)
    private val verifiedPool = ArrayList<TunnelNode>()
    private val geoCache = ConcurrentHashMap<String, GeoMeta>()
    private val flaggedHosts = java.util.Collections.synchronizedSet(HashSet<String>())
    private val poolLock = Any()
    private val ipChangeCounter = AtomicInteger(0)

    private var serverSocket: ServerSocket? = null
    private var localPort: Int = 0
    private var acceptJob: Job? = null
    private var connectJob: Job? = null
    private var workerPool: ExecutorService? = null
    private val activeTunnelSockets = java.util.Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())

    data class GeoMeta(
        val country: String = "",
        val countryCode: String = "",
        val city: String = "",
        val lat: Double? = null,
        val lon: Double? = null,
        val timezone: String = "",
        val isp: String = "",
        val isHostingOrProxy: Boolean = false
    )

    private fun usedHostsPrefKey(): String =
        if (scopeKey.isBlank() || scopeKey == "global") KEY_USED_HOSTS else "${KEY_USED_HOSTS}_$scopeKey"

    private fun customPoolPrefKey(): String =
        if (scopeKey.isBlank() || scopeKey == "global") KEY_CUSTOM_POOL else "${KEY_CUSTOM_POOL}_$scopeKey"

    private fun getRecentUsedHosts(): LinkedHashSet<String> {
        val raw = prefs.getString(usedHostsPrefKey(), "").orEmpty()
        if (raw.isBlank()) return LinkedHashSet()
        return raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toCollection(LinkedHashSet())
    }

    private fun getRecentUsedSubnets(): LinkedHashSet<String> {
        return getRecentUsedHosts()
            .mapNotNull { subnet24(it).takeIf { s -> s.isNotEmpty() } }
            .toCollection(LinkedHashSet())
    }

    private fun recordUsedHost(host: String) {
        if (host.isBlank()) return
        val set = getRecentUsedHosts()
        set.remove(host)
        set.add(host)
        val trimmed = if (set.size > 250) set.drop(set.size - 250) else set.toList()
        prefs.edit().putString(usedHostsPrefKey(), trimmed.joinToString(",")).apply()
    }

    fun markCurrentNodeFlagged() {
        val node = activeNodeRef.get() ?: return
        if (node.host.isNotBlank()) {
            flaggedHosts.add(node.host)
        }
    }

    fun getCustomPoolText(): String =
        prefs.getString(customPoolPrefKey(), null) ?: prefs.getString(KEY_CUSTOM_POOL, "").orEmpty()

    fun saveCustomPoolText(rawText: String) {
        prefs.edit().putString(customPoolPrefKey(), rawText.trim()).apply()
        synchronized(poolLock) {
            verifiedPool.clear()
        }
    }

    fun startTunnel(
        onConnected: (localPort: Int, node: TunnelNode) -> Unit,
        onError: (String) -> Unit
    ) {
        val current = _tunnelState.value
        if (current is TunnelState.Connecting) return
        if (current is TunnelState.Connected) {
            onConnected(current.localHttpPort, current.activeNode)
            return
        }

        connectJob?.cancel()
        connectJob = scope.launch {
            try {
                _tunnelState.value = TunnelState.Connecting(10, "Preparing local tunnel...")
                val port = ensureLocalServerRunning()

                val customNodes = parseNodeList(getCustomPoolText())
                val verified = if (customNodes.isNotEmpty()) {
                    _tunnelState.value = TunnelState.Connecting(35, "Testing custom nodes...")
                    probeNodes(customNodes, maxResults = 15) { tested, total ->
                        val pct = 35 + ((tested.toFloat() / total.coerceAtLeast(1)) * 55).toInt()
                        _tunnelState.value = TunnelState.Connecting(pct.coerceIn(35, 92), "Testing nodes ($tested/$total)...")
                    }
                } else {
                    _tunnelState.value = TunnelState.Connecting(20, "Fetching fresh live IPs...")
                    val fetched = fetchPublicNodes()
                    if (fetched.isEmpty()) {
                        throw IllegalStateException("Couldn't fetch IP list. Check internet or add custom proxies.")
                    }
                    _tunnelState.value = TunnelState.Connecting(40, "Verifying Instagram-ready IPs...")
                    probeNodes(fetched.take(55), maxResults = 14) { tested, total ->
                        val pct = 40 + ((tested.toFloat() / total.coerceAtLeast(1)) * 48).toInt()
                        _tunnelState.value = TunnelState.Connecting(pct.coerceIn(40, 90), "Checking live IPs ($tested/$total)...")
                    }
                }

                if (verified.isEmpty()) {
                    throw IllegalStateException("No live Instagram-reachable IP found right now. Try again or add custom proxies.")
                }

                _tunnelState.value = TunnelState.Connecting(93, "Selecting cleanest IP & timezone...")
                val rankedPool = rankAndEnrichNodes(verified)
                val first = rankedPool.first()
                recordUsedHost(first.host)
                synchronized(poolLock) {
                    verifiedPool.clear()
                    verifiedPool.addAll(rankedPool)
                }
                activeNodeRef.set(first)
                val count = ipChangeCounter.incrementAndGet()
                _tunnelState.value = TunnelState.Connected(
                    localHttpPort = port,
                    activeNode = first,
                    ipChangeCount = count,
                    poolSize = rankedPool.size
                )
                onConnected(port, first)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Tunnel failed to start"
                stopTunnelInternal(markError = msg)
                onError(msg)
            }
        }
    }

    fun rotateIp(
        onRotated: (node: TunnelNode, changeCount: Int) -> Unit,
        onError: (String) -> Unit
    ) {
        val current = _tunnelState.value
        if (current !is TunnelState.Connected) {
            onError("Connect Free IP first")
            return
        }

        val currentNode = activeNodeRef.get()
        val currentSubnet = currentNode?.host?.let { subnet24(it) }.orEmpty()
        val recentUsed = getRecentUsedHosts()
        val recentSubnets = getRecentUsedSubnets()
        val nextFromPool = synchronized(poolLock) {
            verifiedPool.firstOrNull {
                val sn = subnet24(it.host)
                it.host != currentNode?.host &&
                    !flaggedHosts.contains(it.host) &&
                    !recentUsed.contains(it.host) &&
                    (sn.isEmpty() || (sn != currentSubnet && !recentSubnets.contains(sn))) &&
                    !it.isHostingOrProxy &&
                    !looksLikeDatacenterIsp(it.isp)
            } ?: verifiedPool.firstOrNull {
                val sn = subnet24(it.host)
                it.host != currentNode?.host &&
                    !flaggedHosts.contains(it.host) &&
                    !recentUsed.contains(it.host) &&
                    (sn.isEmpty() || sn != currentSubnet)
            } ?: verifiedPool.firstOrNull {
                it.host != currentNode?.host &&
                    !flaggedHosts.contains(it.host) &&
                    !recentUsed.contains(it.host)
            }
        }

        if (nextFromPool != null) {
            scope.launch {
                val enriched = enrichNodeGeo(nextFromPool)
                recordUsedHost(enriched.host)
                synchronized(poolLock) {
                    val idx = verifiedPool.indexOfFirst { it.uniqueKey == enriched.uniqueKey }
                    if (idx >= 0) verifiedPool[idx] = enriched
                }
                activeNodeRef.set(enriched)
                closeActiveConnections()
                val count = ipChangeCounter.incrementAndGet()
                val poolCount = synchronized(poolLock) { verifiedPool.size }
                _tunnelState.value = TunnelState.Connected(
                    localHttpPort = current.localHttpPort,
                    activeNode = enriched,
                    ipChangeCount = count,
                    poolSize = poolCount
                )
                onRotated(enriched, count)
            }
            return
        }

        // Fetch a brand-new batch of fresh unused IPs when existing unused pool is exhausted
        connectJob?.cancel()
        connectJob = scope.launch {
            try {
                _tunnelState.value = TunnelState.Connecting(25, "Finding a fresh clean IP...")
                val customNodes = parseNodeList(getCustomPoolText())
                val candidates = if (customNodes.isNotEmpty()) {
                    customNodes.filter { it.host != currentNode?.host }.ifEmpty { customNodes }
                } else {
                    fetchPublicNodes()
                }
                val verified = probeNodes(candidates.take(55), maxResults = 14) { tested, total ->
                    val pct = 25 + ((tested.toFloat() / total.coerceAtLeast(1)) * 62).toInt()
                    _tunnelState.value = TunnelState.Connecting(pct.coerceIn(25, 88), "Testing fresh IPs ($tested/$total)...")
                }
                if (verified.isEmpty()) {
                    _tunnelState.value = current
                    onError("Couldn't find another live IP right now")
                    return@launch
                }
                _tunnelState.value = TunnelState.Connecting(93, "Selecting cleanest IP & timezone...")
                val rankedPool = rankAndEnrichNodes(verified)
                val chosen = rankedPool.firstOrNull { it.host != currentNode?.host } ?: rankedPool.first()
                recordUsedHost(chosen.host)
                synchronized(poolLock) {
                    verifiedPool.clear()
                    verifiedPool.addAll(rankedPool)
                }
                activeNodeRef.set(chosen)
                closeActiveConnections()
                val count = ipChangeCounter.incrementAndGet()
                _tunnelState.value = TunnelState.Connected(
                    localHttpPort = current.localHttpPort,
                    activeNode = chosen,
                    ipChangeCount = count,
                    poolSize = rankedPool.size
                )
                onRotated(chosen, count)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _tunnelState.value = current
                onError(t.message ?: "Failed to rotate IP")
            }
        }
    }

    fun closeActiveConnections() {
        val snapshot = activeTunnelSockets.toList()
        activeTunnelSockets.clear()
        snapshot.forEach { sock ->
            runCatching { sock.close() }
        }
    }

    fun stopTunnel() {
        connectJob?.cancel()
        connectJob = null
        stopTunnelInternal(markError = null)
    }

    private fun stopTunnelInternal(markError: String?) {
        activeNodeRef.set(null)
        closeActiveConnections()
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        localPort = 0
        runCatching { workerPool?.shutdownNow() }
        workerPool = null
        synchronized(poolLock) {
            verifiedPool.clear()
        }
        _tunnelState.value = if (markError != null) TunnelState.Error(markError) else TunnelState.Off
    }

    private suspend fun ensureLocalServerRunning(): Int = withContext(Dispatchers.IO) {
        val existing = serverSocket
        if (existing != null && !existing.isClosed && localPort > 0) {
            return@withContext localPort
        }

        val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        localPort = ss.localPort
        val pool = Executors.newCachedThreadPool()
        workerPool = pool

        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    pool.execute { handleClientSocket(client) }
                } catch (_: Throwable) {
                    if (ss.isClosed) break
                }
            }
        }
        localPort
    }

    private fun handleClientSocket(client: Socket) {
        activeTunnelSockets.add(client)
        try {
            client.soTimeout = 30_000
            val clientIn = client.getInputStream()
            val clientOut = client.getOutputStream()

            val headerBytes = readHeaderBlock(clientIn) ?: return
            val headerStr = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerStr.split("\r\n", "\n").filter { it.isNotEmpty() }
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 3) return

            val method = parts[0].uppercase()
            val target = parts[1]
            val node = activeNodeRef.get()
            if (node == null) {
                writeSimpleError(clientOut, 503, "Tunnel Disconnected")
                return
            }

            if (method == "CONNECT") {
                val hostPort = parseHostPort(target, 443)
                val upstream = openTunnelThroughNode(node, hostPort.first, hostPort.second)
                if (upstream == null) {
                    writeSimpleError(clientOut, 502, "Upstream Tunnel Failed")
                    return
                }
                activeTunnelSockets.add(upstream)
                try {
                    upstream.use { remote ->
                        clientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
                        clientOut.flush()
                        relayBidirectional(client, remote)
                    }
                } finally {
                    activeTunnelSockets.remove(upstream)
                }
            } else {
                forwardHttpRequest(client, clientIn, clientOut, method, target, lines, headerBytes, node)
            }
        } catch (_: Throwable) {
            // Connection closed
        } finally {
            activeTunnelSockets.remove(client)
            runCatching { client.close() }
        }
    }

    private fun forwardHttpRequest(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        method: String,
        target: String,
        lines: List<String>,
        rawHeaderBytes: ByteArray,
        node: TunnelNode
    ) {
        val url = runCatching { URL(target) }.getOrNull()
        val hostHeader = lines.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
        val destHost = url?.host?.takeIf { it.isNotBlank() } ?: hostHeader.substringBefore(':')
        val destPort = when {
            url != null && url.port > 0 -> url.port
            url != null && url.protocol.equals("https", ignoreCase = true) -> 443
            hostHeader.contains(':') -> hostHeader.substringAfter(':').toIntOrNull() ?: 80
            else -> 80
        }
        if (destHost.isBlank()) {
            writeSimpleError(clientOut, 400, "Bad Request")
            return
        }

        if (node.protocol == TunnelProtocol.SOCKS5) {
            val upstream = openSocks5Connection(node, destHost, destPort)
            if (upstream == null) {
                writeSimpleError(clientOut, 502, "SOCKS5 Tunnel Failed")
                return
            }
            activeTunnelSockets.add(upstream)
            try {
                upstream.use { remote ->
                    val pathAndQuery = buildString {
                        append(url?.path?.ifBlank { "/" } ?: "/")
                        if (!url?.query.isNullOrBlank()) {
                            append('?').append(url!!.query)
                        }
                    }
                    val rebuilt = buildString {
                        append(method).append(' ').append(pathAndQuery).append(" HTTP/1.1\r\n")
                        for (i in 1 until lines.size) {
                            val line = lines[i]
                            if (!line.startsWith("Proxy-Connection:", ignoreCase = true)) {
                                append(line).append("\r\n")
                            }
                        }
                        append("\r\n")
                    }
                    val remoteOut = remote.getOutputStream()
                    remoteOut.write(rebuilt.toByteArray(StandardCharsets.ISO_8859_1))
                    remoteOut.flush()
                    relayBidirectional(client, remote)
                }
            } finally {
                activeTunnelSockets.remove(upstream)
            }
        } else {
            val upstream = openBaseSocket(node) ?: run {
                writeSimpleError(clientOut, 502, "Proxy Connection Failed")
                return
            }
            activeTunnelSockets.add(upstream)
            try {
                upstream.use { remote ->
                    val remoteOut = remote.getOutputStream()
                    if (node.hasCredentials) {
                        val authHeader = "Proxy-Authorization: Basic ${encodeBasicAuth(node.username, node.password)}\r\n"
                        val headerText = String(rawHeaderBytes, StandardCharsets.ISO_8859_1)
                        val injected = headerText.replaceFirst("\r\n", "\r\n$authHeader")
                        remoteOut.write(injected.toByteArray(StandardCharsets.ISO_8859_1))
                    } else {
                        remoteOut.write(rawHeaderBytes)
                    }
                    remoteOut.flush()
                    relayBidirectional(client, remote)
                }
            } finally {
                activeTunnelSockets.remove(upstream)
            }
        }
    }

    private fun openTunnelThroughNode(node: TunnelNode, destHost: String, destPort: Int): Socket? {
        return if (node.protocol == TunnelProtocol.SOCKS5) {
            openSocks5Connection(node, destHost, destPort)
        } else {
            openHttpConnectTunnel(node, destHost, destPort)
        }
    }

    private fun openBaseSocket(node: TunnelNode, connectTimeoutMs: Int = 4000, readTimeoutMs: Int = 30_000): Socket? {
        return runCatching {
            val raw = Socket()
            raw.connect(InetSocketAddress(node.host, node.port), connectTimeoutMs)
            raw.soTimeout = readTimeoutMs
            if (node.protocol == TunnelProtocol.HTTPS) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val ssl = factory.createSocket(raw, node.host, node.port, true) as SSLSocket
                ssl.soTimeout = readTimeoutMs
                ssl.startHandshake()
                ssl
            } else {
                raw
            }
        }.getOrNull()
    }

    private fun openHttpConnectTunnel(
        node: TunnelNode,
        destHost: String,
        destPort: Int,
        connectTimeoutMs: Int = 3500,
        readTimeoutMs: Int = 30_000
    ): Socket? {
        val sock = openBaseSocket(node, connectTimeoutMs, readTimeoutMs) ?: return null
        return try {
            val out = sock.getOutputStream()
            val inp = sock.getInputStream()
            val req = buildString {
                append("CONNECT ").append(destHost).append(':').append(destPort).append(" HTTP/1.1\r\n")
                append("Host: ").append(destHost).append(':').append(destPort).append("\r\n")
                if (node.hasCredentials) {
                    append("Proxy-Authorization: Basic ").append(encodeBasicAuth(node.username, node.password)).append("\r\n")
                }
                append("Proxy-Connection: keep-alive\r\n\r\n")
            }
            out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()

            val respBytes = readHeaderBlock(inp) ?: run {
                sock.close()
                return null
            }
            val respText = String(respBytes, StandardCharsets.ISO_8859_1)
            val statusLine = respText.lineSequence().firstOrNull().orEmpty()
            val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            if (code !in 200..299) {
                sock.close()
                return null
            }
            sock
        } catch (_: Throwable) {
            runCatching { sock.close() }
            null
        }
    }

    private fun openSocks5Connection(
        node: TunnelNode,
        destHost: String,
        destPort: Int,
        connectTimeoutMs: Int = 3500,
        readTimeoutMs: Int = 30_000
    ): Socket? {
        val sock = openBaseSocket(node.copy(protocol = TunnelProtocol.HTTP), connectTimeoutMs, readTimeoutMs) ?: return null
        return try {
            val out = sock.getOutputStream()
            val inp = sock.getInputStream()

            if (node.hasCredentials) {
                out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
            } else {
                out.write(byteArrayOf(0x05, 0x01, 0x00))
            }
            out.flush()

            val greeting = readExactBytes(inp, 2)
            if (greeting[0].toInt() != 0x05) {
                sock.close()
                return null
            }
            val method = greeting[1].toInt() and 0xFF
            if (method == 0xFF) {
                sock.close()
                return null
            }
            if (method == 0x02) {
                val uBytes = node.username.toByteArray(StandardCharsets.UTF_8)
                val pBytes = node.password.toByteArray(StandardCharsets.UTF_8)
                val auth = ByteArrayOutputStream()
                auth.write(0x01)
                auth.write(uBytes.size and 0xFF)
                auth.write(uBytes)
                auth.write(pBytes.size and 0xFF)
                auth.write(pBytes)
                out.write(auth.toByteArray())
                out.flush()
                val authResp = readExactBytes(inp, 2)
                if (authResp[1].toInt() != 0x00) {
                    sock.close()
                    return null
                }
            }

            val hostBytes = destHost.toByteArray(StandardCharsets.UTF_8)
            val req = ByteArrayOutputStream()
            req.write(0x05)
            req.write(0x01)
            req.write(0x00)
            req.write(0x03)
            req.write(hostBytes.size and 0xFF)
            req.write(hostBytes)
            req.write((destPort shr 8) and 0xFF)
            req.write(destPort and 0xFF)
            out.write(req.toByteArray())
            out.flush()

            val replyHead = readExactBytes(inp, 4)
            if (replyHead[0].toInt() != 0x05 || replyHead[1].toInt() != 0x00) {
                sock.close()
                return null
            }
            when (replyHead[3].toInt() and 0xFF) {
                0x01 -> readExactBytes(inp, 4 + 2)
                0x04 -> readExactBytes(inp, 16 + 2)
                0x03 -> {
                    val len = readExactBytes(inp, 1)[0].toInt() and 0xFF
                    readExactBytes(inp, len + 2)
                }
            }
            sock
        } catch (_: Throwable) {
            runCatching { sock.close() }
            null
        }
    }

    private suspend fun fetchPublicNodes(): List<TunnelNode> = withContext(Dispatchers.IO) {
        val feeds = listOf(
            "https://api.proxyscrape.com/v2/?request=displayproxies&protocol=http&timeout=3500&country=all&ssl=yes&anonymity=elite" to TunnelProtocol.HTTP,
            "https://api.proxyscrape.com/v2/?request=displayproxies&protocol=socks5&timeout=3500&country=all" to TunnelProtocol.SOCKS5,
            "https://cdn.jsdelivr.net/gh/proxifly/free-proxy-list@main/proxies/protocols/socks5/data.txt" to TunnelProtocol.SOCKS5,
            "https://cdn.jsdelivr.net/gh/proxifly/free-proxy-list@main/proxies/protocols/http/data.txt" to TunnelProtocol.HTTP,
            "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/socks5.txt" to TunnelProtocol.SOCKS5,
            "https://raw.githubusercontent.com/TheSpeedX/PROXY-List/master/http.txt" to TunnelProtocol.HTTP,
            "https://raw.githubusercontent.com/monosans/proxy-list/main/proxies/socks5.txt" to TunnelProtocol.SOCKS5
        )

        val collectedByHost = LinkedHashMap<String, TunnelNode>()
        coroutineScope {
            feeds.map { (feedUrl, defaultProto) ->
                async {
                    runCatching {
                        val conn = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 4200
                            readTimeout = 4200
                            requestMethod = "GET"
                        }
                        conn.inputStream.bufferedReader().use { reader ->
                            val text = reader.readText()
                            parseNodeList(text, defaultProto).take(80)
                        }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().forEach { node ->
                collectedByHost.putIfAbsent(node.host, node)
            }
        }

        val used = getRecentUsedHosts()
        val usedSubnets = getRecentUsedSubnets()
        val freshUnused = ArrayList<TunnelNode>()
        val freshSameSubnet = ArrayList<TunnelNode>()
        val reusedBackup = ArrayList<TunnelNode>()
        collectedByHost.values.forEach { node ->
            val sn = subnet24(node.host)
            when {
                flaggedHosts.contains(node.host) || used.contains(node.host) -> reusedBackup.add(node)
                sn.isNotEmpty() && usedSubnets.contains(sn) -> freshSameSubnet.add(node)
                else -> freshUnused.add(node)
            }
        }
        freshUnused.shuffle()
        freshSameSubnet.shuffle()
        reusedBackup.shuffle()
        freshUnused + freshSameSubnet + reusedBackup
    }

    private suspend fun probeNodes(
        candidates: List<TunnelNode>,
        maxResults: Int,
        onProgress: (tested: Int, total: Int) -> Unit
    ): List<TunnelNode> = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(14)
        val testedCount = AtomicInteger(0)
        val total = candidates.size
        val verified = java.util.Collections.synchronizedList(ArrayList<TunnelNode>())

        coroutineScope {
            candidates.map { node ->
                async {
                    if (verified.size >= maxResults) return@async
                    semaphore.withPermit {
                        if (verified.size >= maxResults) return@withPermit
                        val latency = testInstagramTlsThroughNode(node)
                        val done = testedCount.incrementAndGet()
                        scope.launch { onProgress(done, total) }
                        if (latency != null) {
                            verified.add(node.copy(latencyMs = latency))
                        }
                    }
                }
            }.awaitAll()
        }
        verified.sortedBy { it.latencyMs }
    }

    private suspend fun rankAndEnrichNodes(verified: List<TunnelNode>): List<TunnelNode> = withContext(Dispatchers.IO) {
        if (verified.isEmpty()) return@withContext emptyList()
        val headCount = verified.size.coerceAtMost(12)
        val enrichedHead = coroutineScope {
            verified.take(headCount).map { node ->
                async { enrichNodeGeo(node) }
            }.awaitAll()
        }
        val combined = enrichedHead + verified.drop(headCount)
        val used = getRecentUsedHosts()
        val usedSubnets = getRecentUsedSubnets()

        combined.sortedWith(
            compareBy<TunnelNode>(
                { if (flaggedHosts.contains(it.host)) 1 else 0 },
                { if (used.contains(it.host)) 1 else 0 },
                {
                    val sn = subnet24(it.host)
                    if (sn.isNotEmpty() && usedSubnets.contains(sn)) 1 else 0
                },
                { if (it.isHostingOrProxy || looksLikeDatacenterIsp(it.isp)) 1 else 0 },
                { it.latencyMs }
            )
        )
    }

    private fun looksLikeDatacenterIsp(isp: String): Boolean = isDatacenterIspOrOrg(isp)

    private fun testInstagramTlsThroughNode(node: TunnelNode): Long? {
        val start = System.currentTimeMillis()
        val tunnelSock = when (node.protocol) {
            TunnelProtocol.SOCKS5 -> openSocks5Connection(node, "www.instagram.com", 443, 2600, 3000)
            TunnelProtocol.HTTP, TunnelProtocol.HTTPS -> openHttpConnectTunnel(node, "www.instagram.com", 443, 2600, 3000)
        } ?: return null

        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(tunnelSock, "www.instagram.com", 443, true) as SSLSocket
            ssl.soTimeout = 3000
            ssl.startHandshake()
            ssl.close()
            (System.currentTimeMillis() - start).coerceAtLeast(1L)
        } catch (_: Throwable) {
            runCatching { tunnelSock.close() }
            null
        }
    }

    suspend fun resolveDirectGeo(): GeoMeta? = withContext(Dispatchers.IO) {
        resolveGeoWhois("https://ipwho.is/")
            ?: resolveGeoFreeIpApi("https://freeipapi.com/api/json")
            ?: resolveGeoForUrl("http://ip-api.com/json/?fields=status,country,countryCode,city,lat,lon,timezone,isp,hosting,proxy")
    }

    suspend fun resolveDirectTimezone(): String = resolveDirectGeo()?.timezone.orEmpty()

    suspend fun resolveExitGeoViaHttpProxy(
        proxyHost: String,
        proxyPort: Int,
        username: String = "",
        password: String = ""
    ): GeoMeta? = withContext(Dispatchers.IO) {
        if (proxyHost.isBlank() || proxyPort !in 1..65535) return@withContext null
        val node = TunnelNode(
            host = proxyHost.trim(),
            port = proxyPort,
            protocol = TunnelProtocol.HTTP,
            username = username,
            password = password
        )
        fetchJsonViaHttpConnectTls(node, "ipwho.is", 443, "/")?.let(::parseGeoWhoisJson)
            ?: fetchJsonViaHttpConnectTls(node, "freeipapi.com", 443, "/api/json")?.let(::parseGeoFreeIpApiJson)
            ?: resolveGeoViaUnauthHttpProxy(proxyHost.trim(), proxyPort)
    }

    suspend fun resolveExitGeoViaHttpsProxy(
        proxyHost: String,
        proxyPort: Int,
        username: String = "",
        password: String = ""
    ): GeoMeta? = withContext(Dispatchers.IO) {
        if (proxyHost.isBlank() || proxyPort !in 1..65535) return@withContext null
        val node = TunnelNode(
            host = proxyHost.trim(),
            port = proxyPort,
            protocol = TunnelProtocol.HTTPS,
            username = username,
            password = password
        )
        fetchJsonViaHttpConnectTls(node, "ipwho.is", 443, "/")?.let(::parseGeoWhoisJson)
            ?: fetchJsonViaHttpConnectTls(node, "freeipapi.com", 443, "/api/json")?.let(::parseGeoFreeIpApiJson)
    }

    suspend fun resolveExitGeoViaSocks5Proxy(
        proxyHost: String,
        proxyPort: Int,
        username: String = "",
        password: String = ""
    ): GeoMeta? = withContext(Dispatchers.IO) {
        if (proxyHost.isBlank() || proxyPort !in 1..65535) return@withContext null
        val node = TunnelNode(
            host = proxyHost.trim(),
            port = proxyPort,
            protocol = TunnelProtocol.SOCKS5,
            username = username,
            password = password
        )
        fetchJsonViaSocks5Tls(node, "ipwho.is", 443, "/")?.let(::parseGeoWhoisJson)
            ?: fetchJsonViaSocks5Tls(node, "freeipapi.com", 443, "/api/json")?.let(::parseGeoFreeIpApiJson)
    }

    private fun resolveGeoViaUnauthHttpProxy(proxyHost: String, proxyPort: Int): GeoMeta? = runCatching {
        val proxy = java.net.Proxy(java.net.Proxy.Type.HTTP, InetSocketAddress(proxyHost, proxyPort))
        val conn = (URL("http://ip-api.com/json/?fields=status,country,countryCode,city,lat,lon,timezone,isp,org,as,hosting,proxy").openConnection(proxy) as HttpURLConnection).apply {
            connectTimeout = 2800
            readTimeout = 2800
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            parseGeoIpApiJson(JSONObject(reader.readText()))
        }
    }.getOrNull()

    private fun fetchJsonViaHttpConnectTls(
        node: TunnelNode,
        targetHost: String,
        targetPort: Int,
        path: String
    ): JSONObject? {
        val tunnelSock = openHttpConnectTunnel(node, targetHost, targetPort, connectTimeoutMs = 3000, readTimeoutMs = 3500)
            ?: return null
        return fetchJsonViaTunnelSocketTls(tunnelSock, targetHost, targetPort, path)
    }

    private fun fetchJsonViaSocks5Tls(
        node: TunnelNode,
        targetHost: String,
        targetPort: Int,
        path: String
    ): JSONObject? {
        val tunnelSock = openSocks5Connection(node, targetHost, targetPort, connectTimeoutMs = 3000, readTimeoutMs = 3500)
            ?: return null
        return fetchJsonViaTunnelSocketTls(tunnelSock, targetHost, targetPort, path)
    }

    private fun fetchJsonViaTunnelSocketTls(
        tunnelSock: Socket,
        targetHost: String,
        targetPort: Int,
        path: String
    ): JSONObject? {
        return try {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(tunnelSock, targetHost, targetPort, true) as SSLSocket
            ssl.soTimeout = 3500
            ssl.startHandshake()
            ssl.use { sock ->
                val out = sock.getOutputStream()
                val req = "GET $path HTTP/1.1\r\nHost: $targetHost\r\nUser-Agent: Mozilla/5.0\r\nAccept: application/json\r\nConnection: close\r\n\r\n"
                out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
                out.flush()
                val raw = sock.getInputStream().readBytes().toString(StandardCharsets.UTF_8)
                parseHttpJsonPayload(raw)
            }
        } catch (_: Throwable) {
            runCatching { tunnelSock.close() }
            null
        }
    }

    private fun parseHttpJsonPayload(rawHttpResponse: String): JSONObject? {
        val splitIdx = rawHttpResponse.indexOf("\r\n\r\n")
        val headers = if (splitIdx >= 0) rawHttpResponse.substring(0, splitIdx) else ""
        val rawBody = if (splitIdx >= 0) rawHttpResponse.substring(splitIdx + 4) else rawHttpResponse
        val isChunked = headers.contains("Transfer-Encoding: chunked", ignoreCase = true)
        val decodedBody = if (isChunked) decodeChunkedBody(rawBody) else rawBody
        val jsonStart = decodedBody.indexOf('{')
        val jsonEnd = decodedBody.lastIndexOf('}')
        return if (jsonStart >= 0 && jsonEnd > jsonStart) {
            runCatching { JSONObject(decodedBody.substring(jsonStart, jsonEnd + 1)) }.getOrNull()
        } else {
            null
        }
    }

    private fun decodeChunkedBody(chunked: String): String {
        val sb = StringBuilder(chunked.length)
        var idx = 0
        val len = chunked.length
        while (idx < len) {
            val lineEnd = chunked.indexOf('\n', idx).takeIf { it >= 0 } ?: break
            val sizeLine = chunked.substring(idx, lineEnd).trim().substringBefore(';').trim()
            val chunkSize = sizeLine.toIntOrNull(16) ?: break
            idx = lineEnd + 1
            if (chunkSize <= 0) break
            val chunkEnd = (idx + chunkSize).coerceAtMost(len)
            sb.append(chunked, idx, chunkEnd)
            idx = chunkEnd
            while (idx < len && (chunked[idx] == '\r' || chunked[idx] == '\n')) {
                idx++
            }
        }
        return if (sb.isNotEmpty()) sb.toString() else chunked
    }

    suspend fun resolveProxyGeo(host: String): GeoMeta? {
        if (host.isBlank()) return null
        val enriched = enrichNodeGeo(TunnelNode(host = host, port = 0))
        if (enriched.countryCode.isBlank() && enriched.timezone.isBlank()) return null
        return GeoMeta(
            country = enriched.country,
            countryCode = enriched.countryCode,
            city = enriched.city,
            lat = enriched.lat,
            lon = enriched.lon,
            timezone = enriched.timezone,
            isp = enriched.isp,
            isHostingOrProxy = enriched.isHostingOrProxy
        )
    }

    suspend fun resolveProxyTimezone(host: String): String {
        if (host.isBlank()) return ""
        return enrichNodeGeo(TunnelNode(host = host, port = 0)).timezone
    }

    private suspend fun enrichNodeGeo(node: TunnelNode): TunnelNode = withContext(Dispatchers.IO) {
        if (node.host.isBlank()) return@withContext node
        if (node.country.isNotBlank() && node.countryCode.isNotBlank() && node.timezone.isNotBlank() && node.lat != null && node.lon != null) {
            return@withContext node
        }
        val cached = geoCache[node.host]
        if (cached != null) {
            return@withContext node.copy(
                country = cached.country,
                countryCode = cached.countryCode,
                city = cached.city,
                lat = cached.lat,
                lon = cached.lon,
                timezone = cached.timezone,
                isp = cached.isp,
                isHostingOrProxy = cached.isHostingOrProxy
            )
        }

        val resolved = resolveGeoForUrl(
            "http://ip-api.com/json/${node.host}?fields=status,country,countryCode,city,lat,lon,timezone,isp,org,as,hosting,proxy"
        ) ?: resolveGeoWhois("https://ipwho.is/${node.host}")

        if (resolved != null) {
            geoCache[node.host] = resolved
            node.copy(
                country = resolved.country,
                countryCode = resolved.countryCode,
                city = resolved.city,
                lat = resolved.lat,
                lon = resolved.lon,
                timezone = resolved.timezone,
                isp = resolved.isp,
                isHostingOrProxy = resolved.isHostingOrProxy
            )
        } else {
            node
        }
    }

    private fun parseGeoIpApiJson(obj: JSONObject): GeoMeta? {
        if (obj.optString("status") != "success") return null
        val country = obj.optString("country").trim()
        val code = obj.optString("countryCode").trim().uppercase()
        val city = obj.optString("city").trim()
        val latVal = obj.optDouble("lat", Double.NaN).takeIf { !it.isNaN() }
        val lonVal = obj.optDouble("lon", Double.NaN).takeIf { !it.isNaN() }
        val timezone = obj.optString("timezone").trim()
        val isp = obj.optString("isp").ifBlank { obj.optString("org") }.trim()
        val orgAndAs = listOf(isp, obj.optString("org"), obj.optString("as"))
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val hostingOrProxy = obj.optBoolean("hosting", false) ||
            obj.optBoolean("proxy", false) ||
            isDatacenterIspOrOrg(orgAndAs)
        return GeoMeta(
            country = country,
            countryCode = code,
            city = city,
            lat = latVal,
            lon = lonVal,
            timezone = timezone,
            isp = isp,
            isHostingOrProxy = hostingOrProxy
        )
    }

    private fun parseGeoWhoisJson(obj: JSONObject): GeoMeta? {
        if (!obj.optBoolean("success", false)) return null
        val country = obj.optString("country").trim()
        val code = obj.optString("country_code").trim().uppercase()
        val city = obj.optString("city").trim()
        val latVal = obj.optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
        val lonVal = obj.optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
        val tzObj = obj.optJSONObject("timezone")
        val timezone = tzObj?.optString("id")?.trim().orEmpty()
        val connObj = obj.optJSONObject("connection")
        val isp = connObj?.optString("isp")?.trim().orEmpty()
        return GeoMeta(
            country = country,
            countryCode = code,
            city = city,
            lat = latVal,
            lon = lonVal,
            timezone = timezone,
            isp = isp,
            isHostingOrProxy = looksLikeDatacenterIsp(isp)
        )
    }

    private fun parseGeoFreeIpApiJson(obj: JSONObject): GeoMeta? {
        val code = obj.optString("countryCode").trim().uppercase()
        val tzArr = obj.optJSONArray("timeZones")
        val timezone = if (tzArr != null && tzArr.length() > 0) tzArr.optString(0).trim() else ""
        if (code.isBlank() && timezone.isBlank()) return null
        val country = obj.optString("countryName").trim()
        val city = obj.optString("cityName").trim()
        val latVal = obj.optDouble("latitude", Double.NaN).takeIf { !it.isNaN() }
        val lonVal = obj.optDouble("longitude", Double.NaN).takeIf { !it.isNaN() }
        return GeoMeta(
            country = country,
            countryCode = code,
            city = city,
            lat = latVal,
            lon = lonVal,
            timezone = timezone
        )
    }

    private fun resolveGeoForUrl(apiUrl: String): GeoMeta? = runCatching {
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2100
            readTimeout = 2100
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            parseGeoIpApiJson(JSONObject(reader.readText()))
        }
    }.getOrNull()

    private fun resolveGeoWhois(apiUrl: String): GeoMeta? = runCatching {
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2100
            readTimeout = 2100
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            parseGeoWhoisJson(JSONObject(reader.readText()))
        }
    }.getOrNull()

    private fun resolveGeoFreeIpApi(apiUrl: String): GeoMeta? = runCatching {
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 2100
            readTimeout = 2100
            requestMethod = "GET"
        }
        conn.inputStream.bufferedReader().use { reader ->
            parseGeoFreeIpApiJson(JSONObject(reader.readText()))
        }
    }.getOrNull()

    private fun relayBidirectional(a: Socket, b: Socket) {
        val t1 = Thread {
            pipeStream(a.getInputStream(), b.getOutputStream())
            runCatching { b.shutdownOutput() }
        }
        val t2 = Thread {
            pipeStream(b.getInputStream(), a.getOutputStream())
            runCatching { a.shutdownOutput() }
        }
        t1.start()
        t2.start()
        runCatching { t1.join() }
        runCatching { t2.join() }
    }

    private fun pipeStream(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                output.flush()
            }
        } catch (_: Throwable) {
            // Stream ended
        }
    }

    private fun readHeaderBlock(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(1024)
        var state = 0
        var count = 0
        while (count < 32 * 1024) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            count++
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray()
                state == 2 && b == '\n'.code -> return out.toByteArray()
                b == '\n'.code -> 2
                else -> 0
            }
        }
        return null
    }

    private fun readExactBytes(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val r = input.read(buf, offset, length - offset)
            if (r == -1) throw EOFException("Unexpected EOF")
            offset += r
        }
        return buf
    }

    private fun parseHostPort(authority: String, defaultPort: Int): Pair<String, Int> {
        val cleaned = authority.trim()
        val lastColon = cleaned.lastIndexOf(':')
        return if (lastColon > 0) {
            val host = cleaned.substring(0, lastColon).trim('[', ']')
            val port = cleaned.substring(lastColon + 1).toIntOrNull() ?: defaultPort
            host to port
        } else {
            cleaned to defaultPort
        }
    }

    private fun writeSimpleError(out: OutputStream, code: Int, message: String) {
        runCatching {
            val resp = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()
        }
    }

    private fun encodeBasicAuth(user: String, pass: String): String {
        val raw = "$user:$pass".toByteArray(StandardCharsets.UTF_8)
        return Base64.encodeToString(raw, Base64.NO_WRAP)
    }

    companion object {
        private const val PREFS_NAME = "blast_free_tunnel_prefs"
        private const val KEY_CUSTOM_POOL = "custom_proxy_pool"
        private const val KEY_USED_HOSTS = "recent_used_hosts"

        fun subnet24(host: String): String {
            val parts = host.trim().split('.')
            if (parts.size != 4) return ""
            val valid = parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
            return if (valid) "${parts[0]}.${parts[1]}.${parts[2]}" else ""
        }

        fun isDatacenterIspOrOrg(ispOrOrg: String): Boolean {
            if (ispOrOrg.isBlank()) return false
            val lower = ispOrOrg.lowercase()
            val datacenterKeywords = listOf(
                "amazon", "aws", "digitalocean", "hetzner", "ovh", "linode", "akamai",
                "vultr", "choopa", "google cloud", "microsoft", "azure", "alibaba",
                "tencent", "contabo", "oracle", "hostinger", "leaseweb", "m247",
                "datacamp", "cdn77", "scaleway", "kamatera", "ionos", "godaddy",
                "upcloud", "server", "hosting", "datacenter", "colocation", "vps",
                "cloud", "packet", "zenlayer", "cogent", "frantech", "buyvm",
                "cloudflare", "quadranet", "psychz", "multacom", "colocrossing",
                "serverius", "fdcservers", "sharktech", "tzulo", "terrahost",
                "greencloud", "racknerd", "melbicom", "gcore", "selectel", "timeweb",
                "vdsina", "aeza", "fly.io", "stark industries", "pq hosting"
            )
            return datacenterKeywords.any { lower.contains(it) }
        }

        fun parseNodeList(rawText: String, defaultProtocol: TunnelProtocol = TunnelProtocol.HTTP): List<TunnelNode> {
            if (rawText.isBlank()) return emptyList()
            val results = LinkedHashMap<String, TunnelNode>()
            rawText.lineSequence().forEach { line ->
                val node = parseSingleNode(line, defaultProtocol)
                if (node != null) {
                    results.putIfAbsent(node.uniqueKey, node)
                }
            }
            return results.values.toList()
        }

        fun parseSingleNode(rawLine: String, defaultProtocol: TunnelProtocol = TunnelProtocol.HTTP): TunnelNode? {
            var cleaned = rawLine.trim()
            if (cleaned.isEmpty() || cleaned.startsWith("#")) return null

            val lower = cleaned.lowercase()
            val protocol = when {
                lower.startsWith("socks5://") -> {
                    cleaned = cleaned.substring(9)
                    TunnelProtocol.SOCKS5
                }
                lower.startsWith("socks://") -> {
                    cleaned = cleaned.substring(8)
                    TunnelProtocol.SOCKS5
                }
                lower.startsWith("https://") -> {
                    cleaned = cleaned.substring(8)
                    TunnelProtocol.HTTPS
                }
                lower.startsWith("http://") -> {
                    cleaned = cleaned.substring(7)
                    TunnelProtocol.HTTP
                }
                else -> defaultProtocol
            }

            cleaned = cleaned.trimEnd('/')
            if (cleaned.contains('@')) {
                val credsPart = cleaned.substringBefore('@')
                val hostPart = cleaned.substringAfter('@')
                val hp = hostPart.split(':')
                if (hp.size != 2) return null
                val host = hp[0].trim()
                val port = hp[1].trim().toIntOrNull() ?: return null
                if (!ProxyParser.isValidProxyHost(host) || port !in 1..65535) return null
                val user = credsPart.substringBefore(':').trim()
                val pass = if (credsPart.contains(':')) credsPart.substringAfter(':').trim() else ""
                return TunnelNode(host = host, port = port, protocol = protocol, username = user, password = pass)
            }

            val parts = cleaned.split(':')
            if (parts.size != 2 && parts.size != 4) return null
            val host = parts[0].trim()
            val port = parts[1].trim().toIntOrNull() ?: return null
            if (!ProxyParser.isValidProxyHost(host) || port !in 1..65535) return null
            return if (parts.size == 4) {
                TunnelNode(
                    host = host,
                    port = port,
                    protocol = protocol,
                    username = parts[2].trim(),
                    password = parts[3].trim()
                )
            } else {
                TunnelNode(host = host, port = port, protocol = protocol)
            }
        }
    }
}
