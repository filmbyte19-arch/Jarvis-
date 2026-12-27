package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ActivePersona
import com.example.ui.components.MasterSilenceHeader
import com.example.ui.components.PermissionApprovalDialog
import com.example.ui.screens.AppsHubScreen
import com.example.ui.screens.ChatHistoryScreen
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.UltronScreen
import com.example.ui.theme.CyanCore
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHud
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UltronEmber

enum class JarvisRoute {
    ORB,
    ULTRON,
    CHAT,
    APPS,
    TASKS,
    PRIVACY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisApp(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentRoute by rememberSaveable { mutableStateOf(JarvisRoute.ORB) }
    var showCommandSheet by rememberSaveable { mutableStateOf(false) }
    var sheetCommandText by rememberSaveable { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicPermissionResult(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    val requestBackgroundServiceToggle: (Boolean) -> Unit = { enable ->
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasNotif = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasNotif) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        viewModel.setBackgroundServiceEnabled(enable)
    }

    LaunchedEffect(Unit) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            viewModel.startMonitoringIfPermitted()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.ensureListeningOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        // Keep the pure black orb screen completely uncluttered during voice-only mode
        if (currentRoute != JarvisRoute.ORB || showCommandSheet) {
            snackbarHostState.showSnackbar(msg)
        }
        viewModel.consumeSnackbar()
    }

    BackHandler(enabled = showCommandSheet || currentRoute != JarvisRoute.ORB) {
        if (showCommandSheet) {
            showCommandSheet = false
        } else {
            currentRoute = JarvisRoute.ORB
        }
    }

    if (currentRoute == JarvisRoute.ORB) {
        // Pure full-bleed black layout with ONLY the revolving blue (Jarvis) / red (Ultron) sphere
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            CoreScreen(
                uiState = uiState,
                onTalkClick = { viewModel.activateTalkMode("Tap on sphere") },
                onStopClick = { viewModel.triggerMasterStop("Double-tap on sphere") },
                onSendUltron = { viewModel.activateUltron("Long-press on sphere") },
                onReturnJarvis = viewModel::returnToJarvis,
                onOpenCommandSheet = { showCommandSheet = true }
            )
        }
    } else {
        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                MasterSilenceHeader(
                    voiceMode = uiState.voiceMode,
                    isSilentMode = uiState.silenceState.isSilentMode,
                    activePersona = uiState.activePersona,
                    onStopClick = { viewModel.triggerMasterStop("Header Master Stop") },
                    onTalkClick = { viewModel.activateTalkMode("Header Talk Button") },
                    onOpenChatClick = { currentRoute = JarvisRoute.CHAT }
                )

                when (currentRoute) {
                    JarvisRoute.ULTRON -> UltronScreen(
                        uiState = uiState,
                        onActivateUltron = { viewModel.activateUltron("Ultron Console Deploy") },
                        onReturnJarvis = {
                            viewModel.returnToJarvis()
                            currentRoute = JarvisRoute.ORB
                        },
                        onStopAll = { viewModel.triggerMasterStop("Ultron Master Stop") },
                        onRunUltronWork = viewModel::runUltronWork,
                        onEmailArtifact = viewModel::emailUltronArtifact,
                        onOpenUrl = viewModel::openReferenceUrl,
                        onDeleteArtifact = viewModel::deleteUltronArtifact,
                        onSaveDefaultEmail = viewModel::saveDefaultUserEmail,
                        onDismissError = viewModel::dismissUltronError,
                        modifier = Modifier.weight(1f)
                    )

                    JarvisRoute.CHAT -> ChatHistoryScreen(
                        uiState = uiState,
                        onRequestClearHistory = viewModel::requestClearHistory,
                        modifier = Modifier.weight(1f)
                    )

                    JarvisRoute.APPS -> AppsHubScreen(
                        uiState = uiState,
                        onLaunchInstalledApp = viewModel::launchInstalledApp,
                        onQuickAction = viewModel::runQuickDeviceAction,
                        onToggleConnector = viewModel::toggleConnector,
                        onRefreshApps = viewModel::refreshInstalledApps,
                        modifier = Modifier.weight(1f)
                    )

                    JarvisRoute.TASKS -> TasksScreen(
                        uiState = uiState,
                        onCreateTask = viewModel::createManualTask,
                        onCancelTask = viewModel::cancelTask,
                        onApprovePending = viewModel::approvePendingPermission,
                        onDenyPending = viewModel::denyPendingPermission,
                        modifier = Modifier.weight(1f)
                    )

                    JarvisRoute.PRIVACY -> PrivacySettingsScreen(
                        uiState = uiState,
                        onForceStop = { viewModel.triggerMasterStop("Privacy Master Stop") },
                        onTestUnsolicitedBlock = viewModel::simulateUnsolicitedNotificationTest,
                        onToggleWakeWord = viewModel::setWakeWordEnabled,
                        onToggleBackgroundService = requestBackgroundServiceToggle,
                        onToggleOfflineOnly = viewModel::setOfflineOnlySpeech,
                        onToggleBatterySaver = viewModel::setBatterySaverMode,
                        onSpeechRateChange = viewModel::setSpeechRate,
                        onSpeechPitchChange = viewModel::setSpeechPitch,
                        onRequestWipeAll = viewModel::requestWipeAllData,
                        modifier = Modifier.weight(1f)
                    )

                    JarvisRoute.ORB -> Unit
                }

                // Minimal back-to-sphere bar on secondary screens
                Surface(
                    onClick = { currentRoute = JarvisRoute.ORB },
                    color = Color.Black,
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 8.dp)
                        .navigationBarsPadding()
                        .testTag("back_to_sphere_button")
                ) {
                    Text(
                        text = "Back to Sphere",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (uiState.activePersona == ActivePersona.ULTRON) UltronEmber else CyanCore,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }

    // Hidden Command & Workspace Drawer (revealed only when user swipes up from black orb)
    if (showCommandSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val accent = if (uiState.activePersona == ActivePersona.ULTRON) UltronEmber else CyanCore

        ModalBottomSheet(
            onDismissRequest = { showCommandSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceHud,
            scrimColor = Color.Black.copy(alpha = 0.65f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (uiState.activePersona == ActivePersona.ULTRON) "ULTRON ACTIVE" else "JARVIS COMMANDS",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent
                )

                OutlinedTextField(
                    value = sheetCommandText,
                    onValueChange = { sheetCommandText = it },
                    placeholder = { Text("Command, \"Hey Jarvis send Ultron\", or \"Stop\"…", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = Color.Black,
                        unfocusedContainerColor = Color.Black
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (sheetCommandText.isNotBlank()) {
                                val cmd = sheetCommandText
                                sheetCommandText = ""
                                showCommandSheet = false
                                viewModel.submitCommand(cmd, fromVoice = false)
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (sheetCommandText.isNotBlank()) {
                                    val cmd = sheetCommandText
                                    sheetCommandText = ""
                                    showCommandSheet = false
                                    viewModel.submitCommand(cmd, fromVoice = false)
                                }
                            },
                            modifier = Modifier.testTag("sheet_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = accent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sheet_command_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            showCommandSheet = false
                            viewModel.activateTalkMode("Sheet Wake")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanCore, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Jarvis")
                    }
                    Button(
                        onClick = {
                            showCommandSheet = false
                            viewModel.activateUltron("Sheet Deploy")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = UltronEmber, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ultron")
                    }
                    Button(
                        onClick = {
                            showCommandSheet = false
                            viewModel.triggerMasterStop("Sheet Master Stop")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SilentCrimson, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                }

                // Workspace navigation tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetNavTile("Ultron", Icons.Filled.Bolt, UltronEmber, Modifier.weight(1f)) {
                        showCommandSheet = false
                        currentRoute = JarvisRoute.ULTRON
                    }
                    SheetNavTile("Chat", Icons.AutoMirrored.Filled.Chat, CyanCore, Modifier.weight(1f)) {
                        showCommandSheet = false
                        currentRoute = JarvisRoute.CHAT
                    }
                    SheetNavTile("Apps", Icons.Filled.Apps, CyanCore, Modifier.weight(1f)) {
                        showCommandSheet = false
                        currentRoute = JarvisRoute.APPS
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetNavTile("Tasks", Icons.Filled.Checklist, CyanCore, Modifier.weight(1f)) {
                        showCommandSheet = false
                        currentRoute = JarvisRoute.TASKS
                    }
                    SheetNavTile("Privacy", Icons.Filled.Shield, SilentCrimson, Modifier.weight(1f)) {
                        showCommandSheet = false
                        currentRoute = JarvisRoute.PRIVACY
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }

    uiState.pendingPermissionPrompt?.let { prompt ->
        PermissionApprovalDialog(
            prompt = prompt,
            onApprove = viewModel::approvePendingPermission,
            onDeny = viewModel::denyPendingPermission
        )
    }

    if (uiState.showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearHistory,
            containerColor = SurfaceElevated,
            title = { Text("Clear conversation history?", color = TextPrimary) },
            text = { Text("All local messages stored on this device will be permanently removed.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmClearHistory,
                    colors = ButtonDefaults.buttonColors(containerColor = SilentCrimson, contentColor = TextPrimary)
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = viewModel::dismissClearHistory) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (uiState.showWipeAllDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissWipeAllData,
            containerColor = SurfaceElevated,
            title = { Text("Wipe all local Jarvis data?", color = TextPrimary) },
            text = {
                Text(
                    "Deletes conversation history, tasks, Ultron vault items, and privacy logs, and locks Silent Mode.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmWipeAllData,
                    colors = ButtonDefaults.buttonColors(containerColor = SilentCrimson, contentColor = TextPrimary)
                ) {
                    Text("Wipe & Silence")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = viewModel::dismissWipeAllData) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SheetNavTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Black,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        }
    }
}
