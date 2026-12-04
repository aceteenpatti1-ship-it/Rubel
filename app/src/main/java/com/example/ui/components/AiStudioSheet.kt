package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiAutomationRule
import com.example.ai.AiChatMessage
import com.example.ai.AiCustomButton
import com.example.ai.AiRequestUiState
import com.example.ai.AiStudioMode
import com.example.ai.BrowserAgentRunState
import com.example.ai.BrowserAgentStepLog
import com.example.ui.theme.BlastEmerald
import com.example.ui.theme.BlastEmeraldBright
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.WarningAmber

fun aiIconForKey(iconKey: String): ImageVector {
    return when (iconKey.trim().lowercase()) {
        "public", "ip", "tunnel" -> Icons.Rounded.Public
        "shield", "privacy" -> Icons.Rounded.Shield
        "auto", "automation" -> Icons.Rounded.Bolt
        "cookie", "cookies" -> Icons.Rounded.Cookie
        "open_url", "url", "link" -> Icons.AutoMirrored.Rounded.OpenInNew
        "script", "js", "code" -> Icons.Rounded.Code
        "device", "phone", "ua" -> Icons.Rounded.PhoneAndroid
        "tab", "browser" -> Icons.Rounded.Tab
        "proxy", "vpn" -> Icons.Rounded.VpnLock
        "clear", "clean" -> Icons.Rounded.DeleteOutline
        "telegram", "tg" -> Icons.AutoMirrored.Rounded.Send
        "save", "export" -> Icons.Rounded.Save
        else -> Icons.Rounded.AutoAwesome
    }
}

