package com.example.ai

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AiWorkspaceStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadMode(): AiStudioMode {
        val raw = prefs.getString(KEY_MODE, AiStudioMode.ASSISTANT.name).orEmpty()
        return AiStudioMode.entries.firstOrNull { it.name == raw } ?: AiStudioMode.ASSISTANT
    }

    fun saveMode(mode: AiStudioMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
    }

    fun loadFullPermissionEnabled(): Boolean {
        return prefs.getBoolean(KEY_FULL_PERMISSION, true)
    }

    fun saveFullPermissionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FULL_PERMISSION, enabled).apply()
    }

    fun loadCustomButtons(): List<AiCustomButton> {
        val raw = prefs.getString(KEY_CUSTOM_BUTTONS, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val label = obj.optString("label").trim()
                    if (label.isBlank()) continue
                    add(
                        AiCustomButton(
                            id = obj.optString("id").ifBlank { "btn_$i" },
                            label = label,
                            iconKey = obj.optString("iconKey", "bolt"),
                            colorHex = obj.optString("colorHex", "#10B981"),
                            steps = parseStepsArray(obj.optJSONArray("steps")),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomButtons(buttons: List<AiCustomButton>) {
        val arr = JSONArray()
        buttons.forEach { btn ->
            arr.put(
                JSONObject().apply {
                    put("id", btn.id)
                    put("label", btn.label)
                    put("iconKey", btn.iconKey)
                    put("colorHex", btn.colorHex)
                    put("steps", serializeStepsArray(btn.steps))
                    put("createdAt", btn.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_BUTTONS, arr.toString()).apply()
    }

    fun loadAutomationRules(): List<AiAutomationRule> {
        val raw = prefs.getString(KEY_AUTOMATION_RULES, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isBlank()) continue
                    val triggerName = obj.optString("trigger", AiTriggerType.MANUAL.name)
                    val trigger = AiTriggerType.entries.firstOrNull { it.name == triggerName }
                        ?: AiTriggerType.MANUAL
                    add(
                        AiAutomationRule(
                            id = obj.optString("id").ifBlank { "rule_$i" },
                            name = name,
                            description = obj.optString("description"),
                            enabled = obj.optBoolean("enabled", true),
                            trigger = trigger,
                            urlPattern = obj.optString("urlPattern"),
                            intervalSeconds = obj.optInt("intervalSeconds", 30).coerceAtLeast(5),
                            steps = parseStepsArray(obj.optJSONArray("steps")),
                            lastRunAt = obj.optLong("lastRunAt", 0L),
                            runCount = obj.optInt("runCount", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAutomationRules(rules: List<AiAutomationRule>) {
        val arr = JSONArray()
        rules.forEach { rule ->
            arr.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("name", rule.name)
                    put("description", rule.description)
                    put("enabled", rule.enabled)
                    put("trigger", rule.trigger.name)
                    put("urlPattern", rule.urlPattern)
                    put("intervalSeconds", rule.intervalSeconds)
                    put("steps", serializeStepsArray(rule.steps))
                    put("lastRunAt", rule.lastRunAt)
                    put("runCount", rule.runCount)
                }
            )
        }
        prefs.edit().putString(KEY_AUTOMATION_RULES, arr.toString()).apply()
    }

    fun loadChatHistory(): List<AiChatMessage> {
        val raw = prefs.getString(KEY_CHAT_HISTORY, "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val modeName = obj.optString("mode", AiStudioMode.ASSISTANT.name)
                    val mode = AiStudioMode.entries.firstOrNull { it.name == modeName }
                        ?: AiStudioMode.ASSISTANT
                    val logsArr = obj.optJSONArray("executedLogs") ?: JSONArray()
                    val logs = (0 until logsArr.length()).mapNotNull { idx ->
                        logsArr.optString(idx).takeIf { it.isNotBlank() }
                    }
                    add(
                        AiChatMessage(
                            id = obj.optString("id").ifBlank { "msg_$i" },
                            isUser = obj.optBoolean("isUser", false),
                            mode = mode,
                            text = obj.optString("text"),
                            executedLogs = logs,
                            blockedByPermission = obj.optBoolean("blockedByPermission", false),
                            isError = obj.optBoolean("isError", false),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveChatHistory(messages: List<AiChatMessage>) {
        val trimmed = messages.takeLast(40)
        val arr = JSONArray()
        trimmed.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("isUser", msg.isUser)
                    put("mode", msg.mode.name)
                    put("text", msg.text)
                    put("executedLogs", JSONArray(msg.executedLogs))
                    put("blockedByPermission", msg.blockedByPermission)
                    put("isError", msg.isError)
                    put("timestamp", msg.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_CHAT_HISTORY, arr.toString()).apply()
    }

    fun loadAgentMemory(): Map<String, String> {
        val raw = prefs.getString(KEY_AGENT_MEMORY, "{}").orEmpty()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (k.isNotBlank() && v.isNotBlank()) {
                    result[k] = v
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveAgentMemory(memory: Map<String, String>) {
        val obj = JSONObject()
        memory.entries.take(50).forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                obj.put(k, v)
            }
        }
        prefs.edit().putString(KEY_AGENT_MEMORY, obj.toString()).apply()
    }

    fun loadCustomInstructions(): String {
        return prefs.getString(KEY_CUSTOM_INSTRUCTIONS, "").orEmpty()
    }

    fun saveCustomInstructions(instructions: String) {
        prefs.edit().putString(KEY_CUSTOM_INSTRUCTIONS, instructions.trim()).apply()
    }

    private fun parseStepsArray(arr: JSONArray?): List<AiStep> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val typeName = obj.optString("type").trim()
                val stepType = AiStepType.entries.firstOrNull { it.name.equals(typeName, ignoreCase = true) }
                    ?: continue
                add(
                    AiStep(
                        type = stepType,
                        arg1 = obj.optString("arg1"),
                        arg2 = obj.optString("arg2"),
                        boolArg = obj.optBoolean("boolArg", true),
                        intArg = obj.optInt("intArg", 0)
                    )
                )
            }
        }
    }

    private fun serializeStepsArray(steps: List<AiStep>): JSONArray {
        return JSONArray().apply {
            steps.forEach { step ->
                put(
                    JSONObject().apply {
                        put("type", step.type.name)
                        put("arg1", step.arg1)
                        put("arg2", step.arg2)
                        put("boolArg", step.boolArg)
                        put("intArg", step.intArg)
                    }
                )
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "popup_ai_studio_workspace"
        private const val KEY_MODE = "selected_studio_mode"
        private const val KEY_FULL_PERMISSION = "full_permission_enabled"
        private const val KEY_CUSTOM_BUTTONS = "custom_buttons_json"
        private const val KEY_AUTOMATION_RULES = "automation_rules_json"
        private const val KEY_CHAT_HISTORY = "chat_history_json"
        private const val KEY_AGENT_MEMORY = "agent_persistent_memory_json"
        private const val KEY_CUSTOM_INSTRUCTIONS = "partner_custom_instructions"
    }
}
