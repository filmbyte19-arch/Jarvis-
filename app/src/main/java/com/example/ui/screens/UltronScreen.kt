package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActivePersona
import com.example.data.UltronArtifactEntity
import com.example.data.UltronWorkType
import com.example.ui.JarvisUiState
import com.example.ui.components.HudGlassCard
import com.example.ui.theme.CyanCore
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHud
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronAmber
import com.example.ui.theme.UltronDark
import com.example.ui.theme.UltronEmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UltronScreen(
    uiState: JarvisUiState,
    onActivateUltron: () -> Unit,
    onReturnJarvis: () -> Unit,
    onStopAll: () -> Unit,
    onRunUltronWork: (UltronWorkType, prompt: String, recipientEmail: String, preferredEmailApp: String) -> Unit,
    onEmailArtifact: (UltronArtifactEntity, overrideRecipient: String, preferredEmailApp: String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDeleteArtifact: (Long) -> Unit,
    onSaveDefaultEmail: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedType by rememberSaveable { mutableStateOf(UltronWorkType.DEEP_RESEARCH) }
    var promptText by rememberSaveable { mutableStateOf("") }
    var recipientEmail by rememberSaveable { mutableStateOf(uiState.settings.defaultUserEmail) }
    var preferredEmailApp by rememberSaveable { mutableStateOf("") }
    var emailMenuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.settings.defaultUserEmail) {
        if (recipientEmail.isBlank() && uiState.settings.defaultUserEmail.isNotBlank()) {
            recipientEmail = uiState.settings.defaultUserEmail
        }
    }

    val isUltronActive = uiState.activePersona == ActivePersona.ULTRON && !uiState.silenceState.isSilentMode

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ObsidianBg,
                        UltronDark.copy(alpha = if (isUltronActive) 0.42f else 0.18f),
                        ObsidianBg
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
        ) {
            // Ultron Tactical Banner
            item {
                HudGlassCard(
                    borderColor = if (isUltronActive) UltronEmber else UltronEmber.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val preview = if (LocalInspectionMode.current) {
                            painterResource(R.drawable.img_ultron_avatar)
                        } else null
                        AsyncImage(
                            model = R.drawable.img_ultron_avatar,
                            contentDescription = "Ultron avatar",
                            placeholder = preview,
                            error = preview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ULTRON CONSOLE",
                                style = MaterialTheme.typography.titleLarge,
                                color = UltronEmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isUltronActive) {
                                    "Active · Say \"Stop\" anytime to silence"
                                } else {
                                    "Say \"Hey Jarvis send Ultron\" to deploy"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isUltronActive) {
                            OutlinedButton(
                                onClick = onReturnJarvis,
                                border = BorderStroke(1.dp, CyanCore.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ultron_return_jarvis_button")
                            ) {
                                Text("Return Jarvis", color = CyanCore)
                            }
                            Button(
                                onClick = onStopAll,
                                colors = ButtonDefaults.buttonColors(containerColor = SilentCrimson, contentColor = TextPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ultron_stop_button")
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("STOP")
                            }
                        } else {
                            Button(
                                onClick = onActivateUltron,
                                colors = ButtonDefaults.buttonColors(containerColor = UltronEmber, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ultron_deploy_button")
                            ) {
                                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send Ultron")
                            }
                        }
                    }
                }
            }

            // Specialist Capability Selector
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UltronModeChip("Research", Icons.Filled.Science, selectedType == UltronWorkType.DEEP_RESEARCH) {
                        selectedType = UltronWorkType.DEEP_RESEARCH
                    }
                    UltronModeChip("Data Analysis", Icons.Filled.Analytics, selectedType == UltronWorkType.DATA_ANALYSIS) {
                        selectedType = UltronWorkType.DATA_ANALYSIS
                    }
                    UltronModeChip("Code Lab", Icons.Filled.Code, selectedType == UltronWorkType.CODE_GEN) {
                        selectedType = UltronWorkType.CODE_GEN
                    }
                    UltronModeChip("Email Draft", Icons.Filled.Email, selectedType == UltronWorkType.EMAIL_DRAFT) {
                        selectedType = UltronWorkType.EMAIL_DRAFT
                    }
                    UltronModeChip("Download App", Icons.Filled.Download, selectedType == UltronWorkType.APP_DOWNLOAD) {
                        selectedType = UltronWorkType.APP_DOWNLOAD
                    }
                }
            }

            // Work Composer Card
            item {
                HudGlassCard(borderColor = UltronAmber.copy(alpha = 0.4f)) {
                    val hint = when (selectedType) {
                        UltronWorkType.DEEP_RESEARCH -> "Topic to research deeply (e.g. battery tech trends 2026)…"
                        UltronWorkType.DATA_ANALYSIS -> "Paste CSV, metrics, or numbers to analyze…"
                        UltronWorkType.CODE_GEN -> "Describe code to write or find (e.g. Kotlin coroutine retry helper)…"
                        UltronWorkType.EMAIL_DRAFT -> "Describe the email to write (tone, key points, recipient)…"
                        UltronWorkType.APP_DOWNLOAD -> "App name or package ID to open on Google Play Store…"
                    }

                    Text(
                        text = selectedType.label.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelMedium,
                        color = UltronAmber
                    )
                    Spacer(Modifier.height(8.dp))

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = { Text(hint, color = TextMuted, style = MaterialTheme.typography.bodySmall) },
                        minLines = if (selectedType == UltronWorkType.APP_DOWNLOAD) 1 else 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = UltronEmber,
                            unfocusedBorderColor = HairlineBorder,
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ultron_prompt_field")
                    )

                    Spacer(Modifier.height(10.dp))

                    // Recipient Email & Specific Email App Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = recipientEmail,
                            onValueChange = { recipientEmail = it },
                            label = { Text("Email to", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = UltronAmber,
                                unfocusedBorderColor = HairlineBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ultron_email_field")
                        )
                        TextButton(
                            onClick = { onSaveDefaultEmail(recipientEmail) },
                            modifier = Modifier.testTag("ultron_save_email_button")
                        ) {
                            Text("Save", color = UltronAmber, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Box {
                        OutlinedButton(
                            onClick = { emailMenuExpanded = true },
                            border = BorderStroke(1.dp, HairlineBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ultron_email_app_picker")
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = null, tint = UltronAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Email App: ${preferredEmailApp.ifBlank { "Default Client" }}",
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        DropdownMenu(
                            expanded = emailMenuExpanded,
                            onDismissRequest = { emailMenuExpanded = false },
                            containerColor = SurfaceElevated
                        ) {
                            DropdownMenuItem(
                                text = { Text("System Default", color = TextPrimary) },
                                onClick = {
                                    preferredEmailApp = ""
                                    emailMenuExpanded = false
                                }
                            )
                            uiState.availableEmailApps.forEach { mailApp ->
                                DropdownMenuItem(
                                    text = { Text(mailApp.label, color = TextPrimary) },
                                    onClick = {
                                        preferredEmailApp = mailApp.label
                                        emailMenuExpanded = false
                                    }
                                )
                            }
                            if (uiState.availableEmailApps.isEmpty()) {
                                listOf("Gmail", "Outlook", "Spark").forEach { fallbackName ->
                                    DropdownMenuItem(
                                        text = { Text("$fallbackName (check device)", color = TextSecondary) },
                                        onClick = {
                                            preferredEmailApp = fallbackName
                                            emailMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (promptText.isNotBlank()) {
                                onRunUltronWork(
                                    selectedType,
                                    promptText,
                                    recipientEmail,
                                    preferredEmailApp
                                )
                            }
                        },
                        enabled = !uiState.isUltronBusy && promptText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UltronEmber,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ultron_execute_button")
                    ) {
                        if (uiState.isUltronBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBg
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Ultron Working…")
                        } else {
                            Icon(
                                imageVector = if (selectedType == UltronWorkType.APP_DOWNLOAD) {
                                    Icons.Filled.Download
                                } else {
                                    Icons.Filled.Bolt
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (selectedType == UltronWorkType.APP_DOWNLOAD) {
                                    "Open in Google Play Store"
                                } else {
                                    "Execute ${selectedType.label}"
                                }
                            )
                        }
                    }
                }
            }

            // Transparent Error Card
            item {
                AnimatedVisibility(visible = uiState.lastUltronError != null) {
                    uiState.lastUltronError?.let { err ->
                        HudGlassCard(borderColor = SilentCrimson) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SilentCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissError) {
                                    Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // Compliance & Safety Note
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = UltronAmber, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Emails are approval-gated. App installs use official Google Play Store.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            // Saved Ultron Vault Header
            item {
                Text(
                    text = "ULTRON VAULT (${uiState.ultronArtifacts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (uiState.ultronArtifacts.isEmpty()) {
                item {
                    HudGlassCard {
                        Text(
                            text = "No Ultron outputs saved yet. Run a research brief, data analysis, code generation, or email draft above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            } else {
                items(uiState.ultronArtifacts, key = { it.id }) { artifact ->
                    UltronArtifactCard(
                        artifact = artifact,
                        onCopy = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText(artifact.title, artifact.content))
                        },
                        onEmail = {
                            onEmailArtifact(artifact, recipientEmail, preferredEmailApp)
                        },
                        onOpenUrl = onOpenUrl,
                        onDelete = { onDeleteArtifact(artifact.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun UltronModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) UltronDark else SurfaceHud,
        border = BorderStroke(1.dp, if (selected) UltronEmber else HairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) UltronEmber else TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}

@Composable
private fun UltronArtifactCard(
    artifact: UltronArtifactEntity,
    onCopy: () -> Unit,
    onEmail: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDelete: () -> Unit
) {
    val isCode = artifact.workType == UltronWorkType.CODE_GEN.name
    val timeText = SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()).format(Date(artifact.createdAt))
    val refUrls = artifact.referenceUrlsCsv.lines().map { it.trim() }.filter { it.isNotBlank() }

    HudGlassCard(borderColor = UltronEmber.copy(alpha = 0.4f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${artifact.workType.replace('_', ' ')} · $timeText",
                    style = MaterialTheme.typography.labelSmall,
                    color = UltronAmber
                )
                Text(
                    text = artifact.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete artifact",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Surface(
            color = ObsidianBg,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = artifact.content,
                style = if (isCode) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = TextPrimary,
                modifier = Modifier.padding(12.dp)
            )
        }

        if (refUrls.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                refUrls.forEachIndexed { idx, url ->
                    Surface(
                        onClick = { onOpenUrl(url) },
                        shape = RoundedCornerShape(999.dp),
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                tint = CyanCore,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (isCode) "GitHub Ref ${idx + 1}" else "Source ${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanCore
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopy,
                border = BorderStroke(1.dp, HairlineBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
            }
            Button(
                onClick = onEmail,
                colors = ButtonDefaults.buttonColors(containerColor = UltronEmber, contentColor = ObsidianBg),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Email Draft", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
