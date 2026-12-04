package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiActionType
import com.example.ai.AiAgentAction
import com.example.ai.AiAutomationRule
import com.example.ai.AiChatMessage
import com.example.ai.AiCustomButton
import com.example.ai.AiProvider
import com.example.ai.AiRequestUiState
import com.example.ai.AiStep
import com.example.ai.AiStepType
import com.example.ai.AiTriggerType
import com.example.ai.AiWorkspaceStore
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

private const val TAG = "AiStudioViewModel"

class AiStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val store = AiWorkspaceStore(application)
    private val repository = PopUpAiRepository()

    private var browserViewModel: BrowserViewModel? = null
    private var pinnedLinksViewModel: PinnedLinksViewModel? = null
    private var observersStarted = false

    private val _selectedProvider = MutableStateFlow(store.loadProvider())
    val selectedProvider: StateFlow<AiProvider> = _selectedProvider.asStateFlow()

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

    private val intervalJobs = mutableMapOf<String, Job>()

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

    fun setProvider(provider: AiProvider) {
        _selectedProvider.value = provider
        store.saveProvider(provider)
    }

    fun setFullPermissionEnabled(enabled: Boolean) {
        _fullPermissionEnabled.value = enabled
        store.saveFullPermissionEnabled(enabled)
        if (enabled) {
            reconcileIntervalAutomations()
            browserViewModel?.notifyMessage("PopUp AI Full Permission ON (in-app only)")
        } else {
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

    fun sendPrompt(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isBlank()) return
        if (_uiState.value is AiRequestUiState.Loading || _uiState.value is AiRequestUiState.Streaming) return

        val provider = _selectedProvider.value
        val userMsg = AiChatMessage(
            isUser = true,
            provider = provider,
            text = prompt
        )
        val priorHistory = _chatMessages.value
        appendMessage(userMsg)

        viewModelScope.launch {
            _uiState.value = AiRequestUiState.Loading
            try {
                val snapshot = buildAppContextSnapshot()
                val result = repository.sendPrompt(
                    provider = provider,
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

                if (result.actions.isNotEmpty()) {
                    if (permissionGranted) {
                        for (action in result.actions) {
                            logs.addAll(applyAction(action))
                        }
                    } else {
                        blocked = true
                    }
                }

                appendMessage(
                    AiChatMessage(
                        isUser = false,
                        provider = provider,
                        text = result.reply,
                        executedLogs = logs,
                        blockedByPermission = blocked
                    )
                )
                _uiState.value = AiRequestUiState.Success(result.reply)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                val msg = "Request timed out. Please try again."
                appendError(provider, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                val msg = e.localizedMessage ?: "AI request failed."
                appendError(provider, msg)
            }
        }
    }

    private fun appendError(provider: AiProvider, message: String) {
        appendMessage(
            AiChatMessage(
                isUser = false,
                provider = provider,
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
