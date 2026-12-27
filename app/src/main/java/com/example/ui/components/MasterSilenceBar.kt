package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ActivePersona
import com.example.data.VoiceMode
import com.example.ui.theme.CyanCore
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.SilentCrimsonDark
import com.example.ui.theme.SurfaceHud
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronEmber

@Composable
fun MasterSilenceHeader(
    voiceMode: VoiceMode,
    isSilentMode: Boolean,
    activePersona: ActivePersona,
    onStopClick: () -> Unit,
    onTalkClick: () -> Unit,
    onOpenChatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUltron = activePersona == ActivePersona.ULTRON
    val accent by animateColorAsState(
        targetValue = when {
            voiceMode == VoiceMode.SILENT_MODE -> SilentCrimson
            isUltron -> UltronEmber
            voiceMode == VoiceMode.THINKING -> SilentAmber
            else -> CyanCore
        },
        animationSpec = tween(250),
        label = "header_accent"
    )

    val statusText = when (voiceMode) {
        VoiceMode.SILENT_MODE -> stringResource(R.string.status_silent_mode)
        VoiceMode.WAKE_WORD_ONLY -> stringResource(R.string.status_wake_listening)
        VoiceMode.ACTIVE_LISTENING -> stringResource(R.string.status_active_listening)
        VoiceMode.SPEAKING -> stringResource(R.string.status_speaking)
        VoiceMode.THINKING -> stringResource(R.string.status_thinking)
    }

    val stopDesc = stringResource(R.string.cd_stop_override)
    val talkDesc = stringResource(R.string.cd_talk_wake)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            color = SurfaceHud.copy(alpha = 0.92f),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isUltron) "ULTRON" else "JARVIS",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenChatClick,
                modifier = Modifier.testTag("header_chat_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Open conversation history",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (isSilentMode) {
                Surface(
                    onClick = onTalkClick,
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier
                        .testTag("header_talk_button")
                        .semantics { contentDescription = talkDesc }
                        .border(1.dp, CyanCore.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GraphicEq,
                            contentDescription = null,
                            tint = CyanCore,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.wake_talk),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanCore
                        )
                    }
                }
            } else {
                Surface(
                    onClick = onStopClick,
                    shape = RoundedCornerShape(999.dp),
                    color = SilentCrimsonDark,
                    modifier = Modifier
                        .testTag("header_stop_button")
                        .semantics { contentDescription = stopDesc }
                        .border(1.dp, SilentCrimson, RoundedCornerShape(999.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stop,
                            contentDescription = null,
                            tint = SilentCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.master_stop),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SilentIndicatorIcon(isSilent: Boolean, modifier: Modifier = Modifier) {
    Icon(
        imageVector = if (isSilent) Icons.Filled.MicOff else Icons.Filled.GraphicEq,
        contentDescription = null,
        tint = if (isSilent) SilentCrimson else CyanCore,
        modifier = modifier
    )
}
