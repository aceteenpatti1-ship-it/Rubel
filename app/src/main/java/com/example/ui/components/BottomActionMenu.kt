package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiCustomButton
import com.example.browser.TunnelState
import com.example.browser.UtlsEngineState
import com.example.data.model.ProxyState
import com.example.ui.theme.BlastEmerald
import com.example.ui.theme.BlastEmeraldBright
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.WarningAmber

@Composable
fun BottomActionMenu(
    proxyState: ProxyState,
    tunnelState: TunnelState,
    utlsState: UtlsEngineState = UtlsEngineState.Off(caTrusted = false),
    privacyShieldEnabled: Boolean,
    autoSignupEnabled: Boolean,
    configuredCookieKey: String,
    isSaveConfigured: Boolean,
    clearInProgress: Boolean,
    onToggleTunnel: () -> Unit,
    onShowTunnelDialog: () -> Unit,
    onRotateTunnelIp: () -> Unit,
    onRandomizeDevice: () -> Unit,
    onClearData: () -> Unit,
    onCopyAllCookies: () -> Unit,
    onCopyCookieKey: () -> Unit,
    onConfigureCookieKey: () -> Unit,
    onSaveClick: () -> Unit,
    onConfigureSave: () -> Unit,
    onToggleProxy: () -> Unit,
    onConfigureProxy: () -> Unit,
    onTogglePrivacyShield: () -> Unit,
    onShowPrivacyShieldInfo: () -> Unit,
    onToggleUtls: () -> Unit = {},
    onShowUtlsDialog: () -> Unit = {},
    onToggleAutoSignup: () -> Unit,
    onOpenUserAgent: () -> Unit,
    customAiButtons: List<AiCustomButton> = emptyList(),
    onRunAiCustomButton: (AiCustomButton) -> Unit = {},
    onOpenAiStudio: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(vertical = 8.dp)
                .testTag("bottom_action_menu"),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "tunnel_control") {
                val (tunnelLabel, tunnelDot, tunnelHighlighted, tunnelLoading) = when (tunnelState) {
                    is TunnelState.Connected -> {
                        val badge = tunnelState.activeNode.shortCountryDisplay.ifBlank { "ON" }
                        Quad("IP • $badge", BlastEmeraldBright, true, false)
                    }
                    is TunnelState.Connecting -> Quad("IP ${tunnelState.progress}%", WarningAmber, true, true)
                    is TunnelState.Error -> Quad("Free IP", ErrorRed, false, false)
                    TunnelState.Off -> Quad("Free IP", null, false, false)
                }
                ActionMenuPill(
                    label = tunnelLabel,
                    icon = Icons.Rounded.Public,
                    testTag = "tunnel_control_button",
                    highlighted = tunnelHighlighted,
                    accentDotColor = tunnelDot,
                    isLoading = tunnelLoading,
                    onClick = onToggleTunnel,
                    onLongClick = onShowTunnelDialog
                )
            }

            if (tunnelState is TunnelState.Connected) {
                item(key = "tunnel_new_ip") {
                    ActionMenuPill(
                        label = "New IP",
                        icon = Icons.Rounded.Autorenew,
                        testTag = "tunnel_new_ip_button",
                        highlighted = true,
                        onClick = onRotateTunnelIp
                    )
                }
            }

            item(key = "randomize_device") {
                ActionMenuPill(
                    label = "New Device",
                    icon = Icons.Rounded.Shuffle,
                    testTag = "randomize_device_button",
                    highlighted = true,
                    accentDotColor = if (privacyShieldEnabled) BlastEmeraldBright else null,
                    onClick = onRandomizeDevice,
                    onLongClick = onShowPrivacyShieldInfo
                )
            }

            item(key = "privacy_shield") {
                ActionMenuPill(
                    label = "Shield",
                    icon = Icons.Rounded.Shield,
                    testTag = "privacy_shield_button",
                    highlighted = privacyShieldEnabled,
                    accentDotColor = if (privacyShieldEnabled) BlastEmeraldBright else null,
                    onClick = onTogglePrivacyShield,
                    onLongClick = onShowPrivacyShieldInfo
                )
            }

            item(key = "utls_engine") {
                val isUtlsActive = utlsState is UtlsEngineState.Active
                val isUtlsError = utlsState is UtlsEngineState.Error
                val (utlsLabel, utlsDot, utlsHighlighted) = when (utlsState) {
                    is UtlsEngineState.Active -> Triple("uTLS ON", Color.White, true)
                    UtlsEngineState.NeedsCaInstall -> Triple("uTLS CA", WarningAmber, false)
                    is UtlsEngineState.Error -> Triple("uTLS Err", Color.White, true)
                    UtlsEngineState.Unavailable -> Triple("uTLS N/A", null, false)
                    is UtlsEngineState.Off -> Triple("uTLS", null, false)
                }
                ActionMenuPill(
                    label = utlsLabel,
                    icon = Icons.Rounded.Https,
                    testTag = "utls_engine_button",
                    highlighted = utlsHighlighted,
                    accentDotColor = utlsDot,
                    activeContainerColor = when {
                        isUtlsActive -> BlastEmerald
                        isUtlsError -> ErrorRed
                        else -> null
                    },
                    activeContentColor = if (isUtlsActive || isUtlsError) Color.White else null,
                    activeBorderColor = when {
                        isUtlsActive -> BlastEmeraldBright
                        isUtlsError -> ErrorRed
                        else -> null
                    },
                    onClick = onToggleUtls,
                    onLongClick = onShowUtlsDialog
                )
            }

            item(key = "auto_signup") {
                ActionMenuPill(
                    label = if (autoSignupEnabled) "Auto ON" else "Auto",
                    icon = Icons.Rounded.Bolt,
                    testTag = "auto_signup_button",
                    highlighted = autoSignupEnabled,
                    accentDotColor = if (autoSignupEnabled) BlastEmeraldBright else null,
                    onClick = onToggleAutoSignup
                )
            }

            item(key = "user_agent") {
                ActionMenuPill(
                    label = "Phones / UA",
                    icon = Icons.Rounded.PhoneAndroid,
                    testTag = "user_agent_menu_button",
                    onClick = onOpenUserAgent
                )
            }

            item(key = "clear_data") {
                ActionMenuPill(
                    label = "Clear",
                    icon = Icons.Rounded.DeleteOutline,
                    testTag = "clear_data",
                    isLoading = clearInProgress,
                    onClick = onClearData
                )
            }

            item(key = "copy_all_cookies") {
                ActionMenuPill(
                    label = "Cookies",
                    icon = Icons.Rounded.ContentCopy,
                    testTag = "copy_all_cookies",
                    onClick = onCopyAllCookies
                )
            }

            item(key = "copy_cookie_key") {
                ActionMenuPill(
                    label = configuredCookieKey.ifBlank { "c_user" },
                    icon = Icons.Rounded.Key,
                    testTag = "copy_cookie_key",
                    onClick = onCopyCookieKey,
                    onLongClick = onConfigureCookieKey
                )
            }

            item(key = "save_to_file") {
                ActionMenuPill(
                    label = "Save",
                    icon = Icons.Rounded.Save,
                    testTag = "save_to_file",
                    accentDotColor = if (isSaveConfigured) BlastEmeraldBright else null,
                    onClick = onSaveClick,
                    onLongClick = onConfigureSave
                )
            }

            item(key = "proxy_control") {
                val (dotColor, isActive) = when (proxyState) {
                    is ProxyState.Active -> BlastEmeraldBright to (tunnelState is TunnelState.Off)
                    is ProxyState.Applying -> WarningAmber to true
                    is ProxyState.Failed -> ErrorRed to false
                    else -> null to false
                }
                ActionMenuPill(
                    label = "Proxy",
                    icon = Icons.Rounded.VpnLock,
                    testTag = "proxy_control",
                    highlighted = isActive,
                    accentDotColor = if (tunnelState is TunnelState.Off) dotColor else null,
                    isLoading = proxyState is ProxyState.Applying,
                    onClick = onToggleProxy,
                    onLongClick = onConfigureProxy
                )
            }

            items(customAiButtons, key = { "ai_btn_${it.id}" }) { customBtn ->
                val accent = aiColorFromHex(customBtn.colorHex)
                ActionMenuPill(
                    label = customBtn.label,
                    icon = aiIconForKey(customBtn.iconKey),
                    testTag = "ai_custom_bottom_btn_${customBtn.id}",
                    highlighted = true,
                    accentDotColor = accent,
                    activeBorderColor = accent.copy(alpha = 0.7f),
                    onClick = { onRunAiCustomButton(customBtn) },
                    onLongClick = onOpenAiStudio
                )
            }

            item(key = "ai_studio_pill") {
                ActionMenuPill(
                    label = "AI Studio",
                    icon = Icons.Rounded.AutoAwesome,
                    testTag = "bottom_ai_studio_button",
                    highlighted = true,
                    onClick = onOpenAiStudio
                )
            }
        }
    }
}

private data class Quad(
    val label: String,
    val dot: Color?,
    val highlighted: Boolean,
    val loading: Boolean
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionMenuPill(
    label: String,
    icon: ImageVector,
    testTag: String,
    highlighted: Boolean = false,
    accentDotColor: Color? = null,
    activeContainerColor: Color? = null,
    activeContentColor: Color? = null,
    activeBorderColor: Color? = null,
    isLoading: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val bg = when {
        highlighted && activeContainerColor != null -> activeContainerColor
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        highlighted && activeContentColor != null -> activeContentColor
        highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        highlighted && activeBorderColor != null -> activeBorderColor
        highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = fg
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                color = fg
            )
            if (accentDotColor != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(accentDotColor, CircleShape)
                )
            }
        }
    }
}
