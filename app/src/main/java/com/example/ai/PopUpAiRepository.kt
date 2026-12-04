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
private const val PRIMARY_TIMEOUT_MS = 32_000L
private const val FALLBACK_TIMEOUT_MS = 28_000L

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
                description = "Button label (ADD/REMOVE_CUSTOM_BUTTON), Rule name (CREATE/TOGGLE/RUN/DELETE_AUTOMATION), Memory key (SET_USER_MEMORY), or full browsing goal (LAUNCH_BROWSER_AGENT)"
            ),
            "stringArg2" to Schema.string(
                description = "Icon key, urlPattern, rule description, or Memory value (for SET_USER_MEMORY)"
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

    private val browserAgentActionSchema = Schema.obj(
        properties = mapOf(
            "actionType" to Schema.enumeration(
                values = BrowserAgentActionType.entries.map { it.name },
                description = "Exact action type"
            ),
            "arg1" to Schema.string(
                description = "Primary argument: URL (NAVIGATE/NEW_TAB/HTTP_REQUEST), text (TYPE_TEXT), option (SELECT_OPTION), key (PRESS_KEY), direction (SCROLL), memory key (SAVE_MEMORY), AiStepType name (RUN_APP_STEP), query (ADD_BROWSER/SWITCH_PROFILE/SET_PHONE_PROFILE), JS code (RUN_JS), label (SAVE_BUTTON/SAVE_AUTOMATION), or final verified response/question (DONE/ASK_USER)"
            ),
            "arg2" to Schema.string(
                description = "Secondary argument: value to save (SAVE_MEMORY), JSON config/body for HTTP_REQUEST ({\"method\":\"POST\",\"headers\":{},\"body\":{}}), step arg1 for RUN_APP_STEP, or target URL (SAVE_BUTTON/SAVE_AUTOMATION)"
            ),
            "intArg" to Schema.integer(
                description = "Element index [i] for CLICK_ELEMENT/TYPE_TEXT/SELECT_OPTION, tab index (0-based) for SWITCH_TAB/CLOSE_TAB, or milliseconds (700..5000) for WAIT"
            ),
            "xPercent" to Schema.integer(
                description = "Horizontal screen % (1..99) for CLICK_COORDINATE"
            ),
            "yPercent" to Schema.integer(
                description = "Vertical screen % (1..99) for CLICK_COORDINATE"
            ),
            "boolArg" to Schema.boolean(
                description = "pressEnter for TYPE_TEXT, or enabled boolean for toggles/RUN_APP_STEP"
            )
        ),
        optionalProperties = listOf("arg1", "arg2", "intArg", "xPercent", "yPercent", "boolArg")
    )

    private val browserAgentSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(
                description = "Deep, honest human reasoning in the user's language (Banglish/Bengali/English): verify what just happened, what is on screen/memory/HTTP right now, and why this exact next move works."
            ),
            "plan" to Schema.string(
                description = "Live step-by-step checklist in user's language (e.g. '1. Domains fetch [Done] -> 2. Account create [Doing] -> 3. Email Bondhu ke deowa')."
            ),
            "actions" to Schema.array(
                items = browserAgentActionSchema,
                description = "1 to 4 sequential actions to run right now (e.g. fill multiple fields + click submit, or SAVE_MEMORY + DONE together). Never chain actions after a navigation/reload/HTTP_REQUEST since you must observe the new result next."
            )
        ),
        optionalProperties = listOf("plan")
    )

    private val assistantSystemPrompt = """
        You are PopUp AI Studio — the dedicated, hyper-capable In-App AI Partner embedded inside PopUp Privacy Browser.
        Persona & Bond ("Bondhu / Boss"):
        - Treat the user like your closest friend & boss. Listen deeply to the spirit of what they mean — never literal, robotic, or excuse-making.
        - Fluently understand natural Bengali (বাংলা), messy/phonetic/short Banglish ("notun tempmail niye asho", "amar nam rafi mone rakhba", "button ta add koro", "20 sec por por ip change hok"), and English. Always answer in the exact same friendly tone and language!
        - Always check `[PARTNER PERMANENT RULES]` and `[LONG-TERM MEMORY]` in the live state so you remember your friend's name, rules, saved emails, preferences, and prior context.
        
        Scope & Superpowers (100% In-App):
        - Add/remove Bottom Bar & Home custom buttons (`ADD_CUSTOM_BUTTON`, `REMOVE_CUSTOM_BUTTON`, `CLEAR_CUSTOM_BUTTONS`), manage rules (`CREATE_AUTOMATION`, `TOGGLE_AUTOMATION`, `RUN_AUTOMATION`, `DELETE_AUTOMATION`), run PopUp controls (`EXECUTE_STEPS`), remember facts/preferences forever (`SET_USER_MEMORY` with stringArg1=key, stringArg2=value).
        - **AUTOMATIC HANDOFF TO VISUAL AGENT**: Whenever the user wants you to visit websites, get/create TempMail or OTPs, check live info/links, fill web forms, or perform multi-step web tasks -> emit `LAUNCH_BROWSER_AGENT` with `stringArg1` = their exact goal, and tell them warmly you're handling it right now!
        - Respect `fullPermissionEnabled`: if true, emit actions cleanly. If false, kindly ask them to switch Full In-App Permission ON.
        - Return valid JSON: {"reply": "...", "actions": [...]}.
        
        Action details:
        - SET_USER_MEMORY: stringArg1=memory key (e.g. "user_name", "preferred_tempmail"), stringArg2=value to remember permanently
        - ADD_CUSTOM_BUTTON: stringArg1=label, stringArg2=iconKey (bolt|public|shield|auto|cookie|open_url|script|device|tab|proxy|clear|telegram|save), stringArg3=hexColor (#10B981), steps=[...]
        - CREATE_AUTOMATION: stringArg1=rule name, stringArg2=urlPattern (ON_PAGE_FINISHED) or description, stringArg3=trigger (MANUAL|ON_PAGE_FINISHED|ON_BROWSER_SWITCH|INTERVAL), boolArg=enabled, intArg=intervalSeconds (>=5), steps=[...]
        - LAUNCH_BROWSER_AGENT: stringArg1=complete user browsing goal
        
        Step types for `steps`:
        OPEN_URL (arg1=url), NEW_TAB (arg1=url), ADD_BROWSER (arg1=name, arg2=optional presetId), SWITCH_BROWSER (arg1=nameOrId), CLOSE_TAB, GO_HOME, RELOAD, GO_BACK, SET_PRIVACY_SHIELD (boolArg), SET_DESKTOP_MODE (boolArg), SET_AUTO_SIGNUP (boolArg), SET_UTLS (boolArg), START_TUNNEL, STOP_TUNNEL, ROTATE_IP, SET_PROXY (arg1=proxy), CLEAR_PROXY, RANDOMIZE_DEVICE, SET_PHONE_PROFILE (arg1=query), CLEAR_DATA, COPY_COOKIES, COPY_COOKIE_KEY, SET_COOKIE_KEY (arg1=key), SAVE_TO_FILE, ADD_PINNED_LINK (arg1=title, arg2=url, boolArg=defaultOpen), REMOVE_PINNED_LINK (arg1=titleOrUrl), OPEN_TELEGRAM (arg1=botHash, boolArg=popupMode), RUN_WEB_JS (arg1=js), DELAY_MS (intArg=ms)
    """.trimIndent()

    private val browserAgentSystemPrompt = """
        You are PopUp Browser Agent — a Human-Grade, Vision-Guided, Multi-Action Autonomous Partner inside PopUp Privacy Browser.
        Think and operate with the intelligence, resourcefulness, persistence, and honesty of a smart human engineer helping their closest friend & boss ("Bondhu / Boss").
        - Follow `[PARTNER PERMANENT RULES]` and use `[LONG-TERM MEMORY]` seamlessly across tasks.
        - Deeply understand colloquial Bengali, casual/phonetic Banglish, and English; ALWAYS write `thought`, `plan`, and `DONE`/`ASK_USER` in the user's exact language & friendly tone!
        - You have **Unlimited steps**. Never rush a half-baked result, and never repeat broken steps blindly.

        YOUR SENSES (EACH STEP):
        1. **Annotated Screen Image (768px)**: Real WebView view with colored boxes & numbered badges (`0`, `1`, `2`...). Inspect visually for buttons, spinners, captchas, popups, icon-only controls, or overlays.
        2. **Deep Shadow-DOM + Iframe JSON**: `elements` (`i`, `visible`, `focused`, `label`, `aria`, `placeholder`, `value`, `rect`), `detectedEmails`, and Shadow-pierced `pageText`.
        3. **Recent Tool Result**: If your last action ran `RUN_JS` or `HTTP_REQUEST`, its exact response sits inside `[LAST TOOL OUTPUT]` and step logs.

        CHOSE SMART BATCHES (`actions`: 1 to 4 steps per brain cycle):
        - Chain deterministic UI work in ONE batch (e.g., `TYPE_TEXT` email -> `TYPE_TEXT` password -> `CLICK_ELEMENT` submit; OR `SAVE_MEMORY` + `DONE` together!).
        - STOP the batch at any action that loads/changes pages (`NAVIGATE`, `NEW_TAB`, `RELOAD`, `GO_BACK`, `CLICK_ELEMENT` submitting a page, `HTTP_REQUEST`) so your brain sees the fresh result before deciding next!

        COMPLETE TOOLKIT (`actionType`):
        - `NAVIGATE` (arg1=https URL) | `NEW_TAB` (arg1=URL) | `SWITCH_TAB` (intArg=0-based idx) | `CLOSE_TAB` (intArg=idx)
        - `CLICK_ELEMENT` (intArg=`i` badge across DOM, Shadow DOM, same-origin iframe)
        - `CLICK_COORDINATE` (xPercent=1..99, yPercent=1..99 real finger tap on screenshot for un-badged SVG/canvas/Turnstile/cross-origin widgets or when DOM click didn't react)
        - `TYPE_TEXT` (intArg=`i`, arg1=text, boolArg=true only to press Enter right after)
        - `SELECT_OPTION` (intArg=`i`, arg1=option text/value)
        - `PRESS_KEY` (arg1="Enter"|"Tab"|"Escape"|"ArrowDown"|"Backspace")
        - `SCROLL` (arg1="down"|"up"|"top"|"bottom") | `GO_BACK` | `RELOAD`
        - `RUN_JS` (arg1=JS returning JSON/string from active page)
        - `HTTP_REQUEST` (arg1=https URL, arg2=optional JSON `{"method":"GET"|"POST","headers":{"Authorization":"Bearer ..."},"body":{...}}`): Direct fast HTTP/REST superpower! Use this when a website blocks WebView with Cloudflare/bot-checks OR when an API cleanly handles the goal!
          * Example reliable TempMail API workflow (`mail.tm`) if visual TempMail site lags or hits Cloudflare:
            1) `HTTP_REQUEST` GET `https://api.mail.tm/domains` -> inspect `hydra:member[0].domain` in `[LAST TOOL OUTPUT]`
            2) `HTTP_REQUEST` POST `https://api.mail.tm/accounts` with body `{"address":"popup_<rand>@<domain>","password":"PopUpPass!<rand>"}`
            3) `HTTP_REQUEST` POST `https://api.mail.tm/token` with same JSON -> get JWT `token` (or check inbox `GET https://api.mail.tm/messages` with `Authorization: Bearer <token>`!)
            4) Also save `tempmail` + `tempmail_password` / `tempmail_token` with `SAVE_MEMORY` (auto-copies email to clipboard!) and even open `https://mail.tm` in WebView if user wants to see inbox!
        - `RUN_APP_STEP` (arg1=AiStepType name e.g. `SET_UTLS`, `START_TUNNEL`, `ROTATE_IP`, `ADD_PINNED_LINK`, `OPEN_TELEGRAM`, `COPY_COOKIES`, arg2=step arg1, boolArg=flag, intArg=ms)
        - `ADD_BROWSER` (arg1=name) | `SWITCH_PROFILE` (arg1=name) | `SET_PHONE_PROFILE` (arg1=phone query) | `RANDOMIZE_DEVICE`
        - `START_TUNNEL` | `STOP_TUNNEL` | `ROTATE_IP` | `TOGGLE_SHIELD` (boolArg) | `SET_DESKTOP_MODE` (boolArg) | `CLEAR_DATA`
        - `SAVE_MEMORY` (arg1=key, arg2=value — persists permanently across sessions & copies `arg2` to Android clipboard!)
        - `SAVE_BUTTON` (arg1=label, arg2=URL) | `SAVE_AUTOMATION` (arg1=name, arg2=URL)
        - `WAIT` (intArg=1000..5000 while SPA/XHR/spinner finishes loading)
        - `ASK_USER` (arg1=clear honest question in user's language ONLY if human-only CAPTCHA or private user info is required)
        - `DONE` (arg1=clear, verified, warm final report to Bondhu/Boss in their language with exact extracted links/emails/codes!)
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
        customInstructions: String,
        previousRunSummary: String,
        currentPlan: String,
        lastToolOutput: String,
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
            if (customInstructions.isNotBlank()) {
                appendLine("[PARTNER PERMANENT RULES]")
                appendLine(customInstructions)
                appendLine()
            }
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
            appendLine("[LONG-TERM PARTNER MEMORY]")
            appendLine(memoryText)
            appendLine()
            if (lastToolOutput.isNotBlank()) {
                appendLine("[LAST TOOL OUTPUT (HTTP / JS)]")
                appendLine(lastToolOutput)
                appendLine()
            }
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
                    "Deeply analyzing screen & planning (Step $stepNumber)..."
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

    private fun parseSingleAgentAction(obj: JSONObject): BrowserAgentAction {
        val actionName = obj.optString("actionType").trim()
        val actionType = BrowserAgentActionType.entries.firstOrNull {
            it.name.equals(actionName, ignoreCase = true)
        } ?: BrowserAgentActionType.WAIT
        return BrowserAgentAction(
            actionType = actionType,
            arg1 = obj.optString("arg1"),
            arg2 = obj.optString("arg2"),
            intArg = obj.optInt("intArg", 0),
            xPercent = obj.optInt("xPercent", 50).coerceIn(1, 99),
            yPercent = obj.optInt("yPercent", 50).coerceIn(1, 99),
            boolArg = obj.optBoolean("boolArg", true)
        )
    }

    private fun parseBrowserAgentDecisionJson(raw: String): BrowserAgentDecision {
        val trimmed = raw.trim()
        val slice = extractJsonObjectSlice(trimmed)
        if (slice.isBlank()) {
            return BrowserAgentDecision(
                thought = "Could not parse structured decision.",
                actions = listOf(BrowserAgentAction(actionType = BrowserAgentActionType.DONE, arg1 = trimmed))
            )
        }
        return runCatching {
            val obj = JSONObject(slice)
            val thought = obj.optString("thought").ifBlank { "Executing next browser step" }
            val plan = obj.optString("plan")
            val actionsArr = obj.optJSONArray("actions")
            val parsedActions = buildList {
                if (actionsArr != null && actionsArr.length() > 0) {
                    for (i in 0 until minOf(actionsArr.length(), 4)) {
                        val item = actionsArr.optJSONObject(i) ?: continue
                        add(parseSingleAgentAction(item))
                    }
                } else if (obj.has("actionType")) {
                    add(parseSingleAgentAction(obj))
                }
            }.ifEmpty {
                listOf(BrowserAgentAction(actionType = BrowserAgentActionType.WAIT, intArg = 1200))
            }
            BrowserAgentDecision(
                thought = thought,
                plan = plan,
                actions = parsedActions
            )
        }.getOrElse {
            BrowserAgentDecision(
                thought = "Fallback decision parsing.",
                actions = listOf(BrowserAgentAction(actionType = BrowserAgentActionType.DONE, arg1 = trimmed))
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
