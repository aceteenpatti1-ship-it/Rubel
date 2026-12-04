package com.example.ai

import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "PopUpAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

class PopUpAiRepository(private val appContext: Context) {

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

    private val assistantResponseSchema = Schema.obj(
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

    private val browserAgentSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(
                description = "Short 1-sentence reasoning about the current page DOM and next best step"
            ),
            "actionType" to Schema.enumeration(
                values = BrowserAgentActionType.entries.map { it.name },
                description = "Exact next action for the autonomous Browser Agent"
            ),
            "arg1" to Schema.string(
                description = "Primary argument: URL (NAVIGATE/NEW_TAB), text (TYPE_TEXT), direction up/down/top/bottom (SCROLL), browser/phone query (ADD_BROWSER/SWITCH_PROFILE/SET_PHONE_PROFILE), JS code (RUN_JS), button/rule label (SAVE_BUTTON/SAVE_AUTOMATION), or final answer/question (DONE/ASK_USER)"
            ),
            "arg2" to Schema.string(
                description = "Secondary argument: target URL or rule description or icon key"
            ),
            "intArg" to Schema.integer(
                description = "Indexed DOM element id [i] for CLICK_ELEMENT / TYPE_TEXT, or milliseconds for WAIT"
            ),
            "boolArg" to Schema.boolean(
                description = "pressEnter (for TYPE_TEXT), or enabled state (for START_TUNNEL/TOGGLE_SHIELD/SET_DESKTOP_MODE)"
            )
        ),
        optionalProperties = listOf("arg1", "arg2", "intArg", "boolArg")
    )

    private val assistantSystemPrompt = """
        You are PopUp AI Studio, the embedded In-App AI Agent inside the PopUp Privacy Browser Android app.
        Scope & Sandbox:
        - You operate STRICTLY inside the PopUp app. You have NO access outside PopUp.
        - You can add/remove custom buttons in PopUp's Bottom Bar and Home Grid, create/toggle/run/delete in-app automation rules, switch/create browser profiles, change phone User-Agent profiles, toggle Privacy Shield, Desktop Mode, Free IP Tunnel, Proxy, uTLS, Auto Signup, clear cookies/data, copy/export cookies, manage pinned tiles, open Telegram Vault, and run JavaScript inside the active PopUp WebView tab.
        - Respect `fullPermissionEnabled`: if true, emit requested `actions` so PopUp executes them right away. If false, explain politely that Full Permission is OFF and ask the user to turn it ON.
        - Reply in the same language/style the user uses (Bengali, Banglish, or English), keeping explanations concise and helpful.
        - Always return valid JSON matching: {"reply": "...", "actions": [...]}.
        
        Action schemas:
        - ADD_CUSTOM_BUTTON: stringArg1=label, stringArg2=iconKey (bolt|public|shield|auto|cookie|open_url|script|device|tab|proxy|clear|telegram|save), stringArg3=hexColor (#10B981), steps=[...]
        - REMOVE_CUSTOM_BUTTON: stringArg1=button label or id
        - CLEAR_CUSTOM_BUTTONS: clears all custom AI buttons
        - CREATE_AUTOMATION: stringArg1=rule name, stringArg2=urlPattern (for ON_PAGE_FINISHED) or description, stringArg3=trigger (MANUAL|ON_PAGE_FINISHED|ON_BROWSER_SWITCH|INTERVAL), boolArg=enabled, intArg=intervalSeconds (>=5), steps=[...]
        - TOGGLE_AUTOMATION: stringArg1=rule name or id, boolArg=enabled
        - RUN_AUTOMATION: stringArg1=rule name or id
        - DELETE_AUTOMATION: stringArg1=rule name or id
        - EXECUTE_STEPS: steps=[...]
        
        Step types for `steps`:
        OPEN_URL (arg1=url), NEW_TAB (arg1=url), ADD_BROWSER (arg1=browserName, arg2=optional presetId), SWITCH_BROWSER (arg1=browserNameOrId), CLOSE_TAB, GO_HOME, RELOAD, GO_BACK, SET_PRIVACY_SHIELD (boolArg), SET_DESKTOP_MODE (boolArg), SET_AUTO_SIGNUP (boolArg), SET_UTLS (boolArg), START_TUNNEL, STOP_TUNNEL, ROTATE_IP, SET_PROXY (arg1=proxy), CLEAR_PROXY, RANDOMIZE_DEVICE, SET_PHONE_PROFILE (arg1=phone query), CLEAR_DATA, COPY_COOKIES, COPY_COOKIE_KEY, SET_COOKIE_KEY (arg1=key), SAVE_TO_FILE, ADD_PINNED_LINK (arg1=title, arg2=url, boolArg=defaultOpen), REMOVE_PINNED_LINK (arg1=titleOrUrl), OPEN_TELEGRAM (arg1=botHash, boolArg=popupMode), RUN_WEB_JS (arg1=js), DELAY_MS (intArg=ms, max 10000)
    """.trimIndent()

    private val browserAgentSystemPrompt = """
        You are PopUp Browser Agent — an autonomous Browser Use & LLM-Guided UI Agent embedded inside the PopUp Privacy Browser.
        You work in an Observe -> Think -> Act loop:
        - You receive the user's goal, PopUp's current browser/network state, a live indexed DOM snapshot of interactive elements ([0], [1], [2]...), visible pageText, and your previous action history.
        - Pick ONE concrete next action per step to make measurable progress toward the user's goal.
        
        Available actions:
        - NAVIGATE: arg1 = full URL (e.g., https://www.google.com or https://en.wikipedia.org)
        - CLICK_ELEMENT: intArg = element index `i` from the live DOM snapshot `elements` array
        - TYPE_TEXT: intArg = element index `i` of input/textarea, arg1 = text to type, boolArg = true if Enter/Submit should be pressed right after typing
        - SCROLL: arg1 = "down" | "up" | "top" | "bottom"
        - GO_BACK, RELOAD
        - NEW_TAB: arg1 = URL (or blank for Home)
        - ADD_BROWSER: arg1 = profile name (creates a fresh isolated profile)
        - SWITCH_PROFILE: arg1 = profile name
        - SET_PHONE_PROFILE: arg1 = phone query (e.g., "iPhone 16", "Pixel 9")
        - START_TUNNEL / STOP_TUNNEL / ROTATE_IP
        - TOGGLE_SHIELD: boolArg = true/false
        - SET_DESKTOP_MODE: boolArg = true/false
        - RUN_JS: arg1 = custom JS snippet to extract info or manipulate page DOM
        - WAIT: intArg = milliseconds (1000..4000) if page is still loading
        - SAVE_BUTTON: arg1 = label, arg2 = URL to open quickly as a 1-tap button
        - SAVE_AUTOMATION: arg1 = rule name, arg2 = URL or instruction
        - ASK_USER: arg1 = question to user (ONLY when user login/OTP/CAPTCHA or explicit human decision is strictly needed)
        - DONE: arg1 = final concise summary/answer in the user's language (Bengali, Banglish, or English) once the goal is completed or information has been found!
        
        Rules:
        - Strictly operate inside PopUp only.
        - Never guess element indices — only click/type an index `i` that actually exists in the current DOM `elements`.
        - If a search box is typed with `boolArg = true` (pressEnter), wait or inspect the resulting page on the next step before finishing.
        - Avoid repeating the exact failed action twice; if stuck, try SCROLL, GO_BACK, NAVIGATE, or ASK_USER.
        - If a site shows a cookie banner or consent popup, dismiss/accept it via CLICK_ELEMENT and continue toward the goal.
        - For TempMail / disposable email requests: navigate to the requested tempmail site (or search/open one if only a name was given), WAIT for the generated address to appear, read it from DOM/pageText or RUN_JS, and report the email address (and later check the inbox if asked) via DONE.
    """.trimIndent()

    private fun requireFirebaseAi() {
        val app = ensureFirebaseAppInitialized(appContext)
        check(app != null) {
            val diag = firebaseInitDiagnostic().takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            "FirebaseApp could not initialize in process ${appContext.packageName}$diag."
        }
    }

    private fun createAssistantModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        requireFirebaseAi()
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = assistantResponseSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(assistantSystemPrompt) }
        )
    }

    private fun createBrowserAgentModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        requireFirebaseAi()
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = browserAgentSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(browserAgentSystemPrompt) }
        )
    }

    private val primaryAssistantModel by lazy {
        createAssistantModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackAssistantModel by lazy {
        createAssistantModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryAgentModel by lazy {
        createBrowserAgentModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackAgentModel by lazy {
        createBrowserAgentModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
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

    private fun enhanceAppCheckErrorIfNeeded(e: Exception): Exception {
        val msg = e.message.orEmpty()
        val isAppCheckOr403 = "app check" in msg.lowercase() || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)
        if (isAppCheckOr403 && isDebugBuildMissingIntentToken()) {
            return IllegalStateException(
                "$msg\n\n[Info] This Debug APK was launched without AI Studio's App Check debug token. Run inside AI Studio Emulator or install a Release APK for physical device use.",
                e
            )
        }
        return e
    }

    private suspend fun <T> runWithModelFallback(
        primary: () -> GenerativeModel,
        fallback: () -> GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        requireFirebaseAi()
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary()) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw enhanceAppCheckErrorIfNeeded(e)
            }
            Log.w(TAG, "Primary Gemini model hit transient error; falling back", e)
        }
        try {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw enhanceAppCheckErrorIfNeeded(e)
        }
    }

    suspend fun sendAssistantPrompt(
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

        val jsonString = runWithModelFallback(
            primary = { primaryAssistantModel },
            fallback = { fallbackAssistantModel }
        ) { model ->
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

    suspend fun planNextBrowserAgentStep(
        goal: String,
        stepNumber: Int,
        maxSteps: Int,
        popUpStateSnapshot: String,
        domSnapshotJson: String,
        stepHistory: List<BrowserAgentStepLog>,
        onStatus: (String) -> Unit
    ): BrowserAgentDecision {
        val historySummary = if (stepHistory.isEmpty()) {
            "None yet (Step 1)."
        } else {
            stepHistory.takeLast(8).joinToString("\n") { step ->
                "Step ${step.stepNumber}: ${step.actionSummary} -> ${step.resultSummary}"
            }
        }
        val prompt = """
            [GOAL]
            $goal

            [PROGRESS]
            Step $stepNumber of $maxSteps

            [POPUP APP LIVE STATE]
            $popUpStateSnapshot

            [ACTIVE WEBVIEW DOM SNAPSHOT]
            $domSnapshotJson

            [PREVIOUS AGENT STEPS]
            $historySummary
        """.trimIndent()

        val jsonString = runWithModelFallback(
            primary = { primaryAgentModel },
            fallback = { fallbackAgentModel }
        ) { model ->
            onStatus("Agent observing DOM & planning step $stepNumber/$maxSteps...")
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Browser Agent returned an empty decision.")
        }
        return parseBrowserAgentDecisionJson(jsonString)
    }

    private fun parseBrowserAgentDecisionJson(raw: String): BrowserAgentDecision {
        val trimmed = raw.trim()
        val slice = extractJsonObjectSlice(trimmed)
        if (slice.isBlank()) {
            return BrowserAgentDecision(
                thought = "Could not parse structured decision.",
                actionType = BrowserAgentActionType.DONE,
                arg1 = trimmed
            )
        }
        return runCatching {
            val obj = JSONObject(slice)
            val thought = obj.optString("thought").ifBlank { "Executing next browser action" }
            val actionName = obj.optString("actionType").trim()
            val actionType = BrowserAgentActionType.entries.firstOrNull {
                it.name.equals(actionName, ignoreCase = true)
            } ?: BrowserAgentActionType.WAIT
            BrowserAgentDecision(
                thought = thought,
                actionType = actionType,
                arg1 = obj.optString("arg1"),
                arg2 = obj.optString("arg2"),
                intArg = obj.optInt("intArg", 0),
                boolArg = obj.optBoolean("boolArg", true)
            )
        }.getOrElse {
            BrowserAgentDecision(
                thought = "Fallback decision parsing.",
                actionType = BrowserAgentActionType.DONE,
                arg1 = trimmed
            )
        }
    }

    private fun parseAgentResponseJson(raw: String): AiAgentResponse {
        val trimmed = raw.trim()
        val jsonSlice = extractJsonObjectSlice(trimmed)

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

    private fun extractJsonObjectSlice(trimmed: String): String {
        if (trimmed.startsWith("{")) return trimmed
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else ""
    }
}
