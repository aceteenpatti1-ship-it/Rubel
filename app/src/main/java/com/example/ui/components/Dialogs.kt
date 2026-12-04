package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.browser.BrowserPreset
import com.example.ui.theme.MonoFontFamily

@Composable
fun AddBrowserDialog(
    initialPreset: BrowserPreset,
    suggestedNameForPreset: (BrowserPreset) -> String,
    onShufflePreset: (excludeId: String) -> BrowserPreset,
    onOpenBrowserPicker: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, BrowserPreset) -> Unit
) {
    var selectedPreset by remember(initialPreset) { mutableStateOf(initialPreset) }
    var name by remember(initialPreset) { mutableStateOf(suggestedNameForPreset(initialPreset)) }
    var userEditedName by remember(initialPreset) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New browser") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Each new browser gets a different browser engine & isolated profile. Hold 'New browser' anytime to pick manually.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(Color(selectedPreset.badgeColorHex), RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = selectedPreset.shortCode,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedPreset.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${selectedPreset.platform.label} • ${selectedPreset.engineLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = onShufflePreset(selectedPreset.id)
                                selectedPreset = next
                                if (!userEditedName) {
                                    name = suggestedNameForPreset(next)
                                }
                            },
                            modifier = Modifier.testTag("shuffle_browser_preset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Pick another browser",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        userEditedName = true
                    },
                    label = { Text("Browser name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_browser_name_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, selectedPreset) },
                modifier = Modifier.testTag("confirm_add_browser_button")
            ) {
                Text("Add browser")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onOpenBrowserPicker,
                modifier = Modifier.testTag("open_browser_picker_from_dialog_button")
            ) {
                Text("Choose")
            }
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun CloseBrowserDialog(
    browserName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Close $browserName") },
        text = {
            Text("This browser and its tab will be closed.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_close_browser_button")
            ) {
                Text("Delete")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ClearDataDialog(
    browserName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear Data for $browserName") },
        text = {
            Text("All cookies, cache, web storage, and tabs for $browserName will be cleared.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_clear_data_button")
            ) {
                Text("Clear Data")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun CookieKeyDialog(
    currentKey: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var keyInput by remember(currentKey) { mutableStateOf(currentKey) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cookie Key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the cookie name to extract (e.g. c_user, xs, datr, sessionid).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("Cookie key") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cookie_key_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(keyInput) },
                modifier = Modifier.testTag("confirm_cookie_key_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ProxySettingsDialog(
    currentProxy: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClearProxy: () -> Unit
) {
    var proxyInput by remember(currentProxy) { mutableStateOf(currentProxy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Proxy Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Routes browser traffic through a proxy. Tap the Proxy button in the bottom menu to toggle on/off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = proxyInput,
                    onValueChange = { proxyInput = it },
                    label = { Text("Proxy address") },
                    placeholder = { Text("ip:port  or  socks5://user:pass@ip:port") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("proxy_address_input")
                )
                Text(
                    text = "Saved credentials are encrypted via Android KeyStore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(proxyInput) },
                modifier = Modifier.testTag("save_proxy_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            if (currentProxy.isNotBlank()) {
                TextButton(
                    onClick = onClearProxy,
                    modifier = Modifier.testTag("clear_proxy_button")
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun MultiProfileUnavailableDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("⚠ Isolated Profiles Unavailable") },
        text = {
            Text(
                "This device's WebView does not support isolated browser profiles. Update Android System WebView from Google Play Store to enable this feature."
            )
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

@Composable
fun PrivacyShieldDialog(
    enabled: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (enabled) "Fake Device Shield: ON" else "Fake Device Shield: OFF")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Replaces your real phone hardware and software with realistic fake device specs so websites never see your original phone:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "• Spoofs phone model, brand, OS & Client Hints\n" +
                        "• Emulates OEM system fonts (SamsungOne / MiSans / Google Sans)\n" +
                        "• Reports GPU-accurate WebGL limits & shader precision (Adreno / Mali / Xclipse)\n" +
                        "• Matches SoC video codecs, HDR & display gamut (AV1 / HEVC / DV)\n" +
                        "• Isolates Web Workers, OffscreenCanvas & full Intl locale/timezone\n" +
                        "• Simulates natural handheld motion, live battery drain & network jitter\n" +
                        "• Auto-pauses background tabs to prevent cross-IP cookie leaks\n" +
                        "• Blocks WebRTC real IP leaks, GPS, File & Telemetry",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onToggle()
                    onDismiss()
                },
                modifier = Modifier.testTag("toggle_privacy_shield_confirm_button")
            ) {
                Text(if (enabled) "Turn OFF" else "Turn ON")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun TunnelStatusDialog(
    tunnelState: com.example.browser.TunnelState,
    customPoolText: String,
    onToggleTunnel: () -> Unit,
    onRotateIp: () -> Unit,
    onSaveCustomPool: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var poolInput by remember(customPoolText) { mutableStateOf(customPoolText) }

    val statusText = when (tunnelState) {
        com.example.browser.TunnelState.Off ->
            "Disconnected — tap Connect Free IP to route browser traffic through verified HTTP/HTTPS/SOCKS5 IPs (Instagram compatible)."
        is com.example.browser.TunnelState.Connecting ->
            "Connecting (${tunnelState.progress}%): ${tunnelState.summary}"
        is com.example.browser.TunnelState.Connected -> {
            val countryLine = tunnelState.activeNode.countryDisplay
                .takeIf { it.isNotBlank() }
                ?.let { "Country: $it\n" }
                .orEmpty()
            "${countryLine}Connected via ${tunnelState.activeNode.displayHostPort} " +
                "(${tunnelState.activeNode.protocol.label}, ${tunnelState.activeNode.latencyMs}ms) • " +
                "IP #${tunnelState.ipChangeCount} (${tunnelState.poolSize} live IPs in pool)."
        }
        is com.example.browser.TunnelState.Error ->
            "Error: ${tunnelState.message}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Free IP Tunnel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (tunnelState is com.example.browser.TunnelState.Connected) {
                    Text(
                        text = "Tap 'Change IP' to switch instantly to another verified live IP in the pool.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = poolInput,
                    onValueChange = { poolInput = it },
                    label = { Text("Custom proxy pool (optional, 1 per line)") },
                    placeholder = {
                        Text(
                            "http://ip:port\nsocks5://user:pass@ip:port\nip:port:user:pass",
                            fontFamily = MonoFontFamily
                        )
                    },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tunnel_custom_pool_input")
                )
                Text(
                    text = "Leave blank to auto-fetch live IPs, or paste your own HTTP/HTTPS/SOCKS5 proxies and tap Save Pool.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (tunnelState is com.example.browser.TunnelState.Connected) {
                Button(
                    onClick = {
                        onRotateIp()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("tunnel_dialog_new_ip_button")
                ) {
                    Text("Change IP")
                }
            } else {
                Button(
                    onClick = {
                        if (poolInput.trim() != customPoolText.trim()) {
                            onSaveCustomPool(poolInput)
                        }
                        onToggleTunnel()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("tunnel_dialog_toggle_button")
                ) {
                    Text(
                        if (tunnelState is com.example.browser.TunnelState.Connecting) "Cancel" else "Connect Free IP"
                    )
                }
            }
        },
        dismissButton = {
            if (poolInput.trim() != customPoolText.trim()) {
                TextButton(
                    onClick = { onSaveCustomPool(poolInput) },
                    modifier = Modifier.testTag("tunnel_dialog_save_pool_button")
                ) {
                    Text("Save Pool")
                }
            }
            if (tunnelState is com.example.browser.TunnelState.Connected) {
                TextButton(
                    onClick = {
                        onToggleTunnel()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("tunnel_dialog_disconnect_button")
                ) {
                    Text("Disconnect", color = MaterialTheme.colorScheme.error)
                }
            }
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun UtlsEngineDialog(
    utlsState: com.example.browser.UtlsEngineState,
    currentProfileKey: String,
    onInstallCa: () -> Unit,
    onToggleUtls: () -> Unit,
    onDismiss: () -> Unit
) {
    val profileLabel = com.example.browser.UtlsEngineManager.profileDisplayLabel(currentProfileKey)
    val isActive = utlsState is com.example.browser.UtlsEngineState.Active
    val caTrusted = when (utlsState) {
        is com.example.browser.UtlsEngineState.Active -> utlsState.caTrusted
        is com.example.browser.UtlsEngineState.Off -> utlsState.caTrusted
        else -> false
    }
    val statusDescription = when (utlsState) {
        com.example.browser.UtlsEngineState.Unavailable ->
            "Native uTLS library (arm64-v8a) is unavailable on this CPU/emulator. Clean HTTP header stripping still runs for this browser."
        com.example.browser.UtlsEngineState.NeedsCaInstall,
        is com.example.browser.UtlsEngineState.Off ->
            "TLS Profile: $profileLabel\nLocal CA status: ${if (caTrusted) "Trusted in System" else "Verified automatically inside PopUp"}.\n\nTap Turn ON to match this browser's TLS JA4 & HTTP/2 fingerprint."
        is com.example.browser.UtlsEngineState.Active ->
            "Active ✓${if (utlsState.localPort > 0) " (port ${utlsState.localPort})" else ""}\nTLS Profile: ${com.example.browser.UtlsEngineManager.profileDisplayLabel(utlsState.profileKey)}\nUpstream: ${utlsState.upstreamLabel}"
        is com.example.browser.UtlsEngineState.Error ->
            "Error: ${utlsState.message}"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("uTLS TLS/HTTP2 Engine") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = statusDescription,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Matches Chrome, iOS Safari, Firefox, and Edge TLS ClientHello & HTTP/2 fingerprints independently per browser—no root required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (utlsState is com.example.browser.UtlsEngineState.Unavailable) {
                Button(onClick = onDismiss) {
                    Text("OK")
                }
            } else {
                Button(
                    onClick = {
                        onToggleUtls()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("utls_toggle_confirm_button")
                ) {
                    Text(if (isActive) "Turn OFF" else "Turn ON")
                }
            }
        },
        dismissButton = {
            if (utlsState !is com.example.browser.UtlsEngineState.Unavailable && !caTrusted) {
                TextButton(
                    onClick = onInstallCa,
                    modifier = Modifier.testTag("utls_install_ca_button")
                ) {
                    Text("Export CA")
                }
            }
            if (utlsState !is com.example.browser.UtlsEngineState.Unavailable) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}
