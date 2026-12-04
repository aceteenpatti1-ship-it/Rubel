package com.example.ai

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "PopUpAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val CLAUDE_ENDPOINT = "https://api.anthropic.com/v1/messages"
private const val CLAUDE_MODEL = "claude-sonnet-4-20250514"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class PopUpAiRepository {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val stepSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = AiStepType.entries.map { it.name },
                description = "Atomic PopUp in-app action step type"
            ),
            "arg1" to Schema.string(
                description = "Primary string argument (URL, browser name, proxy string, JS script, phone query, cookie key, pinned link title, or Telegram bot hash)"
            ),
            "arg2" to Schema.string(
                description = "Secondary string argument (pinned link URL, browser preset id)"
            ),
            "boolArg" to Schema.boolean(
                description = "Boolean toggle argument (enabled/disabled or defaultOpen)"
            ),
            "intArg" to Schema.integer(
                description = "Integer argument (delay milliseconds for DELAY_MS)"
            )
        ),
        optionalProperties = listOf("arg1", "arg2", "boolArg", "intArg")
    )

    private val actionSchema = Schema.obj(
        properties = mapOf(
            "type" to Schema.enumeration(
                values = AiActionType.entries.map { it.name },
                description = "High-level PopUp mutation or execution action"
            ),
            "stringArg1" to Schema.string(
                description = "Button label (for ADD_CUSTOM_BUTTON/REMOVE_CUSTOM_BUTTON) or Rule name (for CREATE/TOGGLE/RUN/DELETE_AUTOMATION)"
            ),
            "stringArg2" to Schema.string(
                description = "Icon key (bolt, public, shield, auto, cookie, open_url, script, device, tab, proxy, clear, telegram, save) or urlPattern (for ON_PAGE_FINISHED) or rule description"
            ),
            "stringArg3" to Schema.string(
                description = "Accent color hex like #10B981 (for ADD_CUSTOM_BUTTON) or trigger type: MANUAL, ON_PAGE_FINISHED, ON_BROWSER_SWITCH, INTERVAL"
            ),
            "boolArg" to Schema.boolean(
                description = "Enabled flag for automation toggle/creation"
            ),
            "intArg" to Schema.integer(
                description = "Interval seconds for INTERVAL trigger (minimum 5)"
            ),
            "steps" to Schema.array(
                items = stepSchema,
                description = "Ordered PopUp steps to execute immediately or attach to a button/automation"
            )
        ),
        optionalProperties = listOf("stringArg1", "stringArg2", "stringArg3", "boolArg", "intArg", "steps")
    )

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Clear response to the user in their language (Bengali, Banglish, or English)"
            ),
            "actions" to Schema.array(
                items = actionSchema,
                description = "List of in-app PopUp actions to execute or propose"
            )
        ),
        optionalProperties = listOf("actions")
    )

    private val systemPrompt = """
        You are the embedded In-App AI Agent inside the PopUp Privacy Browser Android app.
        Scope & Sandbox:
        - You operate STRICTLY inside the PopUp app. You have NO access outside PopUp.
        - You can add/remove custom buttons in PopUp's Bottom Bar and Home Grid, create/toggle/run/delete in-app automation rules, switch/create browser profiles, change phone User-Agent profiles, toggle Privacy Shield, Desktop Mode, Free IP Tunnel, Proxy, uTLS, Auto Signup, clear cookies/data, copy/export cookies, manage pinned tiles, open Telegram Vault, and run JavaScript inside the active PopUp WebView tab.
        - Respect the `fullPermissionEnabled` flag in the app state: if `fullPermissionEnabled` is true, emit the requested `actions` so PopUp executes them right away. If `fullPermissionEnabled` is false, explain politely that Full Permission is currently OFF and ask the user to turn it ON before you can modify PopUp (still return empty `actions` or proposed actions clearly).
        - Reply in the same language/style the user uses (Bengali, Banglish, or English), keeping explanations concise and helpful.
        - Always return valid JSON matching: {"reply": "...", "actions": [...]}.
        
        Action schemas:
        - ADD_CUSTOM_BUTTON: stringArg1=label, stringArg2=iconKey (bolt|public|shield|auto|cookie|open_url|script|device|tab|proxy|clear|telegram|save), stringArg3=hexColor (#10B981), steps=[...]
        - REMOVE_CUSTOM_BUTTON: stringArg1=button label or id
        - CLEAR_CUSTOM_BUTTONS: clears all custom AI buttons
        - CREATE_AUTOMATION: stringArg1=rule name, stringArg2=urlPattern (optional, for ON_PAGE_FINISHED) or description, stringArg3=trigger (MANUAL|ON_PAGE_FINISHED|ON_BROWSER_SWITCH|INTERVAL), boolArg=enabled (true), intArg=intervalSeconds (for INTERVAL, >=5), steps=[...]
        - TOGGLE_AUTOMATION: stringArg1=rule name or id, boolArg=enabled
        - RUN_AUTOMATION: stringArg1=rule name or id
        - DELETE_AUTOMATION: stringArg1=rule name or id
        - EXECUTE_STEPS: steps=[...] (runs steps immediately right now!)
        
        Step types for `steps`:
        - OPEN_URL (arg1=url)
        - NEW_TAB (arg1=url)
        - ADD_BROWSER (arg1=browserName, arg2=optional presetId)
        - SWITCH_BROWSER (arg1=browserNameOrId)
        - CLOSE_TAB
        - GO_HOME
        - RELOAD
        - GO_BACK
        - SET_PRIVACY_SHIELD (boolArg=true/false)
        - SET_DESKTOP_MODE (boolArg=true/false)
        - SET_AUTO_SIGNUP (boolArg=true/false)
        - SET_UTLS (boolArg=true/false)
        - START_TUNNEL
        - STOP_TUNNEL
        - ROTATE_IP
        - SET_PROXY (arg1=host:port or host:port:user:pass or socks5://...)
        - CLEAR_PROXY
        - RANDOMIZE_DEVICE
        - SET_PHONE_PROFILE (arg1=search query e.g. "iPhone 16", "Samsung S24", "Pixel 9")
        - CLEAR_DATA
        - COPY_COOKIES
        - COPY_COOKIE_KEY
        - SET_COOKIE_KEY (arg1=cookie key name)
        - SAVE_TO_FILE
        - ADD_PINNED_LINK (arg1=title, arg2=url, boolArg=defaultOpen)
        - REMOVE_PINNED_LINK (arg1=titleOrUrl)
        - OPEN_TELEGRAM (arg1=optional bot hash like #@Taskl1_bot, boolArg=popupMode)
        - RUN_WEB_JS (arg1=JavaScript code to run in active WebView tab)
        - DELAY_MS (intArg=milliseconds, max 10000)
    """.trimIndent()

    private fun createGeminiModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@PopUpAiRepository.responseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private val primaryGeminiModel by lazy {
        createGeminiModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackGeminiModel by lazy {
        createGeminiModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runGeminiWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryGeminiModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary Gemini model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackGeminiModel) }
    }

    suspend fun sendPrompt(
        provider: AiProvider,
        userPrompt: String,
        appContextSnapshot: String,
        recentHistory: List<AiChatMessage>,
        onStreamingStatus: (String) -> Unit
    ): AiAgentResponse {
        return when (provider) {
            AiProvider.GEMINI_AI_STUDIO -> sendWithGemini(
                userPrompt = userPrompt,
                appContextSnapshot = appContextSnapshot,
                recentHistory = recentHistory,
                onStreamingStatus = onStreamingStatus
            )
            AiProvider.CLAUDE_AI -> sendWithClaude(
                userPrompt = userPrompt,
                appContextSnapshot = appContextSnapshot,
                recentHistory = recentHistory,
                onStreamingStatus = onStreamingStatus
            )
        }
    }

    private suspend fun sendWithGemini(
        userPrompt: String,
        appContextSnapshot: String,
        recentHistory: List<AiChatMessage>,
        onStreamingStatus: (String) -> Unit
    ): AiAgentResponse {
        val historyContent = mutableListOf<Content>()
        recentHistory.takeLast(8).forEach { msg ->
            if (!msg.isError && msg.text.isNotBlank()) {
                val role = if (msg.isUser) "user" else "model"
                historyContent.add(content(role) { text(msg.text) })
            }
        }
        val combinedPrompt = """
            [POPUP APP LIVE STATE]
            $appContextSnapshot

            [USER REQUEST]
            $userPrompt
        """.trimIndent()

        val jsonString = runGeminiWithFallback { model ->
            val chat = model.startChat(history = historyContent)
            val buffer = StringBuilder()
            onStreamingStatus("AI Studio thinking...")
            chat.sendMessageStream(combinedPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingStatus("AI Studio writing (${buffer.length} chars)...")
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return parseAgentResponseJson(jsonString)
    }

    private suspend fun sendWithClaude(
        userPrompt: String,
        appContextSnapshot: String,
        recentHistory: List<AiChatMessage>,
        onStreamingStatus: (String) -> Unit
    ): AiAgentResponse = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.ANTHROPIC_API_KEY.trim()
        if (apiKey.isBlank() || apiKey == "MY_ANTHROPIC_API_KEY") {
            throw IllegalStateException(
                "Claude AI requires ANTHROPIC_API_KEY in the AI Studio Secrets panel (or switch to AI Studio Gemini which requires no key)."
            )
        }
        onStreamingStatus("Connecting to Claude AI...")

        val messagesArr = JSONArray()
        recentHistory.takeLast(8).forEach { msg ->
            if (!msg.isError && msg.text.isNotBlank()) {
                messagesArr.put(
                    JSONObject().apply {
                        put("role", if (msg.isUser) "user" else "assistant")
                        put("content", msg.text)
                    }
                )
            }
        }
        val combinedUserPrompt = """
            [POPUP APP LIVE STATE]
            $appContextSnapshot

            [USER REQUEST]
            $userPrompt

            Respond ONLY with raw JSON matching {"reply": "...", "actions": [...]}.
        """.trimIndent()
        messagesArr.put(
            JSONObject().apply {
                put("role", "user")
                put("content", combinedUserPrompt)
            }
        )

        val payload = JSONObject().apply {
            put("model", CLAUDE_MODEL)
            put("max_tokens", 4096)
            put("system", systemPrompt)
            put("messages", messagesArr)
        }

        val request = Request.Builder()
            .url(CLAUDE_ENDPOINT)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("content-type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    JSONObject(bodyStr).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty().ifBlank { "Claude HTTP ${response.code}" }
                throw IllegalStateException("Claude API error: $errMsg")
            }
            val root = JSONObject(bodyStr)
            val contentArr = root.optJSONArray("content") ?: JSONArray()
            val textBuilder = StringBuilder()
            for (i in 0 until contentArr.length()) {
                val block = contentArr.optJSONObject(i) ?: continue
                if (block.optString("type") == "text") {
                    textBuilder.append(block.optString("text"))
                }
            }
            val rawText = textBuilder.toString().trim()
            if (rawText.isBlank()) {
                throw IllegalStateException("Claude returned an empty response.")
            }
            parseAgentResponseJson(rawText)
        }
    }

    private fun parseAgentResponseJson(raw: String): AiAgentResponse {
        val trimmed = raw.trim()
        val jsonSlice = if (trimmed.startsWith("{")) {
            trimmed
        } else {
            val start = trimmed.indexOf('{')
            val end = trimmed.lastIndexOf('}')
            if (start >= 0 && end > start) trimmed.substring(start, end + 1) else ""
        }

        if (jsonSlice.isBlank()) {
            return AiAgentResponse(reply = trimmed, actions = emptyList())
        }

        return runCatching {
            val obj = JSONObject(jsonSlice)
            val reply = obj.optString("reply").ifBlank { trimmed }
            val actionsArr = obj.optJSONArray("actions") ?: JSONArray()
            val actions = buildList {
                for (i in 0 until actionsArr.length()) {
                    val actObj = actionsArr.optJSONObject(i) ?: continue
                    val typeName = actObj.optString("type").trim()
                    val actionType = AiActionType.entries.firstOrNull {
                        it.name.equals(typeName, ignoreCase = true)
                    } ?: continue
                    val stepsArr = actObj.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (s in 0 until stepsArr.length()) {
                            val stepObj = stepsArr.optJSONObject(s) ?: continue
                            val stName = stepObj.optString("type").trim()
                            val stType = AiStepType.entries.firstOrNull {
                                it.name.equals(stName, ignoreCase = true)
                            } ?: continue
                            add(
                                AiStep(
                                    type = stType,
                                    arg1 = stepObj.optString("arg1"),
                                    arg2 = stepObj.optString("arg2"),
                                    boolArg = stepObj.optBoolean("boolArg", true),
                                    intArg = stepObj.optInt("intArg", 0)
                                )
                            )
                        }
                    }
                    add(
                        AiAgentAction(
                            type = actionType,
                            stringArg1 = actObj.optString("stringArg1"),
                            stringArg2 = actObj.optString("stringArg2"),
                            stringArg3 = actObj.optString("stringArg3"),
                            boolArg = actObj.optBoolean("boolArg", true),
                            intArg = actObj.optInt("intArg", 0),
                            steps = steps
                        )
                    )
                }
            }
            AiAgentResponse(reply = reply, actions = actions)
        }.getOrElse {
            AiAgentResponse(reply = trimmed, actions = emptyList())
        }
    }
}
