package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiActionType
import com.example.ai.AiAgentAction
import com.example.ai.AiAutomationRule
import com.example.ai.AiChatMessage
import com.example.ai.AiCustomButton
import com.example.ai.AiRequestUiState
import com.example.ai.AiStep
import com.example.ai.AiStepType
import com.example.ai.AiStudioMode
import com.example.ai.AiTriggerType
import com.example.ai.AiWorkspaceStore
import com.example.ai.BrowserAgentActionType
import com.example.ai.BrowserAgentDecision
import com.example.ai.BrowserAgentDomBridge
import com.example.ai.BrowserAgentRunState
import com.example.ai.BrowserAgentStepLog
import com.example.ai.PopUpAiRepository
import com.example.browser.BrowserCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val TAG = "AiStudioViewModel"

class AiStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val store = AiWorkspaceStore(application)
    private val repository = PopUpAiRepository(application)

    private var browserViewModel: BrowserViewModel? = null
    private var pinnedLinksViewModel: PinnedLinksViewModel? = null
    private var observersStarted = false

    private val _selectedMode = MutableStateFlow(store.loadMode())
    val selectedMode: StateFlow<AiStudioMode> = _selectedMode.asStateFlow()

    private val _fullPermissionEnabled = MutableStateFlow(store.loadFullPermissionEnabled())
    val fullPermissionEnabled: StateFlow<Boolean> = _fullPermissionEnabled.asStateFlow()

    private val _customButtons = MutableStateFlow(store.loadCustomButtons())
    val customButtons: StateFlow<List<AiCustomButton>> = _customButtons.asStateFlow()

    private val _automationRules = MutableStateFlow(store.loadAutomationRules())
    val automationRules: StateFlow<List<AiAutomationRule>> = _automationRules.asStateFlow()

    private val _chatMessages = MutableStateFlow(store.loadChatHistory())
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _uiState = MutableStateFlow<AiRequestUiState>(AiRequestUiState.Idle)
    val uiState: StateFlow<AiRequestUiState> = _uiState.asStateFlow()

    private val _agentState = MutableStateFlow(BrowserAgentRunState())
    val agentState: StateFlow<BrowserAgentRunState> = _agentState.asStateFlow()

    private val intervalJobs = mutableMapOf<String, Job>()
    private var agentJob: Job? = null
    private var lastCompletedAgentSummary: String = ""
    private var persistedAgentMemory: Map<String, String> = emptyMap()

    init {
        reconcileIntervalAutomations()
    }

    fun attachControllers(
        browserVm: BrowserViewModel,
        pinnedLinksVm: PinnedLinksViewModel
    ) {
        browserViewModel = browserVm
        pinnedLinksViewModel = pinnedLinksVm
        if (observersStarted) return
        observersStarted = true

        viewModelScope.launch {
            browserVm.pageFinishedEvents.collect { (_, url) ->
                if (!_fullPermissionEnabled.value) return@collect
                val matching = _automationRules.value.filter { rule ->
                    rule.enabled &&
                        rule.trigger == AiTriggerType.ON_PAGE_FINISHED &&
                        (rule.urlPattern.isBlank() || url.contains(rule.urlPattern, ignoreCase = true))
                }
                matching.forEach { rule ->
                    executeAutomationRule(rule, triggerSource = "Page Load")
                }
            }
        }

        viewModelScope.launch {
            browserVm.activeBrowserId
                .map { it }
                .distinctUntilChanged()
                .collect {
                    if (!_fullPermissionEnabled.value) return@collect
                    val matching = _automationRules.value.filter { rule ->
                        rule.enabled && rule.trigger == AiTriggerType.ON_BROWSER_SWITCH
                    }
                    matching.forEach { rule ->
                        executeAutomationRule(rule, triggerSource = "Profile Switch")
                    }
                }
        }
    }

    fun setMode(mode: AiStudioMode) {
        _selectedMode.value = mode
        store.saveMode(mode)
    }

    fun setFullPermissionEnabled(enabled: Boolean) {
        _fullPermissionEnabled.value = enabled
        store.saveFullPermissionEnabled(enabled)
        if (enabled) {
            reconcileIntervalAutomations()
            browserViewModel?.notifyMessage("PopUp AI Full Permission ON (in-app only)")
        } else {
            stopBrowserAgent("Stopped because Full Permission was turned OFF")
            intervalJobs.values.forEach { it.cancel() }
            intervalJobs.clear()
            browserViewModel?.notifyMessage("PopUp AI Full Permission OFF (read-only)")
        }
    }

    fun clearChatHistory() {
        _chatMessages.value = emptyList()
        store.saveChatHistory(emptyList())
        _uiState.value = AiRequestUiState.Idle
    }

    fun clearBrowserAgentLogs() {
        if (_agentState.value.isRunning) return
        lastCompletedAgentSummary = ""
        persistedAgentMemory = emptyMap()
        _agentState.value = BrowserAgentRunState()
    }

    fun stopBrowserAgent(reason: String = "Stopped by user") {
        val current = _agentState.value
        agentJob?.cancel()
        agentJob = null
        if (current.isRunning || current.steps.isNotEmpty()) {
            _agentState.update {
                it.copy(
                    isRunning = false,
                    currentStatus = reason
                )
            }
        }
    }

    fun startBrowserAgent(rawGoal: String) {
        val input = rawGoal.trim()
        if (input.isBlank()) return
        if (_agentState.value.isRunning) return

        if (!_fullPermissionEnabled.value) {
            _agentState.value = BrowserAgentRunState(
                isRunning = false,
                goal = input,
                currentStatus = "Turn ON Full In-App Permission so Browser Agent can control WebView & PopUp.",
                steps = listOf(
                    BrowserAgentStepLog(
                        stepNumber = 1,
                        thought = "Permission check failed",
                        actionSummary = "Permission Check",
                        resultSummary = "Full In-App Permission is OFF. Please turn it ON above.",
                        isError = true
                    )
                )
            )
            return
        }

        val previousState = _agentState.value
        val isReplyToQuestion = !previousState.awaitingUserQuestion.isNullOrBlank() && previousState.goal.isNotBlank()
        val effectiveGoal = if (isReplyToQuestion) {
            "${previousState.goal}\n[User answer to agent question '${previousState.awaitingUserQuestion}']: $input"
        } else {
            input
        }

        val initialSteps = if (isReplyToQuestion) previousState.steps else emptyList()
        val initialMemory = if (isReplyToQuestion) previousState.workingMemory else persistedAgentMemory

        _agentState.value = BrowserAgentRunState(
            isRunning = true,
            goal = effectiveGoal,
            currentStatus = "Starting Browser Agent (Unlimited mode)...",
            currentStep = initialSteps.size,
            maxSteps = 0,
            workingMemory = initialMemory,
            steps = initialSteps,
            awaitingUserQuestion = null
        )

        agentJob = viewModelScope.launch {
            val bvm = browserViewModel
            if (bvm == null) {
                _agentState.update {
                    it.copy(isRunning = false, currentStatus = "Browser controller is not ready.")
                }
                return@launch
            }

            try {
                var stepNumber = initialSteps.size + 1
                var lastSignature = ""
                var lastDomSignature = ""
                var repeatCount = 0

                while (isActive && _fullPermissionEnabled.value) {
                    _agentState.update {
                        it.copy(
                            currentStep = stepNumber,
                            currentStatus = "Step $stepNumber: Seeing screen & reading DOM..."
                        )
                    }

                    val domSnapshot = bvm.observeActiveTabDom()
                    val annotatedScreenshot = bvm.captureActiveTabAnnotatedScreenshot(domSnapshot)
                    val appSnapshot = buildAppContextSnapshot()
                    val tabsSnapshot = buildOpenTabsSnapshot(bvm)
                    val currentHistory = _agentState.value.steps
                    val currentMemory = _agentState.value.workingMemory
                    val currentPlan = _agentState.value.activePlan
                    val domSignature = buildDomSignature(bvm, domSnapshot)
                    val stuckWarning = if (repeatCount >= 2) {
                        "Your last action ($lastSignature) repeated $repeatCount times with little/no screen or DOM change. Stop repeating it! Look closely at the screenshot: try CLICK_COORDINATE on the visual button/icon coordinates (xPercent, yPercent), SCROLL down/up, RUN_JS, CLOSE_TAB, RELOAD, or a better site."
                    } else {
                        ""
                    }

                    val decision = try {
                        planWithTransientRetry(
                            goal = effectiveGoal,
                            stepNumber = stepNumber,
                            popUpStateSnapshot = appSnapshot,
                            openTabsSnapshot = tabsSnapshot,
                            workingMemory = currentMemory,
                            previousRunSummary = if (isReplyToQuestion) "" else lastCompletedAgentSummary,
                            currentPlan = currentPlan,
                            stuckWarning = stuckWarning,
                            domSnapshotJson = domSnapshot,
                            screenshotBitmap = annotatedScreenshot,
                            stepHistory = currentHistory
                        )
                    } finally {
                        runCatching {
                            if (annotatedScreenshot != null && !annotatedScreenshot.isRecycled) {
                                annotatedScreenshot.recycle()
                            }
                        }
                    }

                    _agentState.update {
                        it.copy(
                            activePlan = decision.plan.ifBlank { it.activePlan },
                            currentStatus = "Step $stepNumber: ${decision.thought}"
                        )
                    }

                    when (decision.actionType) {
                        BrowserAgentActionType.DONE -> {
                            val summary = decision.arg1.trim().ifBlank { decision.thought }
                            lastCompletedAgentSummary = "Goal: $effectiveGoal -> Result: $summary"
                            persistedAgentMemory = _agentState.value.workingMemory
                            val log = BrowserAgentStepLog(
                                stepNumber = stepNumber,
                                thought = decision.thought,
                                actionSummary = "DONE",
                                resultSummary = summary,
                                isDone = true
                            )
                            _agentState.update {
                                it.copy(
                                    isRunning = false,
                                    currentStatus = summary,
                                    steps = it.steps + log
                                )
                            }
                            appendMessage(
                                AiChatMessage(
                                    isUser = false,
                                    mode = AiStudioMode.BROWSER_AGENT,
                                    text = "Browser Agent completed ($stepNumber steps): $summary",
                                    executedLogs = listOf("Goal: $effectiveGoal")
                                )
                            )
                            return@launch
                        }

                        BrowserAgentActionType.ASK_USER -> {
                            val question = decision.arg1.trim().ifBlank { decision.thought }
                            persistedAgentMemory = _agentState.value.workingMemory
                            val log = BrowserAgentStepLog(
                                stepNumber = stepNumber,
                                thought = decision.thought,
                                actionSummary = "ASK_USER",
                                resultSummary = question
                            )
                            _agentState.update {
                                it.copy(
                                    isRunning = false,
                                    currentStatus = "Waiting for your input: $question",
                                    awaitingUserQuestion = question,
                                    steps = it.steps + log
                                )
                            }
                            return@launch
                        }

                        else -> {
                            val actionSig = if (decision.actionType == BrowserAgentActionType.CLICK_COORDINATE) {
                                "${decision.actionType.name}:${decision.xPercent}x${decision.yPercent}"
                            } else {
                                "${decision.actionType.name}:${decision.intArg}:${decision.arg1.take(40)}"
                            }
                            if (actionSig == lastSignature && domSignature == lastDomSignature && decision.actionType != BrowserAgentActionType.WAIT) {
                                repeatCount++
                            } else {
                                lastSignature = actionSig
                                lastDomSignature = domSignature
                                repeatCount = 1
                            }

                            val (actionSummary, resultSummary, isErr) = executeBrowserAgentDecision(bvm, decision)
                            val log = BrowserAgentStepLog(
                                stepNumber = stepNumber,
                                thought = decision.thought,
                                actionSummary = actionSummary,
                                resultSummary = resultSummary,
                                isError = isErr
                            )
                            _agentState.update {
                                it.copy(
                                    steps = it.steps + log,
                                    currentStatus = "$actionSummary -> $resultSummary"
                                )
                            }
                            waitForPageAndUiToSettle(bvm, decision.actionType)
                            stepNumber++
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Browser Agent error", e)
                val errMsg = e.localizedMessage ?: "Browser Agent encountered an error."
                _agentState.update {
                    it.copy(
                        isRunning = false,
                        currentStatus = errMsg,
                        steps = it.steps + BrowserAgentStepLog(
                            stepNumber = (it.steps.lastOrNull()?.stepNumber ?: 0) + 1,
                            thought = "Execution error",
                            actionSummary = "ERROR",
                            resultSummary = errMsg,
                            isError = true
                        )
                    )
                }
            }
        }
    }

    private suspend fun planWithTransientRetry(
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
        stepHistory: List<BrowserAgentStepLog>
    ): BrowserAgentDecision {
        var attempt = 0
        while (true) {
            try {
                return repository.planNextBrowserAgentStep(
                    goal = goal,
                    stepNumber = stepNumber,
                    popUpStateSnapshot = popUpStateSnapshot,
                    openTabsSnapshot = openTabsSnapshot,
                    workingMemory = workingMemory,
                    previousRunSummary = previousRunSummary,
                    currentPlan = currentPlan,
                    stuckWarning = stuckWarning,
                    domSnapshotJson = domSnapshotJson,
                    screenshotBitmap = screenshotBitmap,
                    stepHistory = stepHistory,
                    onStatus = { statusText ->
                        _agentState.update { state -> state.copy(currentStatus = statusText) }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message.orEmpty().lowercase()
                val nonRetryable = "app check" in msg || "403" in msg || "401" in msg || "400" in msg || "firebaseapp" in msg
                if (nonRetryable || attempt >= 1) {
                    throw e
                }
                attempt++
                _agentState.update {
                    it.copy(currentStatus = "Step $stepNumber: Network hiccup, retrying automatically...")
                }
                delay(1500L)
            }
        }
    }

    private fun buildDomSignature(bvm: BrowserViewModel, domSnapshotJson: String): String {
        val tab = bvm.currentBrowser()?.activeTab
        val url = tab?.url.orEmpty()
        val hash = domSnapshotJson.hashCode()
        return "$url#$hash"
    }

    private fun buildOpenTabsSnapshot(bvm: BrowserViewModel): String {
        val browser = bvm.currentBrowser() ?: return "No active browser"
        return browser.tabs.mapIndexed { idx, tab ->
            val activeMark = if (idx == browser.activeTabIndex) "*ACTIVE*" else "       "
            "$activeMark [$idx] title=\"${tab.title}\" url=\"${tab.url.ifBlank { "Home" }}\" loading=${tab.isLoading}"
        }.joinToString("\n")
    }

    private suspend fun executeBrowserAgentDecision(
        bvm: BrowserViewModel,
        decision: BrowserAgentDecision
    ): Triple<String, String, Boolean> {
        return when (decision.actionType) {
            BrowserAgentActionType.NAVIGATE -> {
                val url = decision.arg1.trim()
                if (url.isBlank()) {
                    Triple("NAVIGATE", "Empty URL provided", true)
                } else {
                    bvm.navigateToUrl(url)
                    Triple("NAVIGATE $url", "Loading page", false)
                }
            }

            BrowserAgentActionType.CLICK_ELEMENT -> {
                val idx = decision.intArg
                val raw = bvm.executeActiveTabAgentScript(BrowserAgentDomBridge.buildClickElementScript(idx))
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                val ok = obj?.optBoolean("ok", false) == true
                if (ok) {
                    val label = obj?.optString("label").orEmpty().ifBlank { "element" }
                    Triple("CLICK [$idx] '$label'", "Clicked", false)
                } else {
                    val err = obj?.optString("error").orEmpty().ifBlank { raw.ifBlank { "Click failed" } }
                    Triple("CLICK [$idx]", err, true)
                }
            }

            BrowserAgentActionType.CLICK_COORDINATE -> {
                val x = decision.xPercent.coerceIn(1, 99)
                val y = decision.yPercent.coerceIn(1, 99)
                val tapped = bvm.tapActiveTabAtPercent(x, y)
                if (tapped) {
                    Triple("TAP ($x%, $y%)", "Tapped screen coordinate", false)
                } else {
                    Triple("TAP ($x%, $y%)", "Could not tap WebView (open a webpage first)", true)
                }
            }

            BrowserAgentActionType.TYPE_TEXT -> {
                val idx = decision.intArg
                val text = decision.arg1
                val submit = decision.boolArg
                val raw = bvm.executeActiveTabAgentScript(
                    BrowserAgentDomBridge.buildTypeElementScript(idx, text, submit)
                )
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                val ok = obj?.optBoolean("ok", false) == true
                if (ok) {
                    Triple("TYPE [$idx] '${text.take(28)}'${if (submit) " + Enter" else ""}", "Typed", false)
                } else {
                    val err = obj?.optString("error").orEmpty().ifBlank { raw.ifBlank { "Type failed" } }
                    Triple("TYPE [$idx]", err, true)
                }
            }

            BrowserAgentActionType.SELECT_OPTION -> {
                val idx = decision.intArg
                val option = decision.arg1
                val raw = bvm.executeActiveTabAgentScript(
                    BrowserAgentDomBridge.buildSelectOptionScript(idx, option)
                )
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                val ok = obj?.optBoolean("ok", false) == true
                if (ok) {
                    val selected = obj?.optString("selected").orEmpty().ifBlank { option }
                    Triple("SELECT [$idx] '$selected'", "Selected", false)
                } else {
                    val err = obj?.optString("error").orEmpty().ifBlank { raw.ifBlank { "Select failed" } }
                    Triple("SELECT [$idx]", err, true)
                }
            }

            BrowserAgentActionType.PRESS_KEY -> {
                val key = decision.arg1.trim().ifBlank { "Enter" }
                val raw = bvm.executeActiveTabAgentScript(BrowserAgentDomBridge.buildPressKeyScript(key))
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                val ok = obj?.optBoolean("ok", false) == true
                if (ok) {
                    Triple("KEY '$key'", "Dispatched key event", false)
                } else {
                    Triple("KEY '$key'", obj?.optString("error").orEmpty().ifBlank { "Key press failed" }, true)
                }
            }

            BrowserAgentActionType.SCROLL -> {
                val dir = decision.arg1.trim().ifBlank { "down" }
                val raw = bvm.executeActiveTabAgentScript(BrowserAgentDomBridge.buildScrollScript(dir))
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                val ok = obj?.optBoolean("ok", false) == true
                if (ok) {
                    Triple("SCROLL $dir", "scrollY=${obj?.optInt("scrollY") ?: 0}", false)
                } else {
                    Triple("SCROLL $dir", obj?.optString("error").orEmpty().ifBlank { "Scroll failed" }, true)
                }
            }

            BrowserAgentActionType.GO_BACK -> {
                val went = bvm.goBack()
                Triple("GO_BACK", if (went) "Navigated back" else "Already at root", !went)
            }

            BrowserAgentActionType.RELOAD -> {
                bvm.reload()
                Triple("RELOAD", "Reloading active tab", false)
            }

            BrowserAgentActionType.NEW_TAB -> {
                val url = decision.arg1.trim()
                bvm.addTab(url)
                Triple("NEW_TAB ${url.ifBlank { "Home" }}", "Opened new tab", false)
            }

            BrowserAgentActionType.SWITCH_TAB -> {
                val browser = bvm.currentBrowser()
                val tabs = browser?.tabs.orEmpty()
                val idx = if (decision.arg1.isNotBlank() && decision.intArg == 0) {
                    tabs.indexOfFirst {
                        it.title.contains(decision.arg1, ignoreCase = true) ||
                            it.url.contains(decision.arg1, ignoreCase = true)
                    }.takeIf { it >= 0 } ?: decision.intArg
                } else {
                    decision.intArg
                }
                if (idx in tabs.indices) {
                    bvm.switchTab(idx)
                    Triple("SWITCH_TAB [$idx]", "Switched to '${tabs[idx].title}'", false)
                } else {
                    Triple("SWITCH_TAB [$idx]", "Tab index out of bounds (tabs=${tabs.size})", true)
                }
            }

            BrowserAgentActionType.CLOSE_TAB -> {
                val browser = bvm.currentBrowser()
                val tabs = browser?.tabs.orEmpty()
                val idx = if (decision.intArg in tabs.indices && decision.intArg != 0) {
                    decision.intArg
                } else {
                    browser?.activeTabIndex ?: 0
                }
                bvm.closeTab(idx)
                Triple("CLOSE_TAB [$idx]", "Closed tab", false)
            }

            BrowserAgentActionType.ADD_BROWSER -> {
                val name = decision.arg1.trim()
                bvm.addBrowser(name)
                Triple("ADD_BROWSER ${name.ifBlank { "Auto" }}", "Created isolated browser", false)
            }

            BrowserAgentActionType.SWITCH_PROFILE -> {
                val matched = bvm.switchBrowserByQuery(decision.arg1)
                if (matched != null) {
                    Triple("SWITCH_PROFILE '$matched'", "Switched workspace", false)
                } else {
                    Triple("SWITCH_PROFILE '${decision.arg1}'", "Workspace not found", true)
                }
            }

            BrowserAgentActionType.SET_PHONE_PROFILE -> {
                val matched = bvm.selectPhoneProfileByQuery(decision.arg1)
                if (matched != null) {
                    Triple("SET_PHONE '$matched'", "Updated phone UA", false)
                } else {
                    Triple("SET_PHONE '${decision.arg1}'", "Phone profile not found", true)
                }
            }

            BrowserAgentActionType.RANDOMIZE_DEVICE -> {
                bvm.randomizeDeviceIdentity()
                Triple("RANDOMIZE_DEVICE", "Randomized device identity", false)
            }

            BrowserAgentActionType.ROTATE_IP -> {
                bvm.rotateTunnelIp()
                Triple("ROTATE_IP", "Rotated Free IP tunnel", false)
            }

            BrowserAgentActionType.START_TUNNEL -> {
                bvm.setTunnelEnabled(true)
                Triple("START_TUNNEL", "Enabled Free IP tunnel", false)
            }

            BrowserAgentActionType.STOP_TUNNEL -> {
                bvm.setTunnelEnabled(false)
                Triple("STOP_TUNNEL", "Stopped Free IP tunnel", false)
            }

            BrowserAgentActionType.TOGGLE_SHIELD -> {
                bvm.setPrivacyShieldEnabled(decision.boolArg)
                Triple("SHIELD ${if (decision.boolArg) "ON" else "OFF"}", "Updated Privacy Shield", false)
            }

            BrowserAgentActionType.SET_DESKTOP_MODE -> {
                bvm.setDesktopModeEnabled(decision.boolArg)
                Triple("DESKTOP ${if (decision.boolArg) "ON" else "OFF"}", "Updated Desktop Mode", false)
            }

            BrowserAgentActionType.CLEAR_DATA -> {
                bvm.clearBrowserData()
                Triple("CLEAR_DATA", "Cleared cookies & browser data", false)
            }

            BrowserAgentActionType.SAVE_MEMORY -> {
                val key = decision.arg1.trim().ifBlank { "saved_item" }
                val value = decision.arg2.trim()
                if (value.isBlank()) {
                    Triple("SAVE_MEMORY $key", "Blank value ignored", true)
                } else {
                    val updated = _agentState.value.workingMemory + (key to value)
                    persistedAgentMemory = updated
                    _agentState.update { it.copy(workingMemory = updated) }
                    bvm.copyAgentTextToClipboard(key, value)
                    Triple("SAVE_MEMORY $key", "Saved '$value' & copied to clipboard", false)
                }
            }

            BrowserAgentActionType.RUN_JS -> {
                val res = bvm.executeActiveTabAgentScript(decision.arg1)
                Triple("RUN_JS", res.take(280).ifBlank { "Executed JS" }, false)
            }

            BrowserAgentActionType.WAIT -> {
                val ms = decision.intArg.coerceIn(700, 5000).toLong()
                delay(ms)
                Triple("WAIT ${ms}ms", "Waited", false)
            }

            BrowserAgentActionType.SAVE_BUTTON -> {
                val label = decision.arg1.trim().ifBlank { "Agent Action" }
                val targetUrl = decision.arg2.trim().ifBlank { bvm.currentBrowser()?.activeTab?.url.orEmpty() }
                val steps = if (targetUrl.isNotBlank()) listOf(AiStep(AiStepType.OPEN_URL, arg1 = targetUrl)) else emptyList()
                val newBtn = AiCustomButton(
                    label = label,
                    iconKey = "bolt",
                    colorHex = "#10B981",
                    steps = steps
                )
                _customButtons.update { list -> list.filterNot { it.label.equals(label, ignoreCase = true) } + newBtn }
                store.saveCustomButtons(_customButtons.value)
                Triple("SAVE_BUTTON '$label'", "Added custom button", false)
            }

            BrowserAgentActionType.SAVE_AUTOMATION -> {
                val name = decision.arg1.trim().ifBlank { "Agent Workflow" }
                val targetUrl = decision.arg2.trim().ifBlank { bvm.currentBrowser()?.activeTab?.url.orEmpty() }
                val steps = if (targetUrl.isNotBlank()) listOf(AiStep(AiStepType.OPEN_URL, arg1 = targetUrl)) else emptyList()
                val rule = AiAutomationRule(
                    name = name,
                    description = "Saved by Browser Agent",
                    enabled = true,
                    trigger = AiTriggerType.MANUAL,
                    steps = steps
                )
                _automationRules.update { list -> list.filterNot { it.name.equals(name, ignoreCase = true) } + rule }
                store.saveAutomationRules(_automationRules.value)
                Triple("SAVE_AUTOMATION '$name'", "Saved automation rule", false)
            }

            BrowserAgentActionType.ASK_USER,
            BrowserAgentActionType.DONE -> Triple(decision.actionType.name, decision.arg1, false)
        }
    }

    private suspend fun waitForPageAndUiToSettle(
        bvm: BrowserViewModel,
        actionType: BrowserAgentActionType
    ) {
        val baseDelay = when (actionType) {
            BrowserAgentActionType.NAVIGATE,
            BrowserAgentActionType.RELOAD,
            BrowserAgentActionType.GO_BACK,
            BrowserAgentActionType.NEW_TAB -> 1400L
            BrowserAgentActionType.CLICK_ELEMENT,
            BrowserAgentActionType.CLICK_COORDINATE,
            BrowserAgentActionType.TYPE_TEXT,
            BrowserAgentActionType.SELECT_OPTION,
            BrowserAgentActionType.PRESS_KEY -> 1100L
            BrowserAgentActionType.SWITCH_TAB -> 550L
            BrowserAgentActionType.WAIT -> 200L
            else -> 650L
        }
        delay(baseDelay)

        val shouldWaitForLoad = actionType in setOf(
            BrowserAgentActionType.NAVIGATE,
            BrowserAgentActionType.RELOAD,
            BrowserAgentActionType.GO_BACK,
            BrowserAgentActionType.NEW_TAB,
            BrowserAgentActionType.CLICK_ELEMENT,
            BrowserAgentActionType.CLICK_COORDINATE,
            BrowserAgentActionType.TYPE_TEXT,
            BrowserAgentActionType.PRESS_KEY
        )
        if (shouldWaitForLoad) {
            var waited = 0L
            while (waited < 10_000L && bvm.currentBrowser()?.activeTab?.isLoading == true) {
                delay(350L)
                waited += 350L
            }
            // Brief settle pause for React/Next/TempMail dynamic DOM hydration
            delay(500L)
        }
    }

    fun sendPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank()) return
        if (_uiState.value is AiRequestUiState.Loading || _uiState.value is AiRequestUiState.Streaming) return

        val mode = AiStudioMode.ASSISTANT
        val userMsg = AiChatMessage(
            isUser = true,
            mode = mode,
            text = prompt
        )
        val priorHistory = _chatMessages.value
        appendMessage(userMsg)

        viewModelScope.launch {
            _uiState.value = AiRequestUiState.Loading
            try {
                val snapshot = buildAppContextSnapshot()
                val result = repository.sendAssistantPrompt(
                    userPrompt = prompt,
                    appContextSnapshot = snapshot,
                    recentHistory = priorHistory,
                    onStreamingStatus = { status ->
                        _uiState.value = AiRequestUiState.Streaming(status)
                    }
                )

                val permissionGranted = _fullPermissionEnabled.value
                val logs = mutableListOf<String>()
                var blocked = false
                var agentLaunchGoal = ""

                if (result.actions.isNotEmpty()) {
                    if (permissionGranted) {
                        for (action in result.actions) {
                            logs.addAll(applyAction(action))
                            if (action.type == AiActionType.LAUNCH_BROWSER_AGENT && action.stringArg1.isNotBlank()) {
                                agentLaunchGoal = action.stringArg1.trim()
                            }
                        }
                    } else {
                        blocked = true
                    }
                }

                appendMessage(
                    AiChatMessage(
                        isUser = false,
                        mode = mode,
                        text = result.reply,
                        executedLogs = logs,
                        blockedByPermission = blocked
                    )
                )
                _uiState.value = AiRequestUiState.Success(result.reply)
                if (agentLaunchGoal.isNotBlank()) {
                    setMode(AiStudioMode.BROWSER_AGENT)
                    startBrowserAgent(agentLaunchGoal)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                val msg = "Request timed out. Please try again."
                appendError(mode, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                val msg = e.localizedMessage ?: "AI request failed."
                appendError(mode, msg)
            }
        }
    }

    private fun appendError(mode: AiStudioMode, message: String) {
        appendMessage(
            AiChatMessage(
                isUser = false,
                mode = mode,
                text = message,
                isError = true
            )
        )
        _uiState.value = AiRequestUiState.Error(message)
    }

    private fun appendMessage(msg: AiChatMessage) {
        _chatMessages.update { (it + msg).takeLast(40) }
        store.saveChatHistory(_chatMessages.value)
    }

    fun runCustomButton(button: AiCustomButton) {
        if (!_fullPermissionEnabled.value) {
            browserViewModel?.notifyMessage("Enable Full Permission in AI Studio to run '${button.label}'", isError = true)
            return
        }
        viewModelScope.launch {
            val logs = executeSteps(button.steps)
            if (logs.isEmpty()) {
                browserViewModel?.notifyMessage("${button.label} executed")
            } else {
                browserViewModel?.notifyMessage("${button.label}: ${logs.last()}")
            }
        }
    }

    fun deleteCustomButton(buttonId: String) {
        _customButtons.update { list -> list.filterNot { it.id == buttonId } }
        store.saveCustomButtons(_customButtons.value)
    }

    fun toggleAutomationRule(ruleId: String) {
        _automationRules.update { list ->
            list.map { if (it.id == ruleId) it.copy(enabled = !it.enabled) else it }
        }
        store.saveAutomationRules(_automationRules.value)
        reconcileIntervalAutomations()
    }

    fun runAutomationRuleNow(rule: AiAutomationRule) {
        if (!_fullPermissionEnabled.value) {
            browserViewModel?.notifyMessage("Enable Full Permission in AI Studio to run '${rule.name}'", isError = true)
            return
        }
        executeAutomationRule(rule, triggerSource = "Manual")
    }

    fun deleteAutomationRule(ruleId: String) {
        intervalJobs.remove(ruleId)?.cancel()
        _automationRules.update { list -> list.filterNot { it.id == ruleId } }
        store.saveAutomationRules(_automationRules.value)
    }

    private fun executeAutomationRule(rule: AiAutomationRule, triggerSource: String) {
        viewModelScope.launch {
            val logs = executeSteps(rule.steps)
            _automationRules.update { list ->
                list.map {
                    if (it.id == rule.id) {
                        it.copy(lastRunAt = System.currentTimeMillis(), runCount = it.runCount + 1)
                    } else {
                        it
                    }
                }
            }
            store.saveAutomationRules(_automationRules.value)
            if (triggerSource == "Manual") {
                val summary = logs.lastOrNull() ?: "Done"
                browserViewModel?.notifyMessage("Auto '${rule.name}': $summary")
            }
        }
    }

    private fun reconcileIntervalAutomations() {
        if (!_fullPermissionEnabled.value) {
            intervalJobs.values.forEach { it.cancel() }
            intervalJobs.clear()
            return
        }
        val activeRules = _automationRules.value.filter {
            it.enabled && it.trigger == AiTriggerType.INTERVAL
        }
        val activeIds = activeRules.map { it.id }.toSet()
        intervalJobs.keys.filter { it !in activeIds }.forEach { staleId ->
            intervalJobs.remove(staleId)?.cancel()
        }
        activeRules.forEach { rule ->
            if (intervalJobs[rule.id]?.isActive != true) {
                val periodMs = rule.intervalSeconds.coerceAtLeast(5) * 1000L
                intervalJobs[rule.id] = viewModelScope.launch {
                    while (isActive && _fullPermissionEnabled.value) {
                        delay(periodMs)
                        val latestRule = _automationRules.value.firstOrNull { it.id == rule.id }
                        if (latestRule == null || !latestRule.enabled) break
                        executeSteps(latestRule.steps)
                        _automationRules.update { list ->
                            list.map {
                                if (it.id == rule.id) {
                                    it.copy(lastRunAt = System.currentTimeMillis(), runCount = it.runCount + 1)
                                } else {
                                    it
                                }
                            }
                        }
                        store.saveAutomationRules(_automationRules.value)
                    }
                }
            }
        }
    }

    private suspend fun applyAction(action: AiAgentAction): List<String> {
        val logs = mutableListOf<String>()
        when (action.type) {
            AiActionType.ADD_CUSTOM_BUTTON -> {
                val label = action.stringArg1.trim().ifBlank { "AI Action" }
                val icon = action.stringArg2.trim().ifBlank { "bolt" }
                val color = action.stringArg3.trim().ifBlank { "#10B981" }
                val newBtn = AiCustomButton(
                    label = label,
                    iconKey = icon,
                    colorHex = color,
                    steps = action.steps
                )
                _customButtons.update { list ->
                    list.filterNot { it.label.equals(label, ignoreCase = true) } + newBtn
                }
                store.saveCustomButtons(_customButtons.value)
                logs.add("Added custom button '$label' (${action.steps.size} steps)")
            }

            AiActionType.REMOVE_CUSTOM_BUTTON -> {
                val target = action.stringArg1.trim()
                val before = _customButtons.value.size
                _customButtons.update { list ->
                    list.filterNot { it.id == target || it.label.equals(target, ignoreCase = true) }
                }
                store.saveCustomButtons(_customButtons.value)
                val removed = before - _customButtons.value.size
                logs.add("Removed $removed custom button(s) matching '$target'")
            }

            AiActionType.CLEAR_CUSTOM_BUTTONS -> {
                _customButtons.value = emptyList()
                store.saveCustomButtons(emptyList())
                logs.add("Cleared all custom AI buttons")
            }

            AiActionType.CREATE_AUTOMATION -> {
                val name = action.stringArg1.trim().ifBlank { "AI Automation" }
                val trigger = AiTriggerType.entries.firstOrNull {
                    it.name.equals(action.stringArg3.trim(), ignoreCase = true)
                } ?: AiTriggerType.MANUAL
                val urlPattern = if (trigger == AiTriggerType.ON_PAGE_FINISHED) {
                    action.stringArg2.trim()
                } else {
                    ""
                }
                val description = if (trigger == AiTriggerType.ON_PAGE_FINISHED) {
                    "Runs on page load" + if (urlPattern.isNotBlank()) " matching '$urlPattern'" else ""
                } else {
                    action.stringArg2.trim().ifBlank { "${trigger.label} (${action.steps.size} steps)" }
                }
                val rule = AiAutomationRule(
                    name = name,
                    description = description,
                    enabled = action.boolArg,
                    trigger = trigger,
                    urlPattern = urlPattern,
                    intervalSeconds = action.intArg.coerceAtLeast(5),
                    steps = action.steps
                )
                _automationRules.update { list ->
                    list.filterNot { it.name.equals(name, ignoreCase = true) } + rule
                }
                store.saveAutomationRules(_automationRules.value)
                reconcileIntervalAutomations()
                logs.add("Created automation '$name' [${trigger.label}]")
            }

            AiActionType.TOGGLE_AUTOMATION -> {
                val target = action.stringArg1.trim()
                _automationRules.update { list ->
                    list.map {
                        if (it.id == target || it.name.equals(target, ignoreCase = true)) {
                            it.copy(enabled = action.boolArg)
                        } else {
                            it
                        }
                    }
                }
                store.saveAutomationRules(_automationRules.value)
                reconcileIntervalAutomations()
                logs.add("Set automation '$target' enabled=${action.boolArg}")
            }

            AiActionType.RUN_AUTOMATION -> {
                val target = action.stringArg1.trim()
                val rule = _automationRules.value.firstOrNull {
                    it.id == target || it.name.equals(target, ignoreCase = true)
                }
                if (rule != null) {
                    logs.addAll(executeSteps(rule.steps))
                    _automationRules.update { list ->
                        list.map {
                            if (it.id == rule.id) it.copy(lastRunAt = System.currentTimeMillis(), runCount = it.runCount + 1) else it
                        }
                    }
                    store.saveAutomationRules(_automationRules.value)
                } else {
                    logs.add("Automation '$target' not found")
                }
            }

            AiActionType.DELETE_AUTOMATION -> {
                val target = action.stringArg1.trim()
                _automationRules.update { list ->
                    list.filterNot { it.id == target || it.name.equals(target, ignoreCase = true) }
                }
                store.saveAutomationRules(_automationRules.value)
                reconcileIntervalAutomations()
                logs.add("Deleted automation '$target'")
            }

            AiActionType.EXECUTE_STEPS -> {
                logs.addAll(executeSteps(action.steps))
            }

            AiActionType.LAUNCH_BROWSER_AGENT -> {
                val goal = action.stringArg1.trim()
                if (goal.isNotBlank()) {
                    logs.add("Launching Visual Browser Agent: ${goal.take(60)}")
                }
            }
        }
        return logs
    }

    private suspend fun executeSteps(steps: List<AiStep>): List<String> {
        val bvm = browserViewModel ?: return listOf("Browser controller not ready")
        val pvm = pinnedLinksViewModel
        val logs = mutableListOf<String>()

        for (step in steps) {
            when (step.type) {
                AiStepType.OPEN_URL -> {
                    val url = step.arg1.trim()
                    if (url.isNotBlank()) {
                        bvm.navigateToUrl(url)
                        logs.add("Opened $url")
                    }
                }
                AiStepType.NEW_TAB -> {
                    bvm.addTab(step.arg1.trim())
                    logs.add("Opened new tab ${step.arg1.trim().ifBlank { "Home" }}")
                }
                AiStepType.ADD_BROWSER -> {
                    val preset = step.arg2.trim().takeIf { it.isNotBlank() }?.let { BrowserCatalog.findById(it) }
                    bvm.addBrowser(step.arg1.trim(), preset = preset)
                    logs.add("Created browser '${step.arg1.trim().ifBlank { "Auto" }}'")
                }
                AiStepType.SWITCH_BROWSER -> {
                    val switched = bvm.switchBrowserByQuery(step.arg1)
                    if (switched != null) logs.add("Switched to '$switched'")
                }
                AiStepType.CLOSE_TAB -> {
                    val idx = bvm.currentBrowser()?.activeTabIndex ?: 0
                    bvm.closeTab(idx)
                    logs.add("Closed active tab")
                }
                AiStepType.GO_HOME -> {
                    bvm.goHome()
                    logs.add("Navigated Home")
                }
                AiStepType.RELOAD -> {
                    bvm.reload()
                    logs.add("Reloaded page")
                }
                AiStepType.GO_BACK -> {
                    bvm.goBack()
                    logs.add("Went back")
                }
                AiStepType.SET_PRIVACY_SHIELD -> {
                    bvm.setPrivacyShieldEnabled(step.boolArg)
                    logs.add("Privacy Shield -> ${if (step.boolArg) "ON" else "OFF"}")
                }
                AiStepType.SET_DESKTOP_MODE -> {
                    bvm.setDesktopModeEnabled(step.boolArg)
                    logs.add("Desktop Mode -> ${if (step.boolArg) "ON" else "OFF"}")
                }
                AiStepType.SET_AUTO_SIGNUP -> {
                    bvm.setAutoSignupEnabled(step.boolArg)
                    logs.add("Auto Signup -> ${if (step.boolArg) "ON" else "OFF"}")
                }
                AiStepType.SET_UTLS -> {
                    bvm.setUtlsEnabled(step.boolArg)
                    logs.add("uTLS -> ${if (step.boolArg) "ON" else "OFF"}")
                }
                AiStepType.START_TUNNEL -> {
                    bvm.setTunnelEnabled(true)
                    logs.add("Started Free IP tunnel")
                }
                AiStepType.STOP_TUNNEL -> {
                    bvm.setTunnelEnabled(false)
                    logs.add("Stopped Free IP tunnel")
                }
                AiStepType.ROTATE_IP -> {
                    bvm.rotateTunnelIp()
                    logs.add("Rotated Free IP")
                }
                AiStepType.SET_PROXY -> {
                    if (step.arg1.isNotBlank()) {
                        bvm.setProxy(step.arg1)
                        logs.add("Configured proxy")
                    }
                }
                AiStepType.CLEAR_PROXY -> {
                    bvm.clearProxyConfig()
                    logs.add("Cleared proxy")
                }
                AiStepType.RANDOMIZE_DEVICE -> {
                    bvm.randomizeDeviceIdentity()
                    logs.add("Randomized fake device")
                }
                AiStepType.SET_PHONE_PROFILE -> {
                    val matched = bvm.selectPhoneProfileByQuery(step.arg1)
                    if (matched != null) logs.add("Phone profile -> $matched")
                }
                AiStepType.CLEAR_DATA -> {
                    bvm.clearBrowserData()
                    logs.add("Cleared browser data")
                }
                AiStepType.COPY_COOKIES -> {
                    bvm.copyAllCookies()
                    logs.add("Copied all cookies")
                }
                AiStepType.COPY_COOKIE_KEY -> {
                    bvm.copyCookieKey()
                    logs.add("Copied configured cookie key")
                }
                AiStepType.SET_COOKIE_KEY -> {
                    if (step.arg1.isNotBlank()) {
                        bvm.setCookieKey(step.arg1)
                        logs.add("Cookie key -> ${step.arg1}")
                    }
                }
                AiStepType.SAVE_TO_FILE -> {
                    bvm.saveToFile()
                    logs.add("Triggered Save export")
                }
                AiStepType.ADD_PINNED_LINK -> {
                    val title = step.arg1.trim()
                    val url = step.arg2.trim().ifBlank { title }
                    if (url.isNotBlank() && pvm != null) {
                        pvm.addLink(title.ifBlank { url }, url, step.boolArg)
                        logs.add("Added tile '${title.ifBlank { url }}'")
                    }
                }
                AiStepType.REMOVE_PINNED_LINK -> {
                    val q = step.arg1.trim()
                    val link = pvm?.pinnedLinks?.value?.firstOrNull {
                        it.title.equals(q, ignoreCase = true) || it.url.contains(q, ignoreCase = true)
                    }
                    if (link != null) {
                        pvm.deleteLink(link.id)
                        logs.add("Removed tile '${link.title}'")
                    }
                }
                AiStepType.OPEN_TELEGRAM -> {
                    bvm.openTelegramVault(targetHash = step.arg1.trim(), popupMode = step.boolArg)
                    logs.add("Opened Telegram Vault")
                }
                AiStepType.RUN_WEB_JS -> {
                    if (bvm.runJavaScriptInActiveTab(step.arg1)) {
                        logs.add("Executed JavaScript in active tab")
                    } else {
                        logs.add("Skipped JS (open a webpage first)")
                    }
                }
                AiStepType.DELAY_MS -> {
                    val ms = step.intArg.coerceIn(100, 10_000).toLong()
                    delay(ms)
                    logs.add("Waited ${ms}ms")
                }
            }
        }
        return logs
    }

    private fun buildAppContextSnapshot(): String {
        val bvm = browserViewModel
        val active = bvm?.currentBrowser()
        val browsers = bvm?.browserSessions?.value.orEmpty()
        val pinned = pinnedLinksViewModel?.pinnedLinks?.value.orEmpty()
        val settings = bvm?.appSettings?.value

        return buildString {
            appendLine("fullPermissionEnabled=${_fullPermissionEnabled.value}")
            appendLine("activeBrowser=${active?.name ?: "None"} (id=${active?.id ?: ""})")
            appendLine("activeUrl=${active?.activeTab?.url?.ifBlank { "Home" } ?: "Home"}")
            appendLine("activeTabCount=${active?.tabs?.size ?: 0}")
            appendLine("activePhoneProfile=${active?.selectedProfileLabel ?: "Default"}")
            appendLine("shieldEnabled=${active?.shieldEnabled ?: true}, desktopMode=${active?.desktopModeEnabled ?: false}, autoSignup=${active?.autoEnabled ?: false}, utlsEnabled=${active?.utlsEnabled ?: false}")
            appendLine("tunnelState=${bvm?.tunnelState?.value}, proxyState=${bvm?.proxyState?.value}")
            appendLine("cookieKey=${settings?.cookieKey ?: "c_user"}")
            appendLine("openBrowsers=${browsers.joinToString { it.name }}")
            appendLine("pinnedTiles=${pinned.joinToString { "${it.title}(${it.url})" }}")
            appendLine("customButtons=${_customButtons.value.joinToString { "${it.label}[${it.steps.size} steps]" }}")
            appendLine("automations=${_automationRules.value.joinToString { "${it.name}(${it.trigger.name}, enabled=${it.enabled})" }}")
        }
    }

    override fun onCleared() {
        super.onCleared()
        intervalJobs.values.forEach { it.cancel() }
        intervalJobs.clear()
    }
}
