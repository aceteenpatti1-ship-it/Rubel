package com.example.ai

import java.util.UUID

enum class AiProvider(val displayName: String, val subtitle: String) {
    GEMINI_AI_STUDIO("AI Studio (Gemini)", "Keyless via Firebase AI Logic"),
    CLAUDE_AI("Claude AI", "Anthropic Sonnet via Secrets key")
}

enum class AiTriggerType(val label: String) {
    MANUAL("Manual / On Demand"),
    ON_PAGE_FINISHED("When Page Loads"),
    ON_BROWSER_SWITCH("On Profile Switch"),
    INTERVAL("Repeating Timer")
}

enum class AiStepType {
    OPEN_URL,
    NEW_TAB,
    ADD_BROWSER,
    SWITCH_BROWSER,
    CLOSE_TAB,
    GO_HOME,
    RELOAD,
    GO_BACK,
    SET_PRIVACY_SHIELD,
    SET_DESKTOP_MODE,
    SET_AUTO_SIGNUP,
    SET_UTLS,
    START_TUNNEL,
    STOP_TUNNEL,
    ROTATE_IP,
    SET_PROXY,
    CLEAR_PROXY,
    RANDOMIZE_DEVICE,
    SET_PHONE_PROFILE,
    CLEAR_DATA,
    COPY_COOKIES,
    COPY_COOKIE_KEY,
    SET_COOKIE_KEY,
    SAVE_TO_FILE,
    ADD_PINNED_LINK,
    REMOVE_PINNED_LINK,
    OPEN_TELEGRAM,
    RUN_WEB_JS,
    DELAY_MS
}

data class AiStep(
    val type: AiStepType,
    val arg1: String = "",
    val arg2: String = "",
    val boolArg: Boolean = true,
    val intArg: Int = 0
)

data class AiCustomButton(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val iconKey: String = "bolt",
    val colorHex: String = "#10B981",
    val steps: List<AiStep> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class AiAutomationRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val enabled: Boolean = true,
    val trigger: AiTriggerType = AiTriggerType.MANUAL,
    val urlPattern: String = "",
    val intervalSeconds: Int = 30,
    val steps: List<AiStep> = emptyList(),
    val lastRunAt: Long = 0L,
    val runCount: Int = 0
)

enum class AiActionType {
    ADD_CUSTOM_BUTTON,
    REMOVE_CUSTOM_BUTTON,
    CLEAR_CUSTOM_BUTTONS,
    CREATE_AUTOMATION,
    TOGGLE_AUTOMATION,
    RUN_AUTOMATION,
    DELETE_AUTOMATION,
    EXECUTE_STEPS
}

data class AiAgentAction(
    val type: AiActionType,
    val stringArg1: String = "",
    val stringArg2: String = "",
    val stringArg3: String = "",
    val boolArg: Boolean = true,
    val intArg: Int = 0,
    val steps: List<AiStep> = emptyList()
)

data class AiAgentResponse(
    val reply: String,
    val actions: List<AiAgentAction> = emptyList()
)

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val provider: AiProvider,
    val text: String,
    val executedLogs: List<String> = emptyList(),
    val blockedByPermission: Boolean = false,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

sealed interface AiRequestUiState {
    data object Idle : AiRequestUiState
    data object Loading : AiRequestUiState
    data class Streaming(val statusText: String) : AiRequestUiState
    data class Success(val reply: String) : AiRequestUiState
    data class Error(val message: String) : AiRequestUiState
}
