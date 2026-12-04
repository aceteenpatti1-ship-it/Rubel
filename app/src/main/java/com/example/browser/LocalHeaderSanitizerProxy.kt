package com.example.browser

import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class UpstreamRoutingMode {
    DIRECT,
    UPSTREAM_HTTP_PROXY,
    UPSTREAM_SOCKS5_PROXY,
    UPSTREAM_HTTPS_PROXY
}

data class RequestSanitizerProfile(
    val browserId: String = "",
    val shieldEnabled: Boolean = true,
    val userAgent: String = "",
    val acceptLanguage: String = "en-US,en;q=0.9",
    val isAppleSafari: Boolean = false,
    val isFirefox: Boolean = false,
    val upstreamMode: UpstreamRoutingMode = UpstreamRoutingMode.DIRECT,
    val upstreamHost: String = "",
    val upstreamPort: Int = 0,
    val upstreamUsername: String = "",
    val upstreamPassword: String = "",
    val utlsLocalPort: Int = 0,
    val clientHintOverrides: Map<String, String> = emptyMap()
)

/**
 * Localhost MITM header-sanitizing HTTP/HTTPS proxy.
 *
 * Sits immediately downstream of Android WebView so every outgoing request from the active profile:
 * 1) Never leaks `X-Requested-With: <packageName>`.
 * 2) Strips Chromium-only Client Hints (`Sec-CH-UA*`) and `zstd` / `signed-exchange` headers on Safari/Firefox profiles.
 * 3) Synchronizes `Accept-Language` and `User-Agent` to the active browser's IP geo & device profile.
 * 4) Forwards traffic either into [UtlsEngineManager]'s local uTLS port (matching TLS + Akamai HTTP/2)
 *    or directly / through the active browser's upstream HTTP/HTTPS/SOCKS5 proxy / Free IP tunnel.
 */
