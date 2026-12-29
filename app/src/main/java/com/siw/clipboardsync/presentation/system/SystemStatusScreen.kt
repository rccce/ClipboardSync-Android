package com.siw.clipboardsync.presentation.system

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.siw.clipboardsync.data.model.*
import com.siw.clipboardsync.manager.ClipboardSyncManager
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemStatusScreen(
    onNavigateBack: () -> Unit,
    viewModel: SystemStatusViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    
    LaunchedEffect(Unit) {
        viewModel.refreshSystemStatus()
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(str(R.string.system_status)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = str(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshSystemStatus() }) {
                        Icon(Icons.Default.Refresh, contentDescription = str(R.string.refresh))
                    }
                }
            )
        }
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                uiState.systemStatus?.let { status ->
                    // Root Status Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.root_access),
                            icon = Icons.Default.Lock,
                            status = status.rootStatus.statusText,
                            statusColor = status.rootStatus.statusColor,
                            details = buildList {
                                add(str(R.string.root_method) to status.rootStatus.rootMethod.name)
                                add(str(R.string.root_accessible) to if (status.rootStatus.isRootAccessible) str(R.string.yes) else str(R.string.no))
                                add(str(R.string.system_hooks) to if (status.rootStatus.hasSystemHooks) str(R.string.available) else str(R.string.not_available))
                                add(str(R.string.xposed_framework) to if (status.rootStatus.hasXposedFramework) str(R.string.available) else str(R.string.not_available))
                                add(str(R.string.native_access) to if (status.rootStatus.hasNativeAccess) str(R.string.available) else str(R.string.not_available))
                                status.rootStatus.suBinaryPath?.let { path ->
                                    add(str(R.string.su_binary_path) to path)
                                }
                            }
                        )
                    }
                    
                    // Monitoring Status Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.clipboard_monitoring),
                            icon = Icons.Default.Settings,
                            status = status.monitoringStatus.statusText,
                            statusColor = status.monitoringStatus.statusColor,
                            details = buildList {
                                add(str(R.string.monitoring) to if (status.monitoringStatus.isMonitoring) str(R.string.yes) else str(R.string.no))
                                status.monitoringStatus.currentMethod?.let { method ->
                                    add(str(R.string.active_method) to method.name.replace("_", " "))
                                }
                                add(str(R.string.available_methods) to "${status.monitoringStatus.availableMethods.size}")
                            },
                            actions = if (!status.monitoringStatus.isMonitoring) {
                                listOf(str(R.string.start_monitoring) to { viewModel.startMonitoring() })
                            } else {
                                listOf(str(R.string.stop_monitoring) to { viewModel.stopMonitoring() })
                            }
                        )
                    }
                    
                    // Connection Status Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.server_connection),
                            icon = Icons.Default.Info,
                            status = status.connectionStatus.statusText,
                            statusColor = status.connectionStatus.statusColor,
                            details = buildList {
                                add(str(R.string.service_running) to if (status.connectionStatus.isServiceRunning) str(R.string.yes) else str(R.string.no))
                                add(str(R.string.sync_status) to str(when (status.connectionStatus.syncStatus.name) { "CONNECTED" -> R.string.sync_status_connected; "CONNECTING" -> R.string.sync_status_connecting; "SYNCING" -> R.string.sync_status_syncing; "ERROR" -> R.string.sync_status_error; else -> R.string.sync_status_disconnected }))
                                status.connectionStatus.lastSyncTime?.let { time ->
                                    val formatter = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.MEDIUM)
                                    add(str(R.string.last_sync) to formatter.format(Date(time)))
                                }
                                status.connectionStatus.connectionLatency?.let { latency ->
                                    add(str(R.string.latency) to "${latency}ms")
                                }
                            },
                            actions = when (status.connectionStatus.syncStatus) {
                                ClipboardSyncManager.SyncStatus.DISCONNECTED -> {
                                    listOf(str(R.string.connect) to { viewModel.connectWebSocket() })
                                }
                                ClipboardSyncManager.SyncStatus.CONNECTED -> {
                                    listOf(str(R.string.disconnect) to { viewModel.disconnectWebSocket() })
                                }
                                else -> emptyList()
                            }
                        )
                    }
                    
                    // Battery Optimization Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.battery_optimization),
                            icon = Icons.Default.Info,
                            status = status.batteryOptimizationStatus.statusText,
                            statusColor = status.batteryOptimizationStatus.statusColor,
                            details = buildList {
                                add(str(R.string.ignoring_battery_optimizations) to if (status.batteryOptimizationStatus.isIgnoringBatteryOptimizations) str(R.string.yes) else str(R.string.no))
                                add(str(R.string.power_save_mode) to str(when (status.batteryOptimizationStatus.powerSaveMode.name) { "POWER_SAVE" -> R.string.power_save; "ULTRA_POWER_SAVE" -> R.string.power_ultra; else -> R.string.power_normal }))
                                add(str(R.string.can_request_exemption) to if (status.batteryOptimizationStatus.canRequestIgnoreBatteryOptimizations) str(R.string.yes) else str(R.string.no))
                            },
                            actions = if (!status.batteryOptimizationStatus.isIgnoringBatteryOptimizations && 
                                         status.batteryOptimizationStatus.canRequestIgnoreBatteryOptimizations) {
                                listOf(str(R.string.request_exemption) to { viewModel.requestBatteryOptimization() })
                            } else emptyList()
                        )
                    }
                    
                    // Permissions Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.app_permissions),
                            icon = Icons.Default.Lock,
                            status = status.permissionStatus.statusText,
                            statusColor = status.permissionStatus.statusColor,
                            details = buildList {
                                add(str(R.string.required_permissions) to if (status.permissionStatus.hasRequiredPermissions) str(R.string.granted) else str(R.string.missing))
                                add(str(R.string.accessibility_service) to if (status.permissionStatus.hasAccessibilityPermission) str(R.string.enabled) else str(R.string.disabled))
                                add(str(R.string.notification_permission) to if (status.permissionStatus.hasNotificationPermission) str(R.string.granted) else str(R.string.not_granted))
                                add(str(R.string.boot_permission) to if (status.permissionStatus.hasBootPermission) str(R.string.granted) else str(R.string.not_granted))
                                if (status.permissionStatus.missingPermissions.isNotEmpty()) {
                                    add(str(R.string.missing_permissions) to status.permissionStatus.missingPermissions.joinToString(", "))
                                }
                            },
                            actions = if (!status.permissionStatus.hasAccessibilityPermission) {
                                listOf(str(R.string.open_accessibility_settings) to { viewModel.openAccessibilitySettings() })
                            } else emptyList()
                        )
                    }
                    
                    // Shizuku Status Card
                    item {
                        val shizukuStatus = status.permissionStatus.shizukuStatus
                        SystemStatusCard(
                            title = str(R.string.shizuku_advanced_clipboard),
                            icon = Icons.Default.Build,
                            status = shizukuStatus.statusText,
                            statusColor = shizukuStatus.statusColor,
                            details = buildList {
                                add(str(R.string.installed) to if (shizukuStatus.isInstalled) str(R.string.yes) else str(R.string.no))
                                add(str(R.string.running) to if (shizukuStatus.isRunning) str(R.string.yes) else str(R.string.no))
                                add(str(R.string.permission) to if (shizukuStatus.hasPermission) str(R.string.granted) else str(R.string.not_granted))
                                if (shizukuStatus.version > 0) {
                                    add(str(R.string.version) to "v${shizukuStatus.version}")
                                }
                            },
                            actions = buildList {
                                if (!shizukuStatus.isInstalled) {
                                    add(str(R.string.install_shizuku) to { viewModel.openShizukuApp() })
                                } else if (!shizukuStatus.isRunning) {
                                    add(str(R.string.open_shizuku) to { viewModel.openShizukuApp() })
                                } else if (!shizukuStatus.hasPermission) {
                                    add(str(R.string.grant_permission) to { viewModel.requestShizukuPermission() })
                                }
                            }
                        )
                    }
                    
                    // Device Info Card
                    item {
                        SystemStatusCard(
                            title = str(R.string.device_information),
                            icon = Icons.Default.Phone,
                            status = "${status.deviceInfo.manufacturer} ${status.deviceInfo.deviceModel}",
                            statusColor = SystemStatusColor.NEUTRAL,
                            details = buildList {
                                add(str(R.string.android_version) to "${status.deviceInfo.androidVersion} (API ${status.deviceInfo.apiLevel})")
                                add(str(R.string.manufacturer) to status.deviceInfo.manufacturer)
                                add(str(R.string.model) to status.deviceInfo.deviceModel)
                                add(str(R.string.build_type) to status.deviceInfo.buildType)
                                status.deviceInfo.kernelVersion?.let { kernel ->
                                    add(str(R.string.kernel_version) to kernel)
                                }
                                if (status.deviceInfo.totalMemory > 0) {
                                    val totalMemoryMB = status.deviceInfo.totalMemory / (1024 * 1024)
                                    val availableMemoryMB = status.deviceInfo.availableMemory / (1024 * 1024)
                                    val usedMemoryMB = totalMemoryMB - availableMemoryMB
                                    add(str(R.string.memory_usage) to "${usedMemoryMB}MB / ${totalMemoryMB}MB (${status.deviceInfo.memoryUsagePercentage.toInt()}%)")
                                }
                            }
                        )
                    }
                }
                
                // Error message
                uiState.errorMessage?.let { error ->
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.clearError() }) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = str(R.string.dismiss),
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemStatusCard(
    title: String,
    icon: ImageVector,
    status: String,
    statusColor: SystemStatusColor,
    details: List<Pair<String, String>>,
    actions: List<Pair<String, () -> Unit>> = emptyList()
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = when (statusColor) {
                SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                SystemStatusColor.WARNING -> MaterialTheme.colorScheme.secondaryContainer
                SystemStatusColor.ERROR -> MaterialTheme.colorScheme.errorContainer
                SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when (statusColor) {
                        SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                        SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                        SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                        SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = when (statusColor) {
                            SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                            SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                            SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                            SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when (statusColor) {
                            SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                            SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                            SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                            SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                
                // Status indicator
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(
                            color = when (statusColor) {
                                SystemStatusColor.SUCCESS -> Color.Green
                                SystemStatusColor.WARNING -> Color(0xFFFF9800) // Orange
                                SystemStatusColor.ERROR -> Color.Red
                                SystemStatusColor.NEUTRAL -> Color.Gray
                            },
                            shape = CircleShape
                        )
                )
            }
            
            // Details
            if (details.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                details.forEach { (key, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (statusColor) {
                                SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = when (statusColor) {
                                SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                                SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                                SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                                SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
            
            // Actions
            if (actions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    actions.forEach { (actionText, action) ->
                        TextButton(onClick = action) {
                            Text(
                                text = actionText,
                                color = when (statusColor) {
                                    SystemStatusColor.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                                    SystemStatusColor.WARNING -> MaterialTheme.colorScheme.onSecondaryContainer
                                    SystemStatusColor.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                                    SystemStatusColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (actions.indexOf(actionText to action) < actions.size - 1) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }
        }
    }
}