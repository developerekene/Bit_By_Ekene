package com.devekene.bit.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPasteSearch
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.devekene.bit.data.preferences.BitUserPreferences
import com.devekene.bit.model.AppAccentPalette
import com.devekene.bit.model.AppThemeMode
import com.devekene.bit.model.MediaFormatType
import com.devekene.bit.service.QueueScheduler
import com.devekene.bit.util.FilenameTemplateFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BitSettingsSheet(
    preferences: BitUserPreferences,
    onDismiss: () -> Unit,
    onThemeSelected: (AppThemeMode) -> Unit,
    onAccentPaletteSelected: (AppAccentPalette) -> Unit,
    onWifiOnlyToggled: (Boolean) -> Unit,
    onAutoRetryToggled: (Boolean) -> Unit,
    onChargingOnlyToggled: (Boolean) -> Unit,
    onScheduledQuietWindowToggled: (Boolean) -> Unit,
    onQuietStartHourSelected: (Int) -> Unit,
    onSmartClipboardToggled: (Boolean) -> Unit,
    onFilenameTemplateChanged: (String) -> Unit,
    onBatteryFriendlyToggled: (Boolean) -> Unit,
    onHapticsToggled: (Boolean) -> Unit,
    onSetVaultPin: (String) -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onReplayOnboarding: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf(preferences.vaultPin) }
    var templateInput by remember(preferences.filenameTemplate) { mutableStateOf(preferences.filenameTemplate) }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text(if (preferences.vaultPin.isBlank()) "Set Vault PIN" else "Update Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Used as a local fallback when device biometrics are unavailable. Leave blank to clear.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                        label = { Text("4 to 6 digit PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetVaultPin(pinInput)
                        showPinDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "bit Studio Settings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "v2.0 • 100% on-device preferences, themes & local backup",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Theme Switcher (Light / Dark / AMOLED)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Appearance & Accent",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = preferences.themeMode == mode
                        val icon = when (mode) {
                            AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                            AppThemeMode.DARK -> Icons.Rounded.DarkMode
                            AppThemeMode.AMOLED -> Icons.Rounded.NightsStay
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onThemeSelected(mode) }
                                .testTag("theme_${mode.name.lowercase()}"),
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Accent Palette Swatches
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppAccentPalette.entries.forEach { palette ->
                        if (palette == AppAccentPalette.DYNAMIC && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                            return@forEach
                        }
                        val isSelected = preferences.accentPalette == palette
                        FilterChip(
                            selected = isSelected,
                            onClick = { onAccentPaletteSelected(palette) },
                            label = { Text(palette.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.previewColorHex))
                                )
                            },
                            shape = CircleShape,
                            modifier = Modifier.testTag("accent_${palette.name.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Queue, Charging & Smart Automation
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Queue, Scheduling & Smart Tools",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.ContentPasteSearch,
                    title = "Smart Clipboard Banner",
                    subtitle = "Offer one-tap paste when returning with a copied media link",
                    checked = preferences.smartClipboardBanner,
                    onCheckedChange = onSmartClipboardToggled,
                    testTag = "settings_clipboard_banner_switch"
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Wifi,
                    title = "Wi-Fi Only for Remote Links",
                    subtitle = "Pause web downloads on cellular data; local files always run offline",
                    checked = preferences.wifiOnlyMode,
                    onCheckedChange = onWifiOnlyToggled,
                    testTag = "settings_wifi_only_switch"
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Charging-Only Queue (WorkManager)",
                    subtitle = "Automatically wait until plugged in before running queued jobs",
                    checked = preferences.chargingOnlyMode,
                    onCheckedChange = onChargingOnlyToggled,
                    testTag = "settings_charging_only_switch"
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Schedule,
                    title = "Quiet-Window Overnight Queue",
                    subtitle = "Defer heavy batches until ${QueueScheduler.formatHour(preferences.quietStartHour)} (6-hour window)",
                    checked = preferences.scheduledQuietWindow,
                    onCheckedChange = onScheduledQuietWindowToggled,
                    testTag = "settings_quiet_window_switch"
                )

                if (preferences.scheduledQuietWindow) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(21, 22, 23, 0, 1).forEach { hr ->
                            FilterChip(
                                selected = preferences.quietStartHour == hr,
                                onClick = { onQuietStartHourSelected(hr) },
                                label = { Text(QueueScheduler.formatHour(hr)) },
                                shape = CircleShape
                            )
                        }
                    }
                }

                SettingsToggleRow(
                    icon = Icons.Rounded.Refresh,
                    title = "Automatic Connection Retry",
                    subtitle = "Automatically retry dropped link fetches up to 3 times",
                    checked = preferences.autoRetryEnabled,
                    onCheckedChange = onAutoRetryToggled,
                    testTag = "settings_auto_retry_switch"
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.BatterySaver,
                    title = "Battery Saver Encoding",
                    subtitle = "Gentle background CPU pacing for cooler long batches",
                    checked = preferences.batteryFriendlyMode,
                    onCheckedChange = onBatteryFriendlyToggled,
                    testTag = "settings_battery_switch"
                )

                SettingsToggleRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Completion Haptics",
                    subtitle = "Tactile vibration pulse when conversions finish",
                    checked = preferences.hapticFeedbackEnabled,
                    onCheckedChange = onHapticsToggled,
                    testTag = "settings_haptics_switch"
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Custom Filename Template
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Filename Template",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = templateInput,
                    onValueChange = {
                        templateInput = it
                        onFilenameTemplateChanged(it)
                    },
                    label = { Text("Tokens: {title}, {artist}, {quality}, {format}, {date}") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_filename_template_input"),
                    shape = MaterialTheme.shapes.small
                )
                val previewName = FilenameTemplateFormatter.format(
                    template = templateInput,
                    title = "Midnight_Session",
                    artist = "StudioMix",
                    quality = "320kbps",
                    format = MediaFormatType.MP3,
                    folder = preferences.selectedSubfolder
                )
                Text(
                    text = "Preview: $previewName.mp3",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilenameTemplateFormatter.PRESET_TEMPLATES.forEach { (label, tpl) ->
                        FilterChip(
                            selected = templateInput == tpl,
                            onClick = {
                                templateInput = tpl
                                onFilenameTemplateChanged(tpl)
                            },
                            label = { Text(label) },
                            shape = CircleShape
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Portable Local Backup (SAF JSON — 100% offline)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Portable Local Backup (No Cloud)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Save or restore custom presets, playlists, folders, settings, and history as a local JSON file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportLocalBackup,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_export_backup_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON")
                    }

                    OutlinedButton(
                        onClick = onImportLocalBackup,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_import_backup_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore JSON")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Vault Security & Guide
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Privacy & Shortcuts",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pinInput = preferences.vaultPin
                            showPinDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_vault_pin_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (preferences.vaultPin.isBlank()) "Set Vault PIN" else "Change PIN")
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onReplayOnboarding()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("settings_replay_guide_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Feature Guide")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
