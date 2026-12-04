package com.example.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class AgentHttpResponse(
    val ok: Boolean,
    val statusCode: Int,
    val body: String,
    val error: String = ""
)

object AgentHttpTool {

    private const val MAX_RESPONSE_CHARS = 16_000
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    /**
     * Executes an HTTP/HTTPS request cleanly from PopUp Browser Agent.
     * Supports optional JSON configuration in [payloadJson]:
     * {
     *   "method": "GET" | "POST" | "PUT" | "DELETE",
     *   "headers": { "Authorization": "Bearer ..." },
     *   "body": { ... } or "..."
     * }
     * Or raw JSON string body directly when method is inferred as POST.
     */
    suspend fun execute(rawUrl: String, payloadJson: String = ""): AgentHttpResponse = withContext(Dispatchers.IO) {
        val targetUrl = rawUrl.trim()
        if (!targetUrl.startsWith("http://", ignoreCase = true) && !targetUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext AgentHttpResponse(
                ok = false,
                statusCode = 0,
                body = "",
                error = "Only http:// or https:// URLs are supported."
            )
        }

        runCatching {
            val trimmedPayload = payloadJson.trim()
            var method = "GET"
            var bodyString: String? = null
            val headers = linkedMapOf(
                "Accept" to "application/json, text/plain, */*",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            )

            if (trimmedPayload.isNotEmpty()) {
                val obj = runCatching { JSONObject(trimmedPayload) }.getOrNull()
                if (obj != null && (obj.has("method") || obj.has("headers") || obj.has("body"))) {
                    method = obj.optString("method").trim().uppercase().ifBlank {
                        if (obj.has("body")) "POST" else "GET"
                    }
                    val hdrs = obj.optJSONObject("headers")
                    if (hdrs != null) {
                        val keys = hdrs.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = hdrs.optString(k)
                            if (k.isNotBlank() && v.isNotBlank()) {
                                headers[k] = v
                            }
                        }
                    }
                    if (obj.has("body") && !obj.isNull("body")) {
                        val rawBody = obj.get("body")
                        bodyString = rawBody.toString()
                    }
                } else {
                    method = "POST"
                    bodyString = trimmedPayload
                }
            }

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (bodyString != null && method in setOf("POST", "PUT", "PATCH", "DELETE")) {
                    doOutput = true
                    if (!headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                }
            }

            try {
                if (bodyString != null && conn.doOutput) {
                    OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                        writer.write(bodyString)
                        writer.flush()
                    }
                }

                val code = conn.responseCode
                val stream = if (code in 200..399) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = stream?.use { input ->
                    BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { reader ->
                        val sb = StringBuilder()
                        val buf = CharArray(2048)
                        while (sb.length < MAX_RESPONSE_CHARS) {
                            val n = reader.read(buf)
                            if (n <= 0) break
                            val remaining = MAX_RESPONSE_CHARS - sb.length
                            sb.append(buf, 0, minOf(n, remaining))
                        }
                        sb.toString()
                    }
                }.orEmpty()

                AgentHttpResponse(
                    ok = code in 200..299,
                    statusCode = code,
                    body = body,
                    error = if (code in 200..299) "" else "HTTP $code"
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse { e ->
            AgentHttpResponse(
                ok = false,
                statusCode = 0,
                body = "",
                error = e.localizedMessage ?: "HTTP request failed"
            )
        }
    }
}
