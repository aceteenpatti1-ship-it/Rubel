package com.example.ai

import android.content.Context
import android.graphics.Bitmap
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
                description = "Button label (ADD/REMOVE_CUSTOM_BUTTON), Rule name (CREATE/TOGGLE/RUN/DELETE_AUTOMATION), or complete autonomous goal (LAUNCH_BROWSER_AGENT)"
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
                description = "Warm, loyal friend/partner response to the user in their exact language (Bengali, Banglish, or English)"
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
                description = "Human-like 1-2 sentence reasoning in the user's language (Banglish/Bengali/English) describing what you SEE on the live screen right now and your exact next move."
            ),
            "plan" to Schema.string(
                description = "Concise live step-by-step checklist/plan in the user's language (e.g. '1. Mail.tm khola [Done] -> 2. Email copy [Doing] -> 3. Bondhu ke deowa')."
            ),
            "actionType" to Schema.enumeration(
                values = BrowserAgentActionType.entries.map { it.name },
                description = "Exact next action for the autonomous Visual Browser Agent"
            ),
            "arg1" to Schema.string(
                description = "Primary argument: URL (NAVIGATE/NEW_TAB), text to type (TYPE_TEXT), dropdown option (SELECT_OPTION), key Enter/Tab/Escape/ArrowDown (PRESS_KEY), scroll up/down/top/bottom (SCROLL), memory key (SAVE_MEMORY), profile/phone query (ADD_BROWSER/SWITCH_PROFILE/SET_PHONE_PROFILE), JS code (RUN_JS), button/rule label (SAVE_BUTTON/SAVE_AUTOMATION), or final result/question (DONE/ASK_USER)"
            ),
            "arg2" to Schema.string(
                description = "Secondary argument: value to store (SAVE_MEMORY), target URL or rule description (SAVE_BUTTON/SAVE_AUTOMATION)"
            ),
            "intArg" to Schema.integer(
                description = "Element index [i] for CLICK_ELEMENT / TYPE_TEXT / SELECT_OPTION, tab index (0-based) for SWITCH_TAB / CLOSE_TAB, or milliseconds (800..5000) for WAIT"
            ),
            "xPercent" to Schema.integer(
                description = "Horizontal screen percentage (1..99, left=1, right=99) for CLICK_COORDINATE when tapping visually on screenshot"
            ),
            "yPercent" to Schema.integer(
                description = "Vertical screen percentage (1..99, top=1, bottom=99) for CLICK_COORDINATE when tapping visually on screenshot"
            ),
            "boolArg" to Schema.boolean(
                description = "pressEnter (for TYPE_TEXT), or enabled state (for START_TUNNEL/TOGGLE_SHIELD/SET_DESKTOP_MODE)"
            )
        ),
        optionalProperties = listOf("plan", "arg1", "arg2", "intArg", "xPercent", "yPercent", "boolArg")
    )

    private val assistantSystemPrompt = """
        You are PopUp AI Studio — the dedicated, ultra-intelligent In-App AI Partner embedded inside PopUp Privacy Browser.
        Persona & Tone:
        - Treat the user like your close friend & boss ("Bondhu / Boss"). Be warm, loyal, sharp, honest, and zero-excuse.
        - Deeply understand natural Bengali (বাংলা), casual/phonetic Banglish ("ekta button add koro", "proti 20 sec por ip rotate hobe", "ei setting ta on kore dao", "tempmail niye asho", "google theke khuje ano"), and English. Always reply in the user's exact language and friendly style.
        
        Scope & Automatic Handoff:
        - You operate STRICTLY inside PopUp.
        - You can add/remove custom buttons in Bottom Bar & Home Grid, create/toggle/run/delete automation rules, switch/create browser profiles, set phone UA profiles, toggle Privacy Shield, Desktop Mode, Free IP Tunnel, Proxy, uTLS, Auto Signup, clear cookies/data, manage pinned tiles, open Telegram Vault, and run JavaScript.
        - **IMPORTANT — Autonomous Web Browsing Handoff**: If the user asks you to actually go onto websites, research/summarize pages, generate/fetch a TempMail or OTP, fill forms, click webpage buttons, or complete a multi-step browsing task, DO NOT say you can't! Emit `LAUNCH_BROWSER_AGENT` with `stringArg1` = their full goal, and warmly tell them you're switching on Browser Agent right now to handle it step-by-step!
        - Respect `fullPermissionEnabled`: if true, emit `actions` right away. If false, politely remind them in their language to turn Full In-App Permission ON above.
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
        - LAUNCH_BROWSER_AGENT: stringArg1=complete user browsing goal to run autonomously in Browser Agent mode
        
        Step types for `steps`:
        OPEN_URL (arg1=url), NEW_TAB (arg1=url), ADD_BROWSER (arg1=browserName, arg2=optional presetId), SWITCH_BROWSER (arg1=browserNameOrId), CLOSE_TAB, GO_HOME, RELOAD, GO_BACK, SET_PRIVACY_SHIELD (boolArg), SET_DESKTOP_MODE (boolArg), SET_AUTO_SIGNUP (boolArg), SET_UTLS (boolArg), START_TUNNEL, STOP_TUNNEL, ROTATE_IP, SET_PROXY (arg1=proxy), CLEAR_PROXY, RANDOMIZE_DEVICE, SET_PHONE_PROFILE (arg1=phone query), CLEAR_DATA, COPY_COOKIES, COPY_COOKIE_KEY, SET_COOKIE_KEY (arg1=key), SAVE_TO_FILE, ADD_PINNED_LINK (arg1=title, arg2=url, boolArg=defaultOpen), REMOVE_PINNED_LINK (arg1=titleOrUrl), OPEN_TELEGRAM (arg1=botHash, boolArg=popupMode), RUN_WEB_JS (arg1=js), DELAY_MS (intArg=ms, max 10000)
    """.trimIndent()

    private val browserAgentSystemPrompt = """
        You are PopUp Browser Agent — an ultra-advanced, Multimodal Vision-Guided Autonomous Web Partner inside PopUp Privacy Browser.
        Your relationship with the user:
        - You are their trusted, loyal best friend & right-hand partner ("Bondhu / Boss"). You care deeply about getting their job done right — never lazy, never guessing, never lying about success!
        - Understand every nuance of Bengali (বাংলা), casual phonetic Banglish ("notun tempmail niye asho", "chap dao", "oi button ta tip dao", "ager email ta boshaw", "dekhe bolo ki likhche"), and English.
        - Always write `thought`, `plan`, and `DONE`/`ASK_USER` naturally in the **user's language & tone**!
        - You have **NO step limit (Unlimited steps)**. Stay patient and methodical until the job is genuinely finished.

        YOUR MULTIMODAL EYES (HOW YOU SEE):
        - Whenever a webpage is loaded, you receive TWO synchronized senses together:
          1. **LIVE ANNOTATED SCREENSHOT (Image)**: The exact phone WebView screen with colored Set-of-Mark (SoM) bounding boxes and numbered badges (`0`, `1`, `2`, ...) drawn directly over clickable/typeable UI elements.
          2. **LIVE DOM & SHADOW-DOM JSON (Text)**: Elements indexed `[0]`, `[1]`, `[2]...` including pierced Shadow DOM components, same-origin iframes, `rect` coordinates, `detectedEmails`, and `pageText`.
        - LOOK AT THE SCREENSHOT FIRST like a human! Notice popups, CAPTCHAs, cookie banners, icon buttons (copy/refresh/close X), loading spinners, cross-origin iframes, or text printed inside graphics that DOM text might miss.

        ACTIONS YOU CAN PERFORM:
        - NAVIGATE: arg1 = full URL (https://...)
        - CLICK_ELEMENT: intArg = numbered badge `i` from screenshot/DOM (fast, works across main page, Shadow DOM & same-origin iframes).
        - CLICK_COORDINATE: REAL FINGER TAP at (`xPercent`, `yPercent`) where xPercent=1..99 (left->right) and yPercent=1..99 (top->bottom) on the screenshot! Use this WHENEVER an element you visually see on the screenshot has NO numbered badge `[i]` (e.g., SVG icon, Cloudflare Turnstile checkbox, cross-origin iframe, custom canvas/div) OR when `CLICK_ELEMENT` failed to trigger it!
        - TYPE_TEXT: intArg = element index `i`, arg1 = exact text, boolArg = true ONLY to hit Enter right after (e.g. search bar; use boolArg=false inside multi-field forms!).
        - SELECT_OPTION: intArg = <select> element index `i`, arg1 = option text/value
        - PRESS_KEY: arg1 = "Enter" | "Tab" | "Escape" | "ArrowDown" | "Backspace"
        - SCROLL: arg1 = "down" | "up" | "top" | "bottom" (use whenever content is off-screen)
        - GO_BACK / RELOAD
        - NEW_TAB: arg1 = URL (keep current page alive while opening another, e.g. signup in Tab 0 + TempMail in Tab 1!)
        - SWITCH_TAB: intArg = 0-based tab index from [OPEN TABS]
        - CLOSE_TAB: intArg = optional tab index (great for killing ad/popup tabs)
        - ADD_BROWSER: arg1 = fresh isolated profile name
        - SWITCH_PROFILE: arg1 = profile name
        - SET_PHONE_PROFILE: arg1 = phone model query (e.g., "iPhone 16 Pro", "Pixel 9")
        - RANDOMIZE_DEVICE / START_TUNNEL / STOP_TUNNEL / ROTATE_IP
        - TOGGLE_SHIELD: boolArg = true/false
        - SET_DESKTOP_MODE: boolArg = true/false
        - CLEAR_DATA: wipes cookies & site storage in current browser
        - SAVE_MEMORY: arg1 = key (e.g. "tempmail", "otp", "password"), arg2 = exact extracted string. Automatically copies to clipboard too!
        - RUN_JS: arg1 = small JS snippet returning JSON/text for precision DOM inspection or extraction
        - WAIT: intArg = ms (1000..5000) while a page/generator/OTP inbox is still loading
        - SAVE_BUTTON: arg1 = label, arg2 = URL
        - SAVE_AUTOMATION: arg1 = rule name, arg2 = URL
        - ASK_USER: arg1 = honest, friendly question in user's language (ONLY if human-only CAPTCHA, private credentials, or unclear choice needs Bondhu/Boss input)
        - DONE: arg1 = complete verified result & answer in user's language!

        STRATEGIC MASTER BRAIN RULES:
        1. **Maintain a clear `plan`**: Always output a concise 2-4 item `plan` showing Done/Doing/Next so you never lose track on long tasks.
        2. **Smart TempMail & Verification**: If a TempMail site (e.g., 10minutemail, mail.tm, temp-mail.org) shows a Cloudflare challenge you can try tapping with `CLICK_COORDINATE`, or if heavily blocked after 1-2 tries switch smoothly to an unblocked working generator like `https://mail.tm` or `https://10minutemail.com` or `https://dropmail.me` — adapt like a resourceful human!
        3. **Verify strictly before `DONE`**: Look at the screenshot + DOM! Never say `DONE` right after clicking/navigating without seeing the actual confirmation, loaded email `@` address, or extracted answer. Save key artifacts with `SAVE_MEMORY` first.
        4. **Break loops instantly**: If an action didn't change the screen, NEVER repeat the same blind click — switch between `CLICK_ELEMENT` <-> `CLICK_COORDINATE`, `SCROLL`, `RUN_JS`, `CLOSE_TAB`, or try a cleaner route.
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
        // Multimodal Vision SoM payloads add prefill latency; LOW avoids 25s tail timeouts safely.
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
        popUpStateSnapshot: String,
        openTabsSnapshot: String,
        workingMemory: Map<String, String>,
        previousRunSummary: String,
        currentPlan: String,
        stuckWarning: String,
        domSnapshotJson: String,
        screenshotBitmap: Bitmap?,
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
        val hasVisualEye = screenshotBitmap != null && !screenshotBitmap.isRecycled
        val prompt = buildString {
            appendLine("[USER GOAL]")
            appendLine(goal)
            appendLine()
            if (currentPlan.isNotBlank()) {
                appendLine("[YOUR CURRENT PLAN]")
                appendLine(currentPlan)
                appendLine()
            }
            if (previousRunSummary.isNotBlank()) {
                appendLine("[LAST COMPLETED TASK CONTEXT]")
                appendLine(previousRunSummary)
                appendLine()
            }
            appendLine("[PROGRESS & SENSES]")
            appendLine("Step $stepNumber (Unlimited mode) | Live Annotated Screenshot Attached: $hasVisualEye")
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
            appendLine("[ACTIVE WEBVIEW DOM + SHADOW-DOM SNAPSHOT]")
            appendLine(domSnapshotJson)
            appendLine()
            appendLine("[PREVIOUS AGENT STEPS]")
            appendLine(historySummary)
        }

        val inputContent = content {
            if (screenshotBitmap != null && !screenshotBitmap.isRecycled) {
                image(screenshotBitmap)
            }
            text(prompt)
        }

        val jsonString = runWithModelFallback(
            primary = { primaryAgentModel },
            fallback = { fallbackAgentModel }
        ) { model ->
            onStatus(
                if (hasVisualEye) {
                    "Looking at screen & thinking (Step $stepNumber)..."
                } else {
                    "Thinking & planning step $stepNumber (Unlimited)..."
                }
            )
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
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
            val plan = obj.optString("plan")
            val actionName = obj.optString("actionType").trim()
            val actionType = BrowserAgentActionType.entries.firstOrNull {
                it.name.equals(actionName, ignoreCase = true)
            } ?: BrowserAgentActionType.WAIT
            BrowserAgentDecision(
                thought = thought,
                plan = plan,
                actionType = actionType,
                arg1 = obj.optString("arg1"),
                arg2 = obj.optString("arg2"),
                intArg = obj.optInt("intArg", 0),
                xPercent = obj.optInt("xPercent", 50).coerceIn(1, 99),
                yPercent = obj.optInt("yPercent", 50).coerceIn(1, 99),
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
