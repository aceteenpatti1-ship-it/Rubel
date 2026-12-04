package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.browser.PhoneCatalog
import com.example.ui.theme.BlastEmerald
import com.example.ui.theme.BlastEmeraldBright

@Composable
fun AboutDrawerSheet(
    onCloseMenu: () -> Unit,
    onOpenPhoneVersions: () -> Unit,
    onOpenUtlsEngine: () -> Unit = {},
    onOpenAiStudio: () -> Unit = {},
    onOpenTelegram: () -> Unit = {}
) {
    ModalDrawerSheet(
        modifier = Modifier
            .width(310.dp)
            .testTag("about_drawer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            brush = Brush.linearGradient(listOf(BlastEmerald, BlastEmeraldBright)),
                            shape = RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("POPUP", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Version 1.0.0",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onCloseMenu,
                    modifier = Modifier.testTag("close_about_drawer_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close menu")
                }
            }

            HorizontalDivider()

            DrawerFeatureRow(
                icon = Icons.Rounded.Layers,
                title = "Multi-Browser Architecture",
                description = "Run multiple independent browser workspaces side by side."
            )
            DrawerFeatureRow(
                icon = Icons.Rounded.Security,
                title = "Isolated Profiles",
                description = "Each browser maintains separate cookies, web storage, and cache."
            )
            Surface(
                onClick = {
                    onCloseMenu()
                    onOpenPhoneVersions()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    DrawerFeatureRow(
                        icon = Icons.Rounded.Devices,
                        title = "User-Agent Emulation (${PhoneCatalog.profiles.size}+ Phones)",
                        description = "Realistic entropy profiles across Android 4.4–16, iOS 10–18.4, Windows, and macOS."
                    )
                }
            }
            Surface(
                onClick = {
                    onCloseMenu()
                    onOpenUtlsEngine()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    DrawerFeatureRow(
                        icon = Icons.Rounded.Https,
                        title = "uTLS TLS/HTTP2 Engine",
                        description = "Per-device JA3/JA4 & HTTP/2 ClientHello engine (no root, 1-tap CA)."
                    )
                }
            }
            DrawerFeatureRow(
                icon = Icons.Rounded.VpnLock,
                title = "Secure Proxy Tunnel",
                description = "Dynamic proxy routing with encrypted KeyStore credential storage."
            )
            DrawerFeatureRow(
                icon = Icons.Rounded.TableChart,
                title = "Structured Export",
                description = "Session cookies and custom data export to TXT or OOXML XLSX."
            )

            Surface(
                onClick = {
                    onCloseMenu()
                    onOpenAiStudio()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    DrawerFeatureRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "PopUp AI Studio & Browser Agent",
                        description = "Autonomous Browser Use agent + AI editor with Full Permission toggle (sandboxed inside PopUp)."
                    )
                }
            }

            Surface(
                onClick = {
                    onCloseMenu()
                    onOpenTelegram()
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
            ) {
                Box(modifier = Modifier.padding(10.dp)) {
                    DrawerFeatureRow(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        title = "Telegram Vault (Isolated)",
                        description = "Separate persistent Telegram login. Direct IP & immune to Clear / Device changes."
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.SaveAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "PopUp Engine",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Text(
                    text = "v1.0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DrawerFeatureRow(
    icon: ImageVector,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