fun aiColorFromHex(hex: String, fallback: Color = BlastEmeraldBright): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color((0xFF000000L or parsed))
        8 -> Color(parsed)
        else -> fallback
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiStudioSheet(
    selectedMode: AiStudioMode,
    fullPermissionEnabled: Boolean,
    chatMessages: List<AiChatMessage>,
    customButtons: List<AiCustomButton>,
    automationRules: List<AiAutomationRule>,
    uiState: AiRequestUiState,
    agentState: BrowserAgentRunState,
    onSelectMode: (AiStudioMode) -> Unit,
    onToggleFullPermission: (Boolean) -> Unit,
    onSendPrompt: (String) -> Unit,
    onClearChat: () -> Unit,
    onStartBrowserAgent: (String) -> Unit,
    onStopBrowserAgent: () -> Unit,
    onClearAgentLogs: () -> Unit,
    onRunCustomButton: (AiCustomButton) -> Unit,
    onDeleteCustomButton: (String) -> Unit,
    onToggleAutomationRule: (String) -> Unit,
    onRunAutomationRule: (AiAutomationRule) -> Unit,
    onDeleteAutomationRule: (String) -> Unit,
    onSaveCustomInstructions: (String) -> Unit,
    onCopyMemoryValue: (String, String) -> Unit,
    onDeleteMemoryEntry: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var promptText by remember { mutableStateOf("") }
    var agentGoalText by remember { mutableStateOf("") }
    val chatListState = rememberLazyListState()
    val agentListState = rememberLazyListState()

    val isAssistantBusy = uiState is AiRequestUiState.Loading || uiState is AiRequestUiState.Streaming

    LaunchedEffect(chatMessages.size, uiState) {
        if (chatMessages.isNotEmpty() && selectedMode == AiStudioMode.ASSISTANT) {
            chatListState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    LaunchedEffect(agentState.steps.size) {
        if (agentState.steps.isNotEmpty() && selectedMode == AiStudioMode.BROWSER_AGENT) {
            agentListState.animateScrollToItem(agentState.steps.lastIndex)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .navigationBarsPadding()
                .imePadding()
                .testTag("ai_studio_sheet")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            brush = Brush.linearGradient(listOf(BlastEmerald, Color(0xFF0EA5E9))),
                            shape = RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PopUp AI Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "In-App Sandbox Only • Gemini + Browser Agent",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        if (selectedMode == AiStudioMode.BROWSER_AGENT) onClearAgentLogs() else onClearChat()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_clear_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = if (selectedMode == AiStudioMode.BROWSER_AGENT) "Clear agent logs" else "Clear AI chat"
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_close_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close AI Studio"
                    )
                }
            }

            // Mode Switcher + Full Permission Toggle
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiStudioMode.entries.forEach { mode ->
                        val active = mode == selectedMode
                        Surface(
                            onClick = {
                                onSelectMode(mode)
                                selectedTabIndex = 0
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("ai_mode_${mode.name}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (mode == AiStudioMode.BROWSER_AGENT && agentState.isRunning) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(BlastEmeraldBright, CircleShape)
                                        )
                                    }
                                }
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Full Permission Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (fullPermissionEnabled) {
                        BlastEmerald.copy(alpha = 0.12f)
                    } else {
                        WarningAmber.copy(alpha = 0.12f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (fullPermissionEnabled) BlastEmeraldBright.copy(alpha = 0.6f) else WarningAmber.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (fullPermissionEnabled) Icons.Rounded.Security else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (fullPermissionEnabled) BlastEmeraldBright else WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (fullPermissionEnabled) {
                                    "Full In-App Permission: ON (100%)"
                                } else {
                                    "Full In-App Permission: OFF (Read-Only)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (fullPermissionEnabled) {
                                    "AI & Browser Agent can edit PopUp, add buttons & control WebView tabs (inside PopUp only)"
                                } else {
                                    "Turn ON to let AI edit PopUp or run Browser Agent tasks"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = fullPermissionEnabled,
                            onCheckedChange = onToggleFullPermission,
                            modifier = Modifier.testTag("ai_full_permission_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            TabRow(selectedTabIndex = selectedTabIndex) {
                Tab(
                    selected = selectedTabIndex == 0,
                    onClick = { selectedTabIndex = 0 },
                    text = {
                        Text(if (selectedMode == AiStudioMode.BROWSER_AGENT) "Browser Agent" else "Chat")
                    },
                    modifier = Modifier.testTag("ai_tab_primary")
                )
                Tab(
                    selected = selectedTabIndex == 1,
                    onClick = { selectedTabIndex = 1 },
                    text = { Text("Buttons (${customButtons.size})") },
                    modifier = Modifier.testTag("ai_tab_buttons")
                )
                Tab(
                    selected = selectedTabIndex == 2,
                    onClick = { selectedTabIndex = 2 },
                    text = { Text("Auto (${automationRules.size})") },
                    modifier = Modifier.testTag("ai_tab_automations")
                )
            }

            when (selectedTabIndex) {
                0 -> {
                    if (selectedMode == AiStudioMode.BROWSER_AGENT) {
                        BrowserAgentConsole(
                            agentState = agentState,
                            goalText = agentGoalText,
                            onGoalTextChange = { agentGoalText = it },
                            onStartAgent = { goal ->
                                agentGoalText = ""
                                onStartBrowserAgent(goal)
                            },
                            onStopAgent = onStopBrowserAgent,
                            onWatchLive = onDismiss,
                            onSaveCustomInstructions = onSaveCustomInstructions,
                            onCopyMemoryValue = onCopyMemoryValue,
                            onDeleteMemoryEntry = onDeleteMemoryEntry,
                            listState = agentListState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    } else {
                        Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (chatMessages.isEmpty()) {
                                AiEmptyChatState(
                                    onPickSuggestion = { suggestion ->
                                        promptText = suggestion
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                            } else {
                                LazyColumn(
                                    state = chatListState,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(chatMessages, key = { it.id }) { msg ->
                                        AiMessageBubble(message = msg)
                                    }
                                    if (isAssistantBusy) {
                                        item(key = "streaming_indicator") {
                                            val statusLabel = when (uiState) {
                                                is AiRequestUiState.Streaming -> uiState.statusText
                                                else -> "Thinking..."
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = statusLabel,
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = promptText,
                                    onValueChange = { promptText = it },
                                    placeholder = {
                                        Text(
                                            text = "Tell AI to add a button, start automation, edit PopUp...",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    maxLines = 3,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (promptText.isNotBlank() && !isAssistantBusy) {
                                                val toSend = promptText
                                                promptText = ""
                                                onSendPrompt(toSend)
                                            }
                                        }
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_prompt_input")
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    onClick = {
                                        if (promptText.isNotBlank() && !isAssistantBusy) {
                                            val toSend = promptText
                                            promptText = ""
                                            onSendPrompt(toSend)
                                        }
                                    },
                                    enabled = promptText.isNotBlank() && !isAssistantBusy,
                                    shape = CircleShape,
                                    color = if (promptText.isNotBlank() && !isAssistantBusy) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(48.dp)
                                        .testTag("ai_send_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isAssistantBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                                contentDescription = "Send prompt to AI",
                                                tint = if (promptText.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (customButtons.isEmpty()) {
                        AiSectionEmptyState(
                            icon = Icons.Rounded.Bolt,
                            title = "No AI Custom Buttons Yet",
                            subtitle = "Ask AI in Chat to add a custom button — it will appear in your Bottom Bar & Home screen immediately.",
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(customButtons, key = { it.id }) { btn ->
                                val accent = aiColorFromHex(btn.colorHex)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .background(accent.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = aiIconForKey(btn.iconKey),
                                                contentDescription = btn.label,
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = btn.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = btn.steps.joinToString(" -> ") { it.type.name }
                                                    .ifBlank { "No steps" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRunCustomButton(btn) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = "Run ${btn.label}",
                                                tint = BlastEmeraldBright
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteCustomButton(btn.id) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete ${btn.label}",
                                                tint = ErrorRed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (automationRules.isEmpty()) {
                        AiSectionEmptyState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "No AI Automations Yet",
                            subtitle = "Tell AI to start an automation (e.g., rotate IP every 30s, auto-run script on page load, or 1-tap workflows).",
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(automationRules, key = { it.id }) { rule ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (rule.enabled) BlastEmeraldBright.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = rule.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${rule.trigger.label} • Ran ${rule.runCount}x",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRunAutomationRule(rule) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = "Run ${rule.name}",
                                                    tint = BlastEmeraldBright
                                                )
                                            }
                                            Switch(
                                                checked = rule.enabled,
                                                onCheckedChange = { onToggleAutomationRule(rule.id) }
                                            )
                                            IconButton(
                                                onClick = { onDeleteAutomationRule(rule.id) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete ${rule.name}",
                                                    tint = ErrorRed
                                                )
                                            }
                                        }
                                        if (rule.description.isNotBlank()) {
                                            Text(
                                                text = rule.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = rule.steps.joinToString(" -> ") { it.type.name },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserAgentConsole(
    agentState: BrowserAgentRunState,
    goalText: String,
    onGoalTextChange: (String) -> Unit,
    onStartAgent: (String) -> Unit,
    onStopAgent: () -> Unit,
    onWatchLive: () -> Unit,
    onSaveCustomInstructions: (String) -> Unit,
    onCopyMemoryValue: (String, String) -> Unit,
    onDeleteMemoryEntry: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier
) {
    var rulesExpanded by remember { mutableStateOf(false) }
    var draftRules by remember(agentState.customInstructions) {
        mutableStateOf(agentState.customInstructions)
    }

    val suggestions = listOf(
        "TempMail Niye Asho" to "mail.tm website-e giye ekta notun tempmail create kore copy kore ano",
        "Google Search" to "google.com-e giye 'PopUp privacy browser benchmark' search kore top result summarize koro",
        "Wikipedia Lookup" to "en.wikipedia.org-e giye 'Artificial intelligence' search kore prothom paragraph bujhiye dao",
        "iPhone + Free IP Check" to "Free IP on kore iPhone 16 Pro profile-e switch koro ar whoer.net theke IP dekhao"
    )

    Column(modifier = modifier) {
        // Collapsible Partner Rules & Persistent Memory bar
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { rulesExpanded = !rulesExpanded }
                        .padding(horizontal = 4.dp)
                        .testTag("agent_partner_rules_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = BlastEmeraldBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Partner Rules & Memory (${agentState.workingMemory.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (agentState.customInstructions.isNotBlank()) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = BlastEmeraldBright,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = if (rulesExpanded) {
                            Icons.Rounded.KeyboardArrowUp
                        } else {
                            Icons.Rounded.KeyboardArrowDown
                        },
                        contentDescription = if (rulesExpanded) "Collapse Partner Rules" else "Expand Partner Rules"
                    )
                }

                if (rulesExpanded) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = draftRules,
                            onValueChange = { draftRules = it },
                            placeholder = {
                                Text(
                                    text = "Partner rules (e.g. Always reply in Banglish, prefer mail.tm)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 2,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("agent_rules_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onSaveCustomInstructions(draftRules) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("agent_save_rules_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }

                    if (agentState.workingMemory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            agentState.workingMemory.entries.forEach { (memKey, memValue) ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BlastEmerald.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, BlastEmeraldBright.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onCopyMemoryValue(memKey, memValue) }
                                        .testTag("agent_memory_chip_$memKey")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy $memKey",
                                            tint = BlastEmeraldBright,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "$memKey: $memValue",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 200.dp)
                                        )
                                        IconButton(
                                            onClick = { onDeleteMemoryEntry(memKey) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("agent_memory_delete_$memKey")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Delete $memKey",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (agentState.isRunning || agentState.currentStatus.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (agentState.isRunning) {
                    BlastEmerald.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                },
                border = BorderStroke(
                    1.dp,
                    if (agentState.isRunning) BlastEmeraldBright.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (agentState.isRunning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (agentState.isRunning) {
                                if (agentState.maxSteps > 0) {
                                    "Agent Running • Step ${agentState.currentStep}/${agentState.maxSteps}"
                                } else {
                                    "Agent Running • Step ${agentState.currentStep} (Unlimited)"
                                }
                            } else {
                                "Browser Agent Status"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (agentState.activePlan.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Plan: ${agentState.activePlan}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (agentState.currentStatus.isNotBlank()) {
                        Text(
                            text = agentState.currentStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (agentState.isRunning) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onWatchLive,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("agent_watch_live_button")
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Watch Live")
                            }
                            Button(
                                onClick = onStopAgent,
                                colors = ButtonDefaults.buttonColors(containerColor = ErrorRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("agent_stop_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }
        }

        if (agentState.steps.isEmpty() && !agentState.isRunning) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = BlastEmeraldBright,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Visual AI Partner • Unlimited Steps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Sees live annotated WebView screenshots, pierces Shadow DOM & iframes, taps exact screen coordinates, fills forms, and follows your instructions like a loyal partner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestions.forEach { (title, prompt) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onGoalTextChange(prompt) }
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(agentState.steps, key = { "${it.stepNumber}_${it.actionSummary}_${it.thought.hashCode()}" }) { step ->
                    BrowserAgentStepCard(step = step)
                }
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = goalText,
                onValueChange = onGoalTextChange,
                placeholder = {
                    val hint = agentState.awaitingUserQuestion?.let { "Reply to agent: $it" }
                        ?: "Give Browser Agent a multi-step goal..."
                    Text(
                        text = hint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (goalText.isNotBlank() && !agentState.isRunning) {
                            onStartAgent(goalText)
                        }
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("agent_goal_input")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                onClick = {
                    if (agentState.isRunning) {
                        onStopAgent()
                    } else if (goalText.isNotBlank()) {
                        onStartAgent(goalText)
                    }
                },
                enabled = agentState.isRunning || goalText.isNotBlank(),
                shape = CircleShape,
                color = when {
                    agentState.isRunning -> ErrorRed
                    goalText.isNotBlank() -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .testTag("agent_run_or_stop_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (agentState.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (agentState.isRunning) "Stop Browser Agent" else "Run Browser Agent",
                        tint = if (agentState.isRunning || goalText.isNotBlank()) {
                            Color.White
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserAgentStepCard(step: BrowserAgentStepLog) {
    val borderColor = when {
        step.isError -> ErrorRed.copy(alpha = 0.6f)
        step.isDone -> BlastEmeraldBright.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    }
    val containerColor = when {
        step.isError -> ErrorRed.copy(alpha = 0.1f)
        step.isDone -> BlastEmerald.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Step ${step.stepNumber} • ${step.actionSummary}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        step.isError -> ErrorRed
                        step.isDone -> BlastEmeraldBright
                        else -> MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.weight(1f)
                )
                if (step.isDone) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = BlastEmeraldBright,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (step.thought.isNotBlank()) {
                Text(
                    text = "Thought: ${step.thought}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (step.resultSummary.isNotBlank()) {
                Text(
                    text = step.resultSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun AiEmptyChatState(
    onPickSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = listOf(
        "IG + Free IP Button" to "Bottom bar ar Home e ekta 'IG + IP' button add koro ja click korle Free IP on kore instagram.com open korbe",
        "Auto Rotate IP (30s)" to "Proti 30 second por por Free IP rotate korar ekta automation chalu koro",
        "iPhone 16 + Shield" to "Active browser ke iPhone 16 Pro profile e switch koro ar Privacy Shield ON koro",
        "New Clean Browser" to "Ekta new isolated browser banao ar google.com open koro"
    )
    Column(
        modifier = modifier.padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = BlastEmeraldBright,
            modifier = Modifier.size(38.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "PopUp AI Studio Ready",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Ask AI in Bengali, Banglish, or English to add custom buttons, start automations, or switch to Browser Agent for autonomous web control.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { (title, prompt) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPickSuggestion(prompt) }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMessageBubble(message: AiChatMessage) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val containerColor = when {
        message.isError -> ErrorRed.copy(alpha = 0.14f)
        message.isUser -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        message.isError -> ErrorRed
        message.isUser -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = if (message.isError) BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)) else null,
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!message.isUser) {
                    Text(
                        text = message.mode.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (message.isError) ErrorRed else MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor
                )
                if (message.executedLogs.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    message.executedLogs.forEach { log ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = BlastEmeraldBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = log,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (message.blockedByPermission) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WarningAmber.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "Full Permission is OFF — changes were not applied.",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarningAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiSectionEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
