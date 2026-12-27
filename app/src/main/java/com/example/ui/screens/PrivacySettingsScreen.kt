package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.JarvisUiState
import com.example.ui.components.HudGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryStatChip
import com.example.ui.theme.CyanCore
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.SilentCrimsonDark
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TealPulse
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrivacySettingsScreen(
    uiState: JarvisUiState,
    onForceStop: () -> Unit,
    onTestUnsolicitedBlock: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onToggleOfflineOnly: (Boolean) -> Unit,
    onToggleBatterySaver: (Boolean) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onSpeechPitchChange: (Float) -> Unit,
    onRequestWipeAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val silence = uiState.silenceState

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeader(
                title = "Privacy & Silence Control",
                subtitle = "Master override policy, wake-word safeguards, and audio telemetry"
            )

            // Master Strict Silence Control Panel
            HudGlassCard(
                borderColor = if (silence.isSilentMode) SilentCrimson else CyanCore
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (silence.isSilentMode) Icons.Filled.VolumeOff else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = if (silence.isSilentMode) SilentCrimson else CyanCore,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (silence.isSilentMode) "STRICT SILENT MODE LOCKED" else "ACTIVE VOICE SESSION",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (silence.isSilentMode) SilentCrimson else CyanCore
                        )
                        Text(
                            text = silence.lastOverrideReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onForceStop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SilentCrimson,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_force_stop_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Force Silent")
                    }
                    OutlinedButton(
                        onClick = onTestUnsolicitedBlock,
                        border = BorderStroke(1.dp, SilentAmber.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_silence_block_button")
                    ) {
                        Icon(
                            Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = SilentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Test Block", color = SilentAmber)
                    }
                }
            }

            // Real-time Audio Privacy Telemetry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip("AUDIO UPLOADED", "0 B", StatusSuccess, Modifier.weight(1f))
                TelemetryStatChip("OVERRIDES", "${silence.overrideCount}", SilentCrimson, Modifier.weight(1f))
                TelemetryStatChip("BLOCKED SPEECH", "${silence.blockedSpeechAttempts}", SilentAmber, Modifier.weight(1f))
            }

            // Wake Word & Background Settings
            HudGlassCard {
                Text("Wake-Word & Power", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(10.dp))
                SettingToggleRow(
                    title = "On-Device Wake Word (\"Talk\")",
                    subtitle = "Listen solely for \"Talk\" and \"Stop\" phrases locally.",
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = onToggleWakeWord,
                    tag = "toggle_wake_word"
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "Background Wake-Word Service",
                    subtitle = "Keeps minimal silent foreground monitor where Android permits.",
                    checked = settings.backgroundServiceEnabled,
                    onCheckedChange = onToggleBackgroundService,
                    tag = "toggle_bg_service"
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "Prefer Offline Speech Engine",
                    subtitle = "Prevents raw voice audio from leaving the device.",
                    checked = settings.offlineOnlySpeech,
                    onCheckedChange = onToggleOfflineOnly,
                    tag = "toggle_offline_speech"
                )
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "Battery Saver Listener Cadence",
                    subtitle = "Reduces wake-word restart frequency to preserve battery.",
                    checked = settings.batterySaverMode,
                    onCheckedChange = onToggleBatterySaver,
                    tag = "toggle_battery_saver"
                )
            }

            // Voice Synthesis Tuning
            HudGlassCard {
                Text("Voice Synthesis", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Speech Rate: ${String.format(Locale.US, "%.2fx", settings.speechRate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = onSpeechRateChange,
                    valueRange = 0.65f..1.45f,
                    colors = SliderDefaults.colors(thumbColor = CyanCore, activeTrackColor = CyanCore)
                )
                Text(
                    text = "Voice Pitch: ${String.format(Locale.US, "%.2fx", settings.speechPitch)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Slider(
                    value = settings.speechPitch,
                    onValueChange = onSpeechPitchChange,
                    valueRange = 0.75f..1.25f,
                    colors = SliderDefaults.colors(thumbColor = TealPulse, activeTrackColor = TealPulse)
                )
            }

            // Audio Privacy Audit Trail
            HudGlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = TealPulse, modifier = Modifier.size(18.dp))
                    Text("Privacy & Override Audit", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Spacer(Modifier.height(8.dp))
                if (uiState.privacyEvents.isEmpty()) {
                    Text(
                        text = "No privacy or override events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.privacyEvents.take(8).forEach { event ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = fmt.format(Date(event.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = event.eventType,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (event.eventType.contains("SILENCE") || event.eventType.contains("BLOCKED")) {
                                            SilentCrimson
                                        } else {
                                            CyanCore
                                        }
                                    )
                                    Text(
                                        text = event.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Wipe Local Data Control
            OutlinedButton(
                onClick = onRequestWipeAll,
                border = BorderStroke(1.dp, SilentCrimson),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = SilentCrimsonDark.copy(alpha = 0.35f),
                    contentColor = SilentCrimson
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wipe_local_data_button")
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Wipe All Local Data & Lock Silent Mode")
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = CyanCore
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
