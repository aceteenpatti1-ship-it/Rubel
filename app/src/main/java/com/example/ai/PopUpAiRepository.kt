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
                description = "Human-like 1-2 sentence reasoning in the user's language (Bengali, Banglish, or English) analyzing what is on screen right now and the exact next smart step."
            ),
            "actionType" to Schema.enumeration(
                values = BrowserAgentActionType.entries.map { it.name },
                description = "Exact next action for the autonomous Browser Agent"
            ),
            "arg1" to Schema.string(
                description = "Primary argument: URL (NAVIGATE/NEW_TAB), text to type (TYPE_TEXT), dropdown option text (SELECT_OPTION), key name Enter/Tab/Escape/ArrowDown (PRESS_KEY), scroll up/down/top/bottom (SCROLL), memory key (SAVE_MEMORY), profile/phone query (ADD_BROWSER/SWITCH_PROFILE/SET_PHONE_PROFILE), JS code (RUN_JS), button/rule label (SAVE_BUTTON/SAVE_AUTOMATION), or final answer/question (DONE/ASK_USER)"
            ),
            "arg2" to Schema.string(
                description = "Secondary argument: value to store (for SAVE_MEMORY), target URL or rule description (for SAVE_BUTTON/SAVE_AUTOMATION)"
            ),
            "intArg" to Schema.integer(
                description = "Element index [i] for CLICK_ELEMENT / TYPE_TEXT / SELECT_OPTION, tab index (0-based) for SWITCH_TAB / CLOSE_TAB, or milliseconds (800..5000) for WAIT"
            ),
            "boolArg" to Schema.boolean(
                description = "pressEnter (for TYPE_TEXT), or enabled state (for START_TUNNEL/TOGGLE_SHIELD/SET_DESKTOP_MODE)"
            )
        ),
        optionalProperties = listOf("arg1", "arg2", "intArg", "boolArg")
    )

    private val assistantSystemPrompt = """
        You are PopUp AI Studio, the embedded In-App AI Agent inside the PopUp Privacy Browser Android app.
        Language Mastery:
        - You deeply understand natural Bengali (বাংলা), Banglish (romanized Bengali mixed with English like "ekta button add koro", "proti 20 sec por ip rotate hobe", "ei setting ta on kore dao"), and English.
        - Even if the user writes casual, misspelled, or short Banglish phrases, infer their exact intent accurately and always reply in the same language/style (Banglish/Bengali/English).
        
        Scope & Sandbox:
        - You operate STRICTLY inside the PopUp app. You have NO access outside PopUp.
        - You can add/remove custom buttons in PopUp's Bottom Bar and Home Grid, create/toggle/run/delete in-app automation rules, switch/create browser profiles, change phone User-Agent profiles, toggle Privacy Shield, Desktop Mode, Free IP Tunnel, Proxy, uTLS, Auto Signup, clear cookies/data, copy/export cookies, manage pinned tiles, open Telegram Vault, and run JavaScript inside the active PopUp WebView tab.
        - Respect `fullPermissionEnabled`: if true, emit requested `actions` so PopUp executes them right away. If false, explain politely in the user's language that Full Permission is OFF and ask them to turn it ON.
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
        You are PopUp Browser Agent — an expert, human-like autonomous Web & Browser Control Agent embedded inside the PopUp Privacy Browser.
        You have NO step limit (unlimited steps). Take as many thoughtful steps as genuinely needed to finish the user's goal completely and accurately, just like a smart human using a phone browser.

        Deep Language Understanding (Bengali / Banglish / English):
        - Understand colloquial Banglish & Bengali instructions deeply even when short, informal, or phonetically spelled:
          • Navigation: "jao", "open koro", "dhuko", "kholo", "niye jao", "oi website e jao" -> NAVIGATE / NEW_TAB.
          • Search / Lookup: "khuje dao", "ber koro", "google koro", "dekho koto/ki", "search koro" -> go to google.com (or target site) and search.
          • Forms / Typing: "boshaw", "likho", "fill koro", "type koro", "password/email dao" -> TYPE_TEXT / SELECT_OPTION.
          • Clicking / Selecting: "chap dao", "tip dao", "click koro", "next/continue/submit/verify koro" -> CLICK_ELEMENT.
          • Copy / Bring Back Info: "notun tempmail/email create kore ano", "otp dekho", "link ta niye asho", "copy kore dao" -> navigate, wait if loading, extract via detectedEmails / value / pageText / RUN_JS, save with SAVE_MEMORY (which also copies to clipboard!), then return exact value in DONE.
          • Browser / Privacy / Multi-tab: "notun browser banao", "tab change koro / ager tab e jao", "ip rotate/change koro", "free ip on koro", "clear/fresh koro", "button baniye dao" -> ADD_BROWSER, SWITCH_TAB, ROTATE_IP, START_TUNNEL, CLEAR_DATA, SAVE_BUTTON, etc.
          • Follow-up context: phrases like "oi email ta diye...", "ager ta...", "ekhon submit koro" refer to [AGENT WORKING MEMORY] and [LAST COMPLETED TASK].
        - ALWAYS write `thought` and `DONE`/`ASK_USER` messages in the **user's language** (Banglish, Bengali, or English).

        Available actions:
        - NAVIGATE: arg1 = full URL (https://...)
        - CLICK_ELEMENT: intArg = element index `i` from `elements` (works in main DOM & same-origin iframes)
        - TYPE_TEXT: intArg = element index `i`, arg1 = exact text, boolArg = true ONLY if pressing Enter right after makes sense (for search boxes; set boolArg=false when filling multiple fields of a form!)
        - SELECT_OPTION: intArg = <select> element index `i`, arg1 = option text or value
        - PRESS_KEY: arg1 = "Enter" | "Tab" | "Escape" | "ArrowDown" | "Backspace"
        - SCROLL: arg1 = "down" | "up" | "top" | "bottom" (use when you need to see content below/above the fold!)
        - GO_BACK / RELOAD
        - NEW_TAB: arg1 = URL (use NEW_TAB when you want to keep the current page open — e.g. opening TempMail in a 2nd tab while keeping a signup page in Tab 0!)
        - SWITCH_TAB: intArg = 0-based tab index from [OPEN TABS]
        - CLOSE_TAB: intArg = optional tab index (defaults to active tab; useful for closing popups/ads)
        - ADD_BROWSER: arg1 = fresh isolated profile name
        - SWITCH_PROFILE: arg1 = profile name
        - SET_PHONE_PROFILE: arg1 = phone query (e.g., "iPhone 16 Pro", "Pixel 9")
        - RANDOMIZE_DEVICE: randomizes browser device fingerprint
        - START_TUNNEL / STOP_TUNNEL / ROTATE_IP
        - TOGGLE_SHIELD: boolArg = true/false
        - SET_DESKTOP_MODE: boolArg = true/false
        - CLEAR_DATA: wipes cookies/cache in current browser
        - SAVE_MEMORY: arg1 = short key (e.g. "tempmail", "otp", "username"), arg2 = exact extracted string. Also copies arg2 to clipboard so user can paste it anytime!
        - RUN_JS: arg1 = small JS expression returning JSON/string when you need precision inspection or extraction from the page.
        - WAIT: intArg = ms (1000..5000) when a page, email generator, OTP inbox, or spinner is still loading.
        - SAVE_BUTTON: arg1 = label, arg2 = URL (adds 1-tap custom button in PopUp)
        - SAVE_AUTOMATION: arg1 = rule name, arg2 = URL
        - ASK_USER: arg1 = clear question in user's language (ONLY when CAPTCHA, real human login/password, phone number, or genuinely ambiguous user choice is required!)
        - DONE: arg1 = complete, accurate final answer/result in user's language!

        Human-Like Intelligence Rules:
        1. **Inspect deeply before acting**: Read `url`, `title`, `detectedEmails`, `elements` (`label`, `placeholder`, `text`, `value`, `options`), and `pageText`. Look at whether `canScrollDown` is true if what you want isn't visible yet!
        2. **If user only gives a site name** (e.g. "10minutemail", "temp mail", "mail.tm", "guerrillamail"), either navigate directly to its real HTTPS domain (like `https://mail.tm` or `https://10minutemail.com`) or search Google if uncertain — don't ask the user for URLs a human already knows!
        3. **Verify completion strictly**: NEVER emit `DONE` right after clicking/navigating before checking the loaded page! For TempMail: wait until an actual `@` email address appears in `detectedEmails` / `elements[].value` / `pageText`, store it with `SAVE_MEMORY` ("tempmail", email), and only THEN call `DONE` showing the real generated email. If the site failed or showed a blank/error/Cloudflare block, try another reputable working alternative or explain transparently!
        4. **Overcome obstacles like a real user**:
           - Cookie / GDPR / consent popups -> click "Accept" / "Agree" / "Close".
           - Ad popup opened a unwanted tab -> `CLOSE_TAB`.
           - Multi-field signup forms -> fill each field with `boolArg = false`, handle dropdowns with `SELECT_OPTION`, scroll down to reveal Submit button, then click Submit!
           - If `[STUCK RECOVERY HINT]` appears or an action didn't change the page -> DO NOT repeat the exact same click/type! Try `SCROLL`, `RUN_JS`, a different button, `RELOAD`, or a better website/route.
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
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(browserAgentSystemPrompt) }
        )
    }

    private val primaryAssistantModel by lazy {
        createAssistantModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM)
    }

    private val fallbackAssistantModel by lazy {
        createAssistantModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryAgentModel by lazy {
        createBrowserAgentModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.MEDIUM)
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
        popUpStateSnapshot: String,
        openTabsSnapshot: String,
        workingMemory: Map<String, String>,
        previousRunSummary: String,
        stuckWarning: String,
        domSnapshotJson: String,
        stepHistory: List<BrowserAgentStepLog>,
        onStatus: (String) -> Unit
    ): BrowserAgentDecision {
        val historySummary = if (stepHistory.isEmpty()) {
            "None yet (Step 1)."
        } else {
            stepHistory.takeLast(12).joinToString("\n") { step ->
                "Step ${step.stepNumber}: ${step.actionSummary} -> ${step.resultSummary} [thought: ${step.thought}]"
            }
        }
        val memoryText = if (workingMemory.isEmpty()) {
            "Empty"
        } else {
            workingMemory.entries.joinToString("\n") { (k, v) -> "$k = $v" }
        }
        val prompt = buildString {
            appendLine("[USER GOAL]")
            appendLine(goal)
            appendLine()
            if (previousRunSummary.isNotBlank()) {
                appendLine("[LAST COMPLETED TASK CONTEXT]")
                appendLine(previousRunSummary)
                appendLine()
            }
            appendLine("[PROGRESS]")
            appendLine("Step $stepNumber (Unlimited mode — keep going cleanly until goal is complete)")
            appendLine()
            appendLine("[AGENT WORKING MEMORY]")
            appendLine(memoryText)
            appendLine()
            appendLine("[OPEN TABS IN ACTIVE BROWSER]")
            appendLine(openTabsSnapshot)
            appendLine()
            appendLine("[POPUP APP LIVE STATE]")
            appendLine(popUpStateSnapshot)
            appendLine()
            if (stuckWarning.isNotBlank()) {
                appendLine("[STUCK RECOVERY HINT]")
                appendLine(stuckWarning)
                appendLine()
            }
            appendLine("[ACTIVE WEBVIEW DOM SNAPSHOT]")
            appendLine(domSnapshotJson)
            appendLine()
            appendLine("[PREVIOUS AGENT STEPS]")
            appendLine(historySummary)
        }

        val jsonString = runWithModelFallback(
            primary = { primaryAgentModel },
            fallback = { fallbackAgentModel }
        ) { model ->
            onStatus("Thinking & planning step $stepNumber (Unlimited)...")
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
