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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ConnectedAppEntity
import com.example.platform.InstalledAppItem
import com.example.ui.JarvisUiState
import com.example.ui.components.HudGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanCore
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SilentAmber
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHud
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AppsHubScreen(
    uiState: JarvisUiState,
    onLaunchInstalledApp: (InstalledAppItem) -> Unit,
    onQuickAction: (actionType: String, label: String, payload: String) -> Unit,
    onToggleConnector: (id: String, enabled: Boolean) -> Unit,
    onRefreshApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0 = Installed Apps, 1 = Connected Services
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredApps = remember(uiState.installedApps, searchQuery) {
        if (searchQuery.isBlank()) uiState.installedApps
        else uiState.installedApps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionHeader(
                    title = "Apps & Integrations",
                    subtitle = "Authorized Android launchers & connected service scopes",
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshApps,
                    modifier = Modifier.testTag("refresh_apps_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh installed apps",
                        tint = CyanCore
                    )
                }
            }

            // Segmented Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceHud, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SegmentTab(
                    label = "Device Apps (${uiState.installedApps.size})",
                    icon = Icons.Filled.Apps,
                    selected = selectedSegment == 0,
                    onClick = { selectedSegment = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_device_apps")
                )
                SegmentTab(
                    label = "Connectors (${uiState.connectedApps.count { it.isConnected }}/${uiState.connectedApps.size})",
                    icon = Icons.Filled.Hub,
                    selected = selectedSegment == 1,
                    onClick = { selectedSegment = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_connectors")
                )
            }

            Spacer(Modifier.height(12.dp))

            if (selectedSegment == 0) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search installed apps…", color = TextMuted) },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanCore,
                        unfocusedBorderColor = HairlineBorder,
                        focusedContainerColor = SurfaceHud,
                        unfocusedContainerColor = SurfaceHud,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_apps_field")
                )

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    item {
                        QuickSystemIntentsRow(onQuickAction = onQuickAction)
                        Spacer(Modifier.height(6.dp))
                    }

                    if (filteredApps.isEmpty()) {
                        item {
                            HudGlassCard {
                                Text(
                                    text = "No matching apps visible to Jarvis. Android package visibility restricts apps to standard launcher queries for privacy.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    } else {
                        items(filteredApps, key = { it.packageName }) { app ->
                            InstalledAppRow(
                                app = app,
                                onLaunch = { onLaunchInstalledApp(app) }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    items(uiState.connectedApps, key = { it.id }) { connector ->
                        val available = uiState.connectorAvailability[connector.id] ?: false
                        ConnectorCard(
                            connector = connector,
                            isAvailableOnDevice = available,
                            onToggle = { enabled -> onToggleConnector(connector.id, enabled) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CyanContainer else SurfaceHud,
        border = if (selected) BorderStroke(1.dp, CyanCore.copy(alpha = 0.55f)) else null,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) CyanCore else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary else TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickSystemIntentsRow(
    onQuickAction: (actionType: String, label: String, payload: String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickIntentTile("Camera", modifier = Modifier.weight(1f)) {
            onQuickAction("OPEN_CAMERA", "Open Camera", "")
        }
        QuickIntentTile("Calendar", modifier = Modifier.weight(1f)) {
            onQuickAction("OPEN_CALENDAR", "Open Calendar", "")
        }
        QuickIntentTile("Wi-Fi", modifier = Modifier.weight(1f)) {
            onQuickAction("OPEN_WIFI_SETTINGS", "Open Wi-Fi Settings", "")
        }
    }
}

@Composable
private fun QuickIntentTile(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = CyanCore,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledAppItem,
    onLaunch: () -> Unit
) {
    Surface(
        onClick = onLaunch,
        shape = RoundedCornerShape(14.dp),
        color = SurfaceHud,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_item_${app.packageName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
            TextButton(
                onClick = onLaunch,
                colors = ButtonDefaults.textButtonColors(contentColor = CyanCore)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Launch ${app.label}",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Open", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ConnectorCard(
    connector: ConnectedAppEntity,
    isAvailableOnDevice: Boolean,
    onToggle: (Boolean) -> Unit
) {
    HudGlassCard(
        borderColor = if (connector.isConnected) CyanCore.copy(alpha = 0.45f) else HairlineBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = connector.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    if (connector.requiresApprovalForWrites) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Approval gated",
                            tint = SilentAmber,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${connector.category} · ${connector.grantedScopes}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (connector.isConnected) CyanCore else TextMuted
                )
            }
            Switch(
                checked = connector.isConnected,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ObsidianBg,
                    checkedTrackColor = CyanCore
                ),
                modifier = Modifier.testTag("connector_switch_${connector.id}")
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = connector.description,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isAvailableOnDevice) StatusSuccess else SilentAmber,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (isAvailableOnDevice) {
                    "Android intent handler detected on device"
                } else {
                    "No compatible handler app currently visible"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isAvailableOnDevice) StatusSuccess else SilentAmber
            )
        }
    }
}
