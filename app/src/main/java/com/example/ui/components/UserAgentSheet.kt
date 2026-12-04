package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.PhoneCatalog
import com.example.browser.UserAgentProvider
import com.example.data.model.PhoneBrand
import com.example.data.model.PhoneOsFamily
import com.example.data.model.PhoneVersionProfile
import com.example.data.model.UserAgentType
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UserAgentSheet(
    currentType: UserAgentType,
    currentUserAgent: String,
    currentProfileLabel: String,
    onSelectQuickType: (UserAgentType) -> Unit,
    onSelectPhoneProfile: (PhoneVersionProfile) -> Unit,
    onApplyCustomUa: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedOs by remember { mutableStateOf(PhoneOsFamily.ALL) }
    var selectedBrand by remember { mutableStateOf(PhoneBrand.ALL) }
    var customUaDraft by remember(currentUserAgent) { mutableStateOf(currentUserAgent) }
    var showCustomEditor by remember { mutableStateOf(false) }

    val filteredProfiles = remember(searchQuery, selectedOs, selectedBrand) {
        val q = searchQuery.trim().lowercase()
        PhoneCatalog.profiles.filter { p ->
            val osMatch = selectedOs == PhoneOsFamily.ALL || p.osFamily == selectedOs
            val brandMatch = selectedBrand == PhoneBrand.ALL || p.brand == selectedBrand
            val queryMatch = q.isEmpty() ||
                p.deviceName.lowercase().contains(q) ||
                p.osVersionLabel.lowercase().contains(q) ||
                p.brand.label.lowercase().contains(q) ||
                p.modelCode.lowercase().contains(q) ||
                p.browserVersion.lowercase().contains(q)
            osMatch && brandMatch && queryMatch
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Phone Versions & User-Agent",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Active: ${currentProfileLabel.ifBlank { currentType.displayName }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { showCustomEditor = !showCustomEditor },
                    modifier = Modifier.testTag("toggle_custom_ua_editor")
                ) {
                    Text(if (showCustomEditor) "Hide UA" else "Edit UA")
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_ua_sheet_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            if (showCustomEditor) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = customUaDraft,
                    onValueChange = { customUaDraft = it },
                    label = { Text("Custom User-Agent String") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_ua_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            onApplyCustomUa(customUaDraft)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("apply_custom_ua_button")
                    ) {
                        Text("Apply Custom UA")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Mode Presets (100% matching Blast Browser presets)
            Text(
                text = "Quick Randomize Modes",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickPresets = listOf(
                    UserAgentType.DEFAULT to Icons.Rounded.PhoneAndroid,
                    UserAgentType.LATEST_ANDROID to Icons.Rounded.PhoneAndroid,
                    UserAgentType.ANDROID_MEDIUM to Icons.Rounded.PhoneAndroid,
                    UserAgentType.ANDROID_KITKAT to Icons.Rounded.PhoneAndroid,
                    UserAgentType.IPHONE_LATEST to Icons.Rounded.PhoneIphone,
                    UserAgentType.IPHONE_OLD to Icons.Rounded.PhoneIphone,
                    UserAgentType.WINDOWS to Icons.Rounded.DesktopWindows,
                    UserAgentType.MAC to Icons.Rounded.LaptopMac
                )
                quickPresets.forEach { (type, icon) ->
                    val isSelected = currentType == type && currentUserAgent.isEmpty() == (type == UserAgentType.DEFAULT)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onSelectQuickType(type)
                            onDismiss()
                        },
                        leadingIcon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(type.shortName) },
                        modifier = Modifier.testTag("ua_quick_${type.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search bar for specific phone versions
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search Samsung, Pixel, iPhone 17, Android 4.4–16, iOS 10–26...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search phones") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phone_version_search_input")
            )

            Spacer(modifier = Modifier.height(8.dp))

            // OS Version Filter Row (Android 16 -> Android 4.4, iOS 18 -> iOS 10, Windows, macOS)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.testTag("os_version_filter_row")
            ) {
                items(PhoneOsFamily.entries, key = { it.name }) { os ->
                    FilterChip(
                        selected = selectedOs == os,
                        onClick = { selectedOs = os },
                        label = { Text(os.label) },
                        modifier = Modifier.testTag("os_filter_${os.name.lowercase()}")
                    )
                }
            }

            // Brand Filter Row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.testTag("brand_filter_row")
            ) {
                items(PhoneBrand.entries, key = { it.name }) { brand ->
                    FilterChip(
                        selected = selectedBrand == brand,
                        onClick = { selectedBrand = brand },
                        label = { Text(brand.label) },
                        modifier = Modifier.testTag("brand_filter_${brand.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${filteredProfiles.size} phone & device versions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = {
                        val picked = filteredProfiles.randomOrNull()
                            ?: UserAgentProvider.pickRandomByFilter(selectedOs, selectedBrand)
                        if (picked != null) {
                            onSelectPhoneProfile(picked)
                            onDismiss()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("randomize_filtered_phone_button")
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Random Pick", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("phone_version_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filteredProfiles, key = { it.id }) { profile ->
                    val isSelected = currentUserAgent == profile.userAgent &&
                        (currentProfileLabel.isBlank() || currentProfileLabel.contains(profile.deviceName, ignoreCase = true))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectPhoneProfile(profile)
                                onDismiss()
                            }
                            .testTag("phone_profile_${profile.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val icon = when {
                                profile.osFamily.isIos -> Icons.Rounded.PhoneIphone
                                profile.osFamily == PhoneOsFamily.WINDOWS -> Icons.Rounded.DesktopWindows
                                profile.osFamily == PhoneOsFamily.MACOS -> Icons.Rounded.LaptopMac
                                else -> Icons.Rounded.PhoneAndroid
                            }
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = profile.deviceName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = profile.osVersionLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "${profile.ramGb}GB RAM • ${profile.romGb}GB ROM • ${profile.processorName} (${profile.cpuCores}c) • ${profile.batteryMah}mAh • ${profile.screenWidthPx}×${profile.screenHeightPx} (${profile.cssWidth}×${profile.cssHeight}) • ${profile.gpuShortName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(1.dp))
                                Text(
                                    text = "${profile.modelCode} • Build/${profile.buildId} • ${profile.browserVersion}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
