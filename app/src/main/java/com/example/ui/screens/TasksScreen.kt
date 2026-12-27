package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.JarvisTaskEntity
import com.example.data.StepStatus
import com.example.data.TaskStatus
import com.example.data.TaskStepEntity
import com.example.ui.JarvisUiState
import com.example.ui.components.HudGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryStatChip
import com.example.ui.theme.CyanCore
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.SilentCrimson
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHud
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TasksScreen(
    uiState: JarvisUiState,
    onCreateTask: (title: String, actionType: String, payload: String, isSensitive: Boolean) -> Unit,
    onCancelTask: (Long) -> Unit,
    onApprovePending: () -> Unit,
    onDenyPending: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showComposer by remember { mutableStateOf(false) }

    val completedCount = uiState.tasks.count { it.status == TaskStatus.COMPLETED.name }
    val activeCount = uiState.tasks.count {
        it.status == TaskStatus.PENDING.name ||
            it.status == TaskStatus.RUNNING.name ||
            it.status == TaskStatus.AWAITING_APPROVAL.name
    }
    val cancelledCount = uiState.tasks.count { it.status == TaskStatus.CANCELLED.name }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            SectionHeader(
                title = "Task Engine",
                subtitle = "Permission-gated multi-step execution · Auto-aborted on \"Stop\"",
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip("ACTIVE", activeCount.toString(), CyanCore, Modifier.weight(1f))
                TelemetryStatChip("DONE", completedCount.toString(), StatusSuccess, Modifier.weight(1f))
                TelemetryStatChip("CANCELLED", cancelledCount.toString(), SilentCrimson, Modifier.weight(1f))
            }

            Spacer(Modifier.height(12.dp))

            if (showComposer) {
                ManualTaskComposer(
                    onDismiss = { showComposer = false },
                    onCreate = { title, type, payload, sensitive ->
                        showComposer = false
                        onCreateTask(title, type, payload, sensitive)
                    }
                )
                Spacer(Modifier.height(12.dp))
            }

            if (uiState.tasks.isEmpty() && !showComposer) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddTask,
                            contentDescription = null,
                            tint = CyanCore.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "No tasks queued",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Ask Jarvis to run a multi-step action or tap + to create a permission-gated task.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(uiState.tasks, key = { it.id }) { task ->
                        val steps = uiState.taskSteps.filter { it.taskId == task.id }
                        TaskCard(
                            task = task,
                            steps = steps,
                            isCurrentApprovalPrompt = uiState.pendingPermissionPrompt?.taskId == task.id,
                            onCancel = { onCancelTask(task.id) },
                            onApprove = onApprovePending,
                            onDeny = onDenyPending
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showComposer = !showComposer },
            containerColor = CyanCore,
            contentColor = ObsidianBg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_task_fab")
        ) {
            Icon(Icons.Filled.AddTask, contentDescription = "Create task")
        }
    }
}

@Composable
private fun ManualTaskComposer(
    onDismiss: () -> Unit,
    onCreate: (title: String, actionType: String, payload: String, isSensitive: Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var payload by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("SET_ALARM") }
    var isSensitive by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val types = listOf(
        "SET_ALARM",
        "OPEN_CAMERA",
        "OPEN_CALENDAR",
        "OPEN_MAPS",
        "OPEN_BROWSER",
        "DIAL_PHONE",
        "SEND_SMS",
        "OPEN_WIFI_SETTINGS"
    )

    HudGlassCard(borderColor = CyanCore.copy(alpha = 0.55f)) {
        Text("New Task", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Task title") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanCore,
                unfocusedBorderColor = HairlineBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Box {
            OutlinedButton(
                onClick = { menuExpanded = true },
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Action: $selectedType", color = CyanCore)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = SurfaceElevated
            ) {
                types.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option, color = TextPrimary) },
                        onClick = {
                            selectedType = option
                            isSensitive = option in setOf("DIAL_PHONE", "SEND_SMS", "OPEN_WIFI_SETTINGS")
                            menuExpanded = false
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = payload,
            onValueChange = { payload = it },
            label = { Text("Payload (e.g. 07:30|Standup or search query)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanCore,
                unfocusedBorderColor = HairlineBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            Checkbox(
                checked = isSensitive,
                onCheckedChange = { isSensitive = it },
                colors = CheckboxDefaults.colors(checkedColor = SilentAmber)
            )
            Text(
                text = "Require explicit approval before running",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel", color = TextSecondary)
            }
            Button(
                onClick = {
                    if (title.isNotBlank()) onCreate(title, selectedType, payload, isSensitive)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CyanCore, contentColor = ObsidianBg),
                modifier = Modifier.weight(1f)
            ) {
                Text("Run Task")
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: JarvisTaskEntity,
    steps: List<TaskStepEntity>,
    isCurrentApprovalPrompt: Boolean,
    onCancel: () -> Unit,
    onApprove: () -> Unit,
    onDeny: () -> Unit
) {
    val status = runCatching { TaskStatus.valueOf(task.status) }.getOrDefault(TaskStatus.PENDING)
    val accent = when (status) {
        TaskStatus.COMPLETED -> StatusSuccess
        TaskStatus.AWAITING_APPROVAL -> SilentAmber
        TaskStatus.FAILED, TaskStatus.CANCELLED -> SilentCrimson
        TaskStatus.RUNNING, TaskStatus.PENDING -> CyanCore
    }

    HudGlassCard(borderColor = accent.copy(alpha = 0.5f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = task.sourceCommand,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
            ) {
                Text(
                    text = status.name.replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (task.summary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = task.summary,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        if (steps.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEach { step ->
                    val sStatus = runCatching { StepStatus.valueOf(step.status) }.getOrDefault(StepStatus.PENDING)
                    val sColor = when (sStatus) {
                        StepStatus.COMPLETED -> StatusSuccess
                        StepStatus.AWAITING_APPROVAL -> SilentAmber
                        StepStatus.FAILED, StepStatus.CANCELLED -> SilentCrimson
                        else -> CyanCore
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when (sStatus) {
                                StepStatus.COMPLETED -> Icons.Filled.CheckCircle
                                StepStatus.AWAITING_APPROVAL -> Icons.Filled.Security
                                StepStatus.FAILED -> Icons.Filled.ErrorOutline
                                StepStatus.CANCELLED -> Icons.Filled.Cancel
                                else -> Icons.Filled.HourglassTop
                            },
                            contentDescription = null,
                            tint = sColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                            if (step.resultNote.isNotBlank()) {
                                Text(
                                    text = step.resultNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isCurrentApprovalPrompt) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDeny,
                    border = BorderStroke(1.dp, SilentCrimson),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Deny", color = SilentCrimson)
                }
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanCore, contentColor = ObsidianBg),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Approve")
                }
            }
        } else if (status == TaskStatus.PENDING || status == TaskStatus.RUNNING) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, SilentCrimson.copy(alpha = 0.6f))
            ) {
                Text("Abort Task", color = SilentCrimson, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
