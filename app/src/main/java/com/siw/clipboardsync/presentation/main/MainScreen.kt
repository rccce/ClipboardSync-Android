package com.siw.clipboardsync.presentation.main

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.siw.clipboardsync.data.model.ClipboardItem
import com.siw.clipboardsync.data.model.FileTransferState
import com.siw.clipboardsync.manager.ClipboardSyncManager
import com.siw.clipboardsync.monitor.model.MonitoringMethod
import com.siw.clipboardsync.utils.MimeTypeMapping
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Home: the current clipboard and the history. Connection state sits in the top
 * bar; the switches live in a bottom sheet behind it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onNavigateToSystemStatus: () -> Unit = {},
    viewModel: MainViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showControls by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.checkPermissions() }

    LaunchedEffect(Unit) {
        if (!uiState.hasRequiredPermissions && uiState.missingPermissions.isNotEmpty()) {
            permissionLauncher.launch(uiState.missingPermissions.toTypedArray())
        }
    }
    LaunchedEffect(uiState.syncStatus) { viewModel.refreshServiceStatus() }
    LaunchedEffect(uiState.fileTransferState) {
        when (val state = uiState.fileTransferState) {
            is FileTransferState.Success -> {
                snackbarHostState.showSnackbar(str(R.string.downloaded, state.fileName))
                viewModel.clearFileTransferState()
            }
            is FileTransferState.Error -> {
                snackbarHostState.showSnackbar(str(R.string.download_failed, state.error), duration = SnackbarDuration.Long)
                viewModel.clearFileTransferState()
            }
            else -> Unit
        }
    }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it, duration = SnackbarDuration.Long)
            viewModel.clearError()
        }
    }

    fun copy(text: String) {
        viewModel.copyToClipboard(text)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(str(R.string.copied))
        }
    }

    Scaffold(
        // The activity's Scaffold already applies the system bar insets
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Column(Modifier.clickable { showControls = true }) {
                        Text(str(R.string.clipboard), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = monitoringSummary(uiState.currentMonitoringMethod),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    ConnectionChip(uiState, onClick = { showControls = true })
                    IconButton(onClick = onNavigateToSystemStatus) {
                        Icon(Icons.Default.Settings, contentDescription = str(R.string.system_status_and_settings))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!uiState.hasRequiredPermissions) {
                item {
                    ActionBanner(str(R.string.permission_is_needed_to_sync), str(R.string.grant)) {
                        permissionLauncher.launch(uiState.missingPermissions.toTypedArray())
                    }
                }
            }
            uiState.lastIncomingUpdate?.let { incoming ->
                item {
                    IncomingBanner(
                        item = incoming,
                        onApply = viewModel::applyIncomingUpdate,
                        onDismiss = viewModel::dismissIncomingUpdate
                    )
                }
            }
            item {
                CurrentClipboardCard(
                    content = uiState.currentClipboard,
                    onRefresh = { viewModel.refreshClipboardHistory() }
                )
            }
            item {
                Text(
                    str(R.string.history),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp, start = 4.dp)
                )
            }
            if (uiState.isLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (uiState.clipboardHistory.isEmpty()) {
                item {
                    Text(
                        str(R.string.nothing_yet_copy_something_on),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp)
                    )
                }
            } else {
                items(uiState.clipboardHistory) { item ->
                    HistoryRow(
                        item = item,
                        transfer = uiState.fileTransferState,
                        exceedsLimits = viewModel.isFileExceedsLimits(item),
                        onCopy = { copy(item.content) },
                        onDownload = { viewModel.downloadFile(item) },
                        onDelete = { viewModel.deleteClipboardItem(item.id) }
                    )
                }
            }
        }
    }

    if (showControls) {
        ModalBottomSheet(onDismissRequest = { showControls = false }) {
            SyncControls(
                state = uiState,
                onToggleSync = viewModel::toggleWebSocketConnection,
                onToggleAutoApply = viewModel::toggleAutoUpdateClipboard,
                onStartMonitoring = viewModel::startAdvancedMonitoring,
                onOpenStatus = {
                    showControls = false
                    onNavigateToSystemStatus()
                }
            )
        }
    }
}

private fun monitoringSummary(method: MonitoringMethod?): String = str(
    when (method) {
        MonitoringMethod.XPOSED_HOOKS -> R.string.mode_xposed_short
        MonitoringMethod.SHIZUKU -> R.string.mode_shizuku_short
        MonitoringMethod.FOREGROUND_SYNC -> R.string.mode_foreground_short
        null -> R.string.mode_off_short
    }
)