class LocalHeaderSanitizerProxy(
    private val certAuthorityProvider: () -> LocalCertAuthority
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val startLock = Any()

    @Volatile
    var activeProfile: RequestSanitizerProfile = RequestSanitizerProfile()
        set(value) {
            val prev = field
            field = value
            if (prev.browserId.isNotBlank() && value.browserId.isNotBlank() && prev.browserId != value.browserId) {
                closeSocketsNotMatchingBrowser(value.browserId)
            }
        }

    private val activeSocketsByBrowser = ConcurrentHashMap<String, MutableSet<Socket>>()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var localPort: Int = 0

    private var acceptJob: Job? = null
    private var workerPool: ExecutorService? = null

    private val localCaClientSslFactory: SSLSocketFactory by lazy {
        certAuthorityProvider().createClientSslSocketFactoryTrustingLocalCa()
    }

    fun ensureStarted(): Int {
        val existing = serverSocket
        if (existing != null && !existing.isClosed && localPort > 0) {
            return localPort
        }
        synchronized(startLock) {
            val recheck = serverSocket
            if (recheck != null && !recheck.isClosed && localPort > 0) {
                return localPort
            }
            val ss = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
            serverSocket = ss
            localPort = ss.localPort
            val pool = Executors.newCachedThreadPool()
            workerPool = pool
            acceptJob = scope.launch {
                while (isActive && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        pool.execute { handleClientSocket(client) }
                    } catch (_: Throwable) {
                        if (ss.isClosed) break
                    }
                }
            }
            return localPort
        }
    }

    fun stop() {
        synchronized(startLock) {
            acceptJob?.cancel()
            acceptJob = null
            runCatching { serverSocket?.close() }
            serverSocket = null
            localPort = 0
            closeAllTrackedSockets()
            runCatching { workerPool?.shutdownNow() }
            workerPool = null
        }
    }

    private fun trackSocket(browserId: String, socket: Socket) {
        val key = browserId.ifBlank { "__default__" }
        val set = activeSocketsByBrowser.computeIfAbsent(key) {
            Collections.newSetFromMap(ConcurrentHashMap<Socket, Boolean>())
        }
        set.add(socket)
    }

    private fun untrackSocket(browserId: String, socket: Socket) {
        val key = browserId.ifBlank { "__default__" }
        activeSocketsByBrowser[key]?.remove(socket)
    }

    fun closeSocketsForBrowser(browserId: String) {
        val key = browserId.ifBlank { "__default__" }
        val sockets = activeSocketsByBrowser.remove(key) ?: return
        for (sock in sockets) {
            runCatching { sock.close() }
        }
    }

    fun closeSocketsNotMatchingBrowser(activeBrowserId: String) {
        if (activeBrowserId.isBlank()) return
        val keysToClose = activeSocketsByBrowser.keys.filter { it != activeBrowserId }
        for (key in keysToClose) {
            val sockets = activeSocketsByBrowser.remove(key) ?: continue
            for (sock in sockets) {
                runCatching { sock.close() }
            }
        }
    }

    private fun closeAllTrackedSockets() {
        val allKeys = activeSocketsByBrowser.keys.toList()
        for (key in allKeys) {
            val sockets = activeSocketsByBrowser.remove(key) ?: continue
            for (sock in sockets) {
                runCatching { sock.close() }
            }
        }
    }

    private fun handleClientSocket(client: Socket) {
        var boundBrowserId = ""
        try {
            client.soTimeout = 35_000
            runCatching { client.tcpNoDelay = true }
            val clientIn = BufferedInputStream(client.getInputStream(), 32 * 1024)
            val clientOut = client.getOutputStream()

            val headerBytes = readHeaderBlock(clientIn) ?: return
            val headerText = String(headerBytes, StandardCharsets.ISO_8859_1)
            val lines = headerText.split("\r\n", "\n").filter { it.isNotEmpty() }
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 3) return

            val method = parts[0].uppercase(Locale.US)
            val target = parts[1]
            val profile = activeProfile
            boundBrowserId = profile.browserId
            trackSocket(boundBrowserId, client)

            if (method == "CONNECT") {
                val (destHost, destPort) = parseHostPort(target, 443)
                handleHttpsConnect(client, clientOut, destHost, destPort, profile)
            } else {
                handlePlainHttp(clientIn, clientOut, method, target, lines, profile)
            }
        } catch (_: Throwable) {
            // Closed cleanly
        } finally {
            untrackSocket(boundBrowserId, client)
            runCatching { client.close() }
        }
    }

    private fun handleHttpsConnect(
        rawClient: Socket,
        rawClientOut: OutputStream,
        destHost: String,
        destPort: Int,
        profile: RequestSanitizerProfile
    ) {
        val upstreamSocket = openUpstreamTlsSocket(destHost, destPort, profile)
        if (upstreamSocket == null) {
            writeSimpleError(rawClientOut, 502, "Upstream Connection Failed")
            return
        }

        trackSocket(profile.browserId, upstreamSocket)
        rawClientOut.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1))
        rawClientOut.flush()

        val ca = certAuthorityProvider()
        val tlsClient = runCatching {
            ca.wrapClientSocketAsServer(rawClient, destHost)
        }.getOrElse {
            untrackSocket(profile.browserId, upstreamSocket)
            runCatching { upstreamSocket.close() }
            return
        }

        try {
            tlsClient.use { clientTls ->
                upstreamSocket.use { remoteTls ->
                    proxySanitizedHttpStream(clientTls, remoteTls, profile)
                }
            }
        } finally {
            untrackSocket(profile.browserId, upstreamSocket)
        }
    }

    private fun proxySanitizedHttpStream(
        clientSock: Socket,
        remoteSock: Socket,
        initialProfile: RequestSanitizerProfile
    ) {
        val clientIn = BufferedInputStream(clientSock.getInputStream(), 32 * 1024)
        val clientOut = clientSock.getOutputStream()
        val remoteIn = BufferedInputStream(remoteSock.getInputStream(), 32 * 1024)
        val remoteOut = remoteSock.getOutputStream()

        while (true) {
            val reqHeaderBytes = readHeaderBlock(clientIn) ?: break
            val reqText = String(reqHeaderBytes, StandardCharsets.ISO_8859_1)
            val reqLines = reqText.split("\r\n", "\n").filter { it.isNotEmpty() }
            if (reqLines.isEmpty()) break

            val latestProfile = activeProfile
            if (hasCrossBrowserMismatch(initialProfile.browserId, latestProfile.browserId)) {
                break
            }
            val profile = latestProfile.takeIf { it.browserId == initialProfile.browserId || initialProfile.browserId.isBlank() }
                ?: initialProfile
            val reqLineParts = reqLines[0].split(" ", limit = 3)
            val method = reqLineParts.getOrNull(0)?.uppercase(Locale.US) ?: "GET"

            val rawHeaderPairs = parseHeaderLines(reqLines.drop(1))
            val contentLength = rawHeaderPairs
                .firstOrNull { it.first.equals("Content-Length", ignoreCase = true) }
                ?.second?.toLongOrNull() ?: 0L
            val isChunkedReq = rawHeaderPairs.any {
                it.first.equals("Transfer-Encoding", ignoreCase = true) &&
                    it.second.contains("chunked", ignoreCase = true)
            }
            val isUpgradeReq = rawHeaderPairs.any {
                it.first.equals("Upgrade", ignoreCase = true)
            }

            val sanitizedHeaders = sanitizeHttpHeaders(rawHeaderPairs, profile)
            val rebuiltReq = buildString {
                append(reqLines[0]).append("\r\n")
                sanitizedHeaders.forEach { (k, v) ->
                    append(k).append(": ").append(v).append("\r\n")
                }
                append("\r\n")
            }
            remoteOut.write(rebuiltReq.toByteArray(StandardCharsets.ISO_8859_1))

            if (isChunkedReq) {
                relayChunkedBody(clientIn, remoteOut)
            } else if (contentLength > 0L) {
                relayFixedLength(clientIn, remoteOut, contentLength)
            }
            remoteOut.flush()

            // Read response(s) (skip informational 1xx except 101 Switching Protocols)
            var closeAfter = false
            while (true) {
                val respHeaderBytes = readHeaderBlock(remoteIn) ?: return
                val respText = String(respHeaderBytes, StandardCharsets.ISO_8859_1)
                val respLines = respText.split("\r\n", "\n").filter { it.isNotEmpty() }
                val statusLine = respLines.firstOrNull() ?: return
                val statusCode = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 200

                clientOut.write(respHeaderBytes)

                if (statusCode == 101 && isUpgradeReq) {
                    clientOut.flush()
                    relayRawBidirectional(clientIn, clientOut, remoteIn, remoteOut)
                    return
                }
                if (statusCode in 100..199) {
                    clientOut.flush()
                    continue
                }

                val respHeaders = parseHeaderLines(respLines.drop(1))
                val respChunked = respHeaders.any {
                    it.first.equals("Transfer-Encoding", ignoreCase = true) &&
                        it.second.contains("chunked", ignoreCase = true)
                }
                val respLen = respHeaders.firstOrNull {
                    it.first.equals("Content-Length", ignoreCase = true)
                }?.second?.toLongOrNull() ?: -1L
                val noBody = method == "HEAD" || statusCode == 204 || statusCode == 304

                if (!noBody) {
                    if (respChunked) {
                        relayChunkedBody(remoteIn, clientOut)
                    } else if (respLen > 0L) {
                        relayFixedLength(remoteIn, clientOut, respLen)
                    } else if (respLen < 0L) {
                        relayUntilEof(remoteIn, clientOut)
                        closeAfter = true
                    }
                }
                clientOut.flush()

                val connHdr = respHeaders.firstOrNull { it.first.equals("Connection", ignoreCase = true) }?.second.orEmpty()
                if (connHdr.contains("close", ignoreCase = true) ||
                    hasCrossBrowserMismatch(initialProfile.browserId, activeProfile.browserId)
                ) {
                    closeAfter = true
                }
                break
            }
            if (closeAfter) break
        }
    }

    private fun handlePlainHttp(
        clientIn: InputStream,
        clientOut: OutputStream,
        method: String,
        target: String,
        lines: List<String>,
        profile: RequestSanitizerProfile
    ) {
        val url = runCatching { URL(target) }.getOrNull()
        val rawHeaders = parseHeaderLines(lines.drop(1))
        val hostHeader = rawHeaders.firstOrNull { it.first.equals("Host", ignoreCase = true) }?.second.orEmpty()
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

        val sanitizedHeaders = sanitizeHttpHeaders(rawHeaders, profile)
        val isRelativePath = profile.utlsLocalPort > 0 || profile.upstreamMode == UpstreamRoutingMode.UPSTREAM_SOCKS5_PROXY
        val reqTarget = if (isRelativePath && url != null) {
            buildString {
                append(url.path.ifBlank { "/" })
                if (!url.query.isNullOrBlank()) append('?').append(url.query)
            }
        } else {
            target
        }

        val upstream = when {
            profile.utlsLocalPort > 0 -> openRawSocket("127.0.0.1", profile.utlsLocalPort)
            profile.upstreamMode == UpstreamRoutingMode.UPSTREAM_SOCKS5_PROXY ->
                openSocks5Tunnel(profile.upstreamHost, profile.upstreamPort, profile.upstreamUsername, profile.upstreamPassword, destHost, destPort)
            profile.upstreamMode == UpstreamRoutingMode.UPSTREAM_HTTP_PROXY ||
                profile.upstreamMode == UpstreamRoutingMode.UPSTREAM_HTTPS_PROXY ->
                openProxyBaseSocket(profile)
            else -> openRawSocket(destHost, destPort)
        } ?: run {
            writeSimpleError(clientOut, 502, "Upstream Connection Failed")
            return
        }

        upstream.use { remote ->
            val remoteOut = remote.getOutputStream()
            val headerBlock = buildString {
                append(method).append(' ').append(reqTarget).append(" HTTP/1.1\r\n")
                sanitizedHeaders.forEach { (k, v) ->
                    val lk = k.lowercase(Locale.US)
                    if (lk != "connection" && lk != "keep-alive") {
                        append(k).append(": ").append(v).append("\r\n")
                    }
                }
                append("Connection: close\r\n")
                if (!isRelativePath &&
                    (profile.upstreamUsername.isNotBlank() || profile.upstreamPassword.isNotBlank()) &&
                    profile.utlsLocalPort <= 0
                ) {
                    append("Proxy-Authorization: Basic ")
                        .append(encodeBasicAuth(profile.upstreamUsername, profile.upstreamPassword))
                        .append("\r\n")
                }
                append("\r\n")
            }
            remoteOut.write(headerBlock.toByteArray(StandardCharsets.ISO_8859_1))

            val contentLen = rawHeaders.firstOrNull { it.first.equals("Content-Length", ignoreCase = true) }
                ?.second?.toLongOrNull() ?: 0L
            val chunked = rawHeaders.any {
                it.first.equals("Transfer-Encoding", ignoreCase = true) &&
                    it.second.contains("chunked", ignoreCase = true)
            }
            if (chunked) {
                relayChunkedBody(clientIn, remoteOut)
            } else if (contentLen > 0L) {
                relayFixedLength(clientIn, remoteOut, contentLen)
            }
            remoteOut.flush()

            pipeStream(remote.getInputStream(), clientOut)
        }
    }

    private fun openUpstreamTlsSocket(
        destHost: String,
        destPort: Int,
        profile: RequestSanitizerProfile
    ): Socket? {
        if (profile.utlsLocalPort > 0) {
            val sock = openHttpConnectTunnel("127.0.0.1", profile.utlsLocalPort, "", "", false, destHost, destPort)
                ?: return null
            return runCatching {
                val ssl = localCaClientSslFactory.createSocket(sock, destHost, destPort, true) as SSLSocket
                ssl.soTimeout = 35_000
                applySni(ssl, destHost)
                ssl.startHandshake()
                ssl
            }.getOrElse {
                runCatching { sock.close() }
                null
            }
        }

        val tcp = when (profile.upstreamMode) {
            UpstreamRoutingMode.UPSTREAM_SOCKS5_PROXY ->
                openSocks5Tunnel(profile.upstreamHost, profile.upstreamPort, profile.upstreamUsername, profile.upstreamPassword, destHost, destPort)
            UpstreamRoutingMode.UPSTREAM_HTTP_PROXY ->
                openHttpConnectTunnel(profile.upstreamHost, profile.upstreamPort, profile.upstreamUsername, profile.upstreamPassword, useTls = false, destHost, destPort)
            UpstreamRoutingMode.UPSTREAM_HTTPS_PROXY ->
                openHttpConnectTunnel(profile.upstreamHost, profile.upstreamPort, profile.upstreamUsername, profile.upstreamPassword, useTls = true, destHost, destPort)
            UpstreamRoutingMode.DIRECT ->
                openRawSocket(destHost, destPort)
        } ?: return null

        return runCatching {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(tcp, destHost, destPort, true) as SSLSocket
            ssl.soTimeout = 35_000
            applySni(ssl, destHost)
            ssl.startHandshake()
            val hv = HttpsURLConnection.getDefaultHostnameVerifier()
            if (!hv.verify(destHost, ssl.session)) {
                throw SSLException("Hostname verification failed for $destHost")
            }
            ssl
        }.getOrElse {
            runCatching { tcp.close() }
            null
        }
    }

    private fun applySni(ssl: SSLSocket, destHost: String) {
        if (destHost.isBlank() || isLiteralIp(destHost)) return
        runCatching {
            val params = ssl.sslParameters
            params.serverNames = listOf(SNIHostName(destHost))
            ssl.sslParameters = params
        }
    }

    private fun openRawSocket(host: String, port: Int, connectTimeoutMs: Int = 8000): Socket? {
        return runCatching {
            Socket().apply {
                connect(InetSocketAddress(host, port), connectTimeoutMs)
                soTimeout = 35_000
                tcpNoDelay = true
            }
        }.getOrNull()
    }

    private fun openProxyBaseSocket(profile: RequestSanitizerProfile): Socket? {
        val raw = openRawSocket(profile.upstreamHost, profile.upstreamPort) ?: return null
        if (profile.upstreamMode != UpstreamRoutingMode.UPSTREAM_HTTPS_PROXY) return raw
        return runCatching {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(raw, profile.upstreamHost, profile.upstreamPort, true) as SSLSocket
            ssl.soTimeout = 35_000
            applySni(ssl, profile.upstreamHost)
            ssl.startHandshake()
            ssl
        }.getOrElse {
            runCatching { raw.close() }
            null
        }
    }

    private fun openHttpConnectTunnel(
        proxyHost: String,
        proxyPort: Int,
        username: String,
        password: String,
        useTls: Boolean,
        destHost: String,
        destPort: Int
    ): Socket? {
        val raw = openRawSocket(proxyHost, proxyPort) ?: return null
        val sock = if (useTls) {
            runCatching {
                val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                val ssl = sslFactory.createSocket(raw, proxyHost, proxyPort, true) as SSLSocket
                ssl.soTimeout = 35_000
                applySni(ssl, proxyHost)
                ssl.startHandshake()
                ssl
            }.getOrElse {
                runCatching { raw.close() }
                return null
            }
        } else {
            raw
        }

        return try {
            val out = sock.getOutputStream()
            val inp = BufferedInputStream(sock.getInputStream(), 4096)
            val req = buildString {
                append("CONNECT ").append(destHost).append(':').append(destPort).append(" HTTP/1.1\r\n")
                append("Host: ").append(destHost).append(':').append(destPort).append("\r\n")
                if (username.isNotBlank() || password.isNotBlank()) {
                    append("Proxy-Authorization: Basic ").append(encodeBasicAuth(username, password)).append("\r\n")
                }
                append("Proxy-Connection: keep-alive\r\n\r\n")
            }
            out.write(req.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()

            val respBytes = readHeaderBlock(inp) ?: run {
                sock.close()
                return null
            }
            val statusLine = String(respBytes, StandardCharsets.ISO_8859_1).lineSequence().firstOrNull().orEmpty()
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

    private fun openSocks5Tunnel(
        proxyHost: String,
        proxyPort: Int,
        username: String,
        password: String,
        destHost: String,
        destPort: Int
    ): Socket? {
        val sock = openRawSocket(proxyHost, proxyPort) ?: return null
        return try {
            val out = sock.getOutputStream()
            val inp = BufferedInputStream(sock.getInputStream(), 4096)
            val hasCreds = username.isNotBlank() || password.isNotBlank()
            out.write(if (hasCreds) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00))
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
                val uBytes = username.toByteArray(StandardCharsets.UTF_8)
                val pBytes = password.toByteArray(StandardCharsets.UTF_8)
                val auth = ByteArrayOutputStream().apply {
                    write(0x01)
                    write(uBytes.size and 0xFF)
                    write(uBytes)
                    write(pBytes.size and 0xFF)
                    write(pBytes)
                }
                out.write(auth.toByteArray())
                out.flush()
                val authResp = readExactBytes(inp, 2)
                if (authResp[1].toInt() != 0x00) {
                    sock.close()
                    return null
                }
            }

            val hostBytes = destHost.toByteArray(StandardCharsets.UTF_8)
            val req = ByteArrayOutputStream().apply {
                write(0x05)
                write(0x01)
                write(0x00)
                write(0x03)
                write(hostBytes.size and 0xFF)
                write(hostBytes)
                write((destPort shr 8) and 0xFF)
                write(destPort and 0xFF)
            }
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

    private fun parseHeaderLines(lines: List<String>): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>(lines.size)
        for (line in lines) {
            val idx = line.indexOf(':')
            if (idx <= 0) continue
            list.add(line.substring(0, idx).trim() to line.substring(idx + 1).trim())
        }
        return list
    }

    private fun readHeaderBlock(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(1024)
        var state = 0
        var count = 0
        while (count < 64 * 1024) {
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

    private fun readLineAscii(input: InputStream): String? {
        val out = ByteArrayOutputStream(64)
        while (out.size() < 4096) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else String(out.toByteArray(), StandardCharsets.ISO_8859_1)
            if (b == '\n'.code) {
                val arr = out.toByteArray()
                val len = if (arr.isNotEmpty() && arr[arr.lastIndex] == '\r'.code.toByte()) arr.size - 1 else arr.size
                return String(arr, 0, len, StandardCharsets.ISO_8859_1)
            }
            out.write(b)
        }
        return null
    }

    private fun relayFixedLength(input: InputStream, output: OutputStream, totalBytes: Long) {
        var remaining = totalBytes
        val buf = ByteArray(32 * 1024)
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            output.write(buf, 0, n)
            remaining -= n
        }
    }

    private fun relayChunkedBody(input: InputStream, output: OutputStream) {
        val buf = ByteArray(32 * 1024)
        while (true) {
            val sizeLine = readLineAscii(input) ?: break
            output.write((sizeLine + "\r\n").toByteArray(StandardCharsets.ISO_8859_1))
            val chunkSize = sizeLine.substringBefore(';').trim().toLongOrNull(16) ?: break
            if (chunkSize == 0L) {
                while (true) {
                    val trailer = readLineAscii(input) ?: break
                    output.write((trailer + "\r\n").toByteArray(StandardCharsets.ISO_8859_1))
                    if (trailer.isEmpty()) break
                }
                break
            }
            var remaining = chunkSize
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val n = input.read(buf, 0, toRead)
                if (n <= 0) return
                output.write(buf, 0, n)
                remaining -= n
            }
            val crlf = readLineAscii(input) ?: ""
            output.write((crlf + "\r\n").toByteArray(StandardCharsets.ISO_8859_1))
        }
    }

    private fun relayUntilEof(input: InputStream, output: OutputStream) {
        val buf = ByteArray(32 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            output.write(buf, 0, n)
        }
    }

    private fun relayRawBidirectional(
        inA: InputStream,
        outA: OutputStream,
        inB: InputStream,
        outB: OutputStream
    ) {
        val t1 = Thread { pipeStream(inA, outB) }
        val t2 = Thread { pipeStream(inB, outA) }
        t1.start()
        t2.start()
        runCatching { t1.join() }
        runCatching { t2.join() }
    }

    private fun pipeStream(input: InputStream, output: OutputStream) {
        val buf = ByteArray(32 * 1024)
        try {
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                output.write(buf, 0, read)
                output.flush()
            }
        } catch (_: Throwable) {
            // Stream finished
        }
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
            cleaned.substring(0, lastColon).trim('[', ']') to (cleaned.substring(lastColon + 1).toIntOrNull() ?: defaultPort)
        } else {
            cleaned.trim('[', ']') to defaultPort
        }
    }

    private fun isLiteralIp(host: String): Boolean {
        if (host.contains(':')) return true
        val parts = host.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }

    private fun writeSimpleError(out: OutputStream, code: Int, message: String) {
        runCatching {
            val resp = "HTTP/1.1 $code $message\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(StandardCharsets.ISO_8859_1))
            out.flush()
        }
    }

    private fun encodeBasicAuth(user: String, pass: String): String =
        Base64.encodeToString("$user:$pass".toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)

    companion object {
        private val CHROMIUM_CLIENT_HINT_HEADERS = setOf(
            "sec-ch-ua",
            "sec-ch-ua-mobile",
            "sec-ch-ua-platform",
            "sec-ch-ua-platform-version",
            "sec-ch-ua-arch",
            "sec-ch-ua-bitness",
            "sec-ch-ua-model",
            "sec-ch-ua-full-version",
            "sec-ch-ua-full-version-list",
            "sec-ch-ua-wow64",
            "sec-ch-ua-form-factors"
        )

        private val SAFARI_HEADER_ORDER = listOf(
            "host", "connection", "cache-control", "accept", "sec-fetch-site",
            "accept-encoding", "sec-fetch-mode", "user-agent", "accept-language",
            "sec-fetch-dest", "referer", "cookie"
        ).withIndex().associate { it.value to it.index }

        private val FIREFOX_HEADER_ORDER = listOf(
            "host", "user-agent", "accept", "accept-language", "accept-encoding",
            "referer", "connection", "upgrade-insecure-requests", "cookie",
            "sec-fetch-dest", "sec-fetch-mode", "sec-fetch-site", "sec-fetch-user",
            "cache-control"
        ).withIndex().associate { it.value to it.index }

        fun hasCrossBrowserMismatch(
            initialBrowserId: String,
            latestBrowserId: String
        ): Boolean = initialBrowserId.isNotBlank() &&
            latestBrowserId.isNotBlank() &&
            initialBrowserId != latestBrowserId

        fun sanitizeHttpHeaders(
            headers: List<Pair<String, String>>,
            profile: RequestSanitizerProfile
        ): List<Pair<String, String>> {
            val result = ArrayList<Pair<String, String>>(headers.size + 4)
            var hasAcceptLanguage = false
            var hasUserAgent = false
            val isChromium = !profile.isAppleSafari && !profile.isFirefox
            val hasExplicitChOverrides = profile.shieldEnabled && isChromium && profile.clientHintOverrides.isNotEmpty()
            val chOverrideByLower = if (hasExplicitChOverrides) {
                profile.clientHintOverrides.entries.associate { it.key.lowercase(Locale.US) to it.value }
            } else {
                emptyMap()
            }
            val seenChHeaders = HashSet<String>()

            for ((rawName, rawValue) in headers) {
                val lower = rawName.lowercase(Locale.US)

                // Always strip Android WebView package leak
                if (lower == "x-requested-with") continue

                // Hop-by-hop proxy headers should not leak upstream
                if (lower == "proxy-connection" || lower == "proxy-authorization") continue

                // Strip Chromium Client Hints on non-Chromium browsers (iOS Safari / Firefox)
                if (!isChromium && lower in CHROMIUM_CLIENT_HINT_HEADERS) {
                    continue
                }

                // Rewrite Chromium Client Hints so HTTP Sec-CH-UA* exactly matches spoofed UA & JS userAgentData
                if (hasExplicitChOverrides && lower in CHROMIUM_CLIENT_HINT_HEADERS) {
                    val overrideVal = chOverrideByLower[lower]
                    if (overrideVal != null) {
                        seenChHeaders.add(lower)
                        result.add(rawName to overrideVal)
                    }
                    continue
                }

                // Safari iOS WebKit header normalization
                if (profile.isAppleSafari) {
                    if (lower == "sec-fetch-user" || lower == "upgrade-insecure-requests") continue
                    if (lower == "accept-encoding") {
                        result.add(rawName to "gzip, deflate, br")
                        continue
                    }
                    if (lower == "accept" && rawValue.contains("text/html", ignoreCase = true)) {
                        result.add(rawName to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        continue
                    }
                }

                // Firefox header normalization (remove Chromium-only signed-exchange token)
                if (profile.isFirefox && lower == "accept" && rawValue.contains("text/html", ignoreCase = true)) {
                    result.add(rawName to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                    continue
                }

                if (lower == "user-agent") {
                    hasUserAgent = true
                    val uaVal = if (profile.shieldEnabled && profile.userAgent.isNotBlank()) profile.userAgent else rawValue
                    result.add(rawName to uaVal)
                    continue
                }

                if (lower == "accept-language") {
                    hasAcceptLanguage = true
                    val langVal = if (profile.shieldEnabled && profile.acceptLanguage.isNotBlank()) profile.acceptLanguage else rawValue
                    result.add(rawName to langVal)
                    continue
                }

                result.add(rawName to rawValue)
            }

            if (hasExplicitChOverrides) {
                for (lowEntropyName in listOf("Sec-CH-UA", "Sec-CH-UA-Mobile", "Sec-CH-UA-Platform")) {
                    val lowerKey = lowEntropyName.lowercase(Locale.US)
                    if (lowerKey !in seenChHeaders) {
                        val v = chOverrideByLower[lowerKey]
                        if (v != null) {
                            result.add(lowEntropyName to v)
                        }
                    }
                }
            }

            if (!hasUserAgent && profile.shieldEnabled && profile.userAgent.isNotBlank()) {
                result.add("User-Agent" to profile.userAgent)
            }
            if (!hasAcceptLanguage && profile.shieldEnabled && profile.acceptLanguage.isNotBlank()) {
                result.add("Accept-Language" to profile.acceptLanguage)
            }

            val orderTable = when {
                profile.isAppleSafari -> SAFARI_HEADER_ORDER
                profile.isFirefox -> FIREFOX_HEADER_ORDER
                else -> null
            } ?: return result

            return result.withIndex()
                .sortedWith(
                    compareBy<IndexedValue<Pair<String, String>>>(
                        { orderTable[it.value.first.lowercase(Locale.US)] ?: Int.MAX_VALUE },
                        { it.index }
                    )
                )
                .map { it.value }
        }
    }
}