@Composable
private fun ConnectionChip(state: MainUiState, onClick: () -> Unit) {
    val (label, color) = when {
        !state.hasRequiredPermissions -> str(R.string.no_access) to MaterialTheme.colorScheme.error
        state.syncStatus == ClipboardSyncManager.SyncStatus.CONNECTED -> str(R.string.connected) to Color(0xFF2E9E5B)
        state.syncStatus == ClipboardSyncManager.SyncStatus.CONNECTING -> str(R.string.connecting_2) to Color(0xFFE08A00)
        else -> str(R.string.offline) to MaterialTheme.colorScheme.outline
    }
    AssistChip(
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) }
    )
}

@Composable
private fun SyncControls(
    state: MainUiState,
    onToggleSync: () -> Unit,
    onToggleAutoApply: () -> Unit,
    onStartMonitoring: () -> Unit,
    onOpenStatus: () -> Unit
) {
    val connected = state.syncStatus == ClipboardSyncManager.SyncStatus.CONNECTED ||
        state.syncStatus == ClipboardSyncManager.SyncStatus.CONNECTING
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        SwitchRow(str(R.string.clipboard_sync), str(R.string.sync_with_your_other_devices), connected, state.hasRequiredPermissions, onToggleSync)
        SwitchRow(str(R.string.apply_incoming_content), str(R.string.put_it_on_the_clipboard), state.autoUpdateClipboard, true, onToggleAutoApply)
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        val method = when (state.currentMonitoringMethod) {
            MonitoringMethod.XPOSED_HOOKS -> str(R.string.xposed_background_sync_2)
            MonitoringMethod.SHIZUKU -> str(R.string.shizuku_background_sync_2)
            MonitoringMethod.FOREGROUND_SYNC -> str(R.string.foreground_syncs_when_opened)
            null -> str(R.string.off_tap_to_start)
        }
        ListItem(
            headlineContent = { Text(str(R.string.monitoring_method)) },
            supportingContent = { Text(method) },
            modifier = Modifier.clickable {
                if (!state.isAdvancedMonitoring && state.hasRequiredPermissions) onStartMonitoring() else onOpenStatus()
            }
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = { onToggle() }, enabled = enabled) },
        modifier = Modifier.clickable(enabled = enabled, onClick = onToggle)
    )
}

@Composable
private fun CurrentClipboardCard(content: String?, onRefresh: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(str(R.string.current_clipboard), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = str(R.string.refresh)) }
            }
            Text(
                text = content?.take(300)?.takeIf { it.isNotBlank() } ?: str(R.string.empty),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 12.dp)
            )
        }
    }
}

@Composable
private fun HistoryRow(
    item: ClipboardItem,
    transfer: FileTransferState,
    exceedsLimits: Boolean,
    onCopy: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val isFile = item.isFile() || item.isImage()
    val downloading = (transfer as? FileTransferState.Downloading)?.takeIf { it.fileName == item.fileName }
    var menuOpen by remember { mutableStateOf(false) }
    // Tapping the row does the main thing: copy text, download a file
    val primaryAction = if (isFile) onDownload else onCopy

    Card(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .clickable(onClickLabel = if (isFile) str(R.string.download) else str(R.string.copy), onClick = primaryAction)
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFile) {
                val mime = item.mimeType ?: MimeTypeMapping.getMimeTypeFromFileName(item.fileName ?: "")
                Icon(
                    painter = painterResource(MimeTypeMapping.getIconForMimeType(mime)),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isFile) item.fileName ?: item.content else item.content.take(200),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val details = listOfNotNull(
                    relativeTime(item.createdAt),
                    item.getDisplayDeviceName(),
                    if (isFile) formatFileSize(item.fileSize ?: 0L) else null,
                    if (exceedsLimits) str(R.string.over_the_limit) else null
                ).joinToString(" · ")
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (exceedsLimits) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (downloading != null) {
                    LinearProgressIndicator(
                        progress = { downloading.progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = str(R.string.more_actions))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (isFile) {
                        DropdownMenuItem(text = { Text(str(R.string.download)) }, onClick = { menuOpen = false; onDownload() })
                    }
                    DropdownMenuItem(text = { Text(str(R.string.copy)) }, onClick = { menuOpen = false; onCopy() })
                    DropdownMenuItem(
                        text = { Text(str(R.string.delete), color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionBanner(message: String, action: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun IncomingBanner(item: ClipboardItem, onApply: () -> Unit, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(str(R.string.from, item.getDisplayDeviceName()), style = MaterialTheme.typography.labelLarge)
            Text(item.content.take(100), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(str(R.string.ignore)) }
                TextButton(onClick = onApply) { Text(str(R.string.apply)) }
            }
        }
    }
}

private fun formatFileSize(size: Long): String = when {
    size < 1024 -> "$size B"
    size < 1024 * 1024 -> "${size / 1024} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", size / (1024.0 * 1024.0))
}

/** Server timestamps look like 2026-12-29T19:31:02.123456+08:00. */
private fun relativeTime(value: String): String = try {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
    val time = format.parse(value.replace(Regex("\\.\\d+"), ""))!!.time
    DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
} catch (e: Exception) {
    value.take(16).replace('T', ' ')
}
