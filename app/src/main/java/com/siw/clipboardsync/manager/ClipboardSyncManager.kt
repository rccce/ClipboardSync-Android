package com.siw.clipboardsync.manager

import android.content.Context
import android.util.Log
import com.siw.clipboardsync.data.model.ClipboardItem
import com.siw.clipboardsync.data.repository.AuthRepository
import com.siw.clipboardsync.data.repository.ClipboardRepository
import com.siw.clipboardsync.monitor.ClipboardListener
import com.siw.clipboardsync.monitor.ClipboardMonitorManager
import com.siw.clipboardsync.monitor.model.ClipboardContent
import com.siw.clipboardsync.monitor.model.ClipboardError
import com.siw.clipboardsync.monitor.model.MonitoringMethod
import com.siw.clipboardsync.utils.ClipboardUtils
import com.siw.clipboardsync.utils.DeviceUtils
import com.siw.clipboardsync.websocket.WebSocketClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClipboardSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val webSocketClient: WebSocketClient,
    private val clipboardRepository: ClipboardRepository,
    private val authRepository: AuthRepository,
    private val clipboardMonitorManager: ClipboardMonitorManager,
    private val migrationManager: com.siw.clipboardsync.monitor.migration.MonitoringMigrationManager,
    private val fileSyncManager: FileSyncManager,
    private val systemConfigManager: SystemConfigManager,
    private val deviceRepository: com.siw.clipboardsync.data.repository.DeviceRepository
) : ClipboardListener {
    
    companion object {
        private const val TAG = "ClipboardSyncManager"
        private const val SYNC_DEBOUNCE_MS = 1000L
    }
    
    private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var isInitialized = false
    private var currentDeviceId: String? = null
    private var connectionJob: Job? = null
    private var isAdvancedMonitoringEnabled = false
    
    // Advanced monitoring state
    private val _monitoringMethod = MutableStateFlow<MonitoringMethod?>(null)
    val monitoringMethod: StateFlow<MonitoringMethod?> = _monitoringMethod.asStateFlow()
    
    private val _isMonitoringActive = MutableStateFlow(false)
    val isMonitoringActive: StateFlow<Boolean> = _isMonitoringActive.asStateFlow()
    
    // Deduplication mechanism to prevent sync loops and duplicate uploads
    private val recentlySyncedContent = mutableSetOf<String>()
    // Text last received from another device. It may be read back long after the
    // time window below, for example when the app returns to the foreground.
    @Volatile private var lastReceivedText: String? = null
    private val syncedContentTimestamps = mutableMapOf<String, Long>()
    private val SYNC_DEDUPLICATION_WINDOW_MS = 10000L // 10 seconds (increased for Shizuku polling mode)
    
    // Track last synced content to prevent duplicate uploads from monitors
    private var lastSyncedContentHash: String? = null
    private var lastSyncedTimestamp: Long = 0L
    private val DUPLICATE_SYNC_THRESHOLD_MS = 2000L // 2 seconds threshold for duplicate detection
    
    // State flows
    private val _syncStatus = MutableStateFlow(SyncStatus.DISCONNECTED)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()
    
    private val _lastSyncedItem = MutableStateFlow<ClipboardItem?>(null)
    val lastSyncedItem: StateFlow<ClipboardItem?> = _lastSyncedItem.asStateFlow()
    
    enum class SyncStatus {
        DISCONNECTED, CONNECTING, CONNECTED, SYNCING, ERROR
    }
    
    /**
     * Check if manager is in a usable state
     */
    private fun isUsable(): Boolean {
        return isInitialized && scope.isActive
    }
    
    /**
     * Initialize the sync manager
     */
    suspend fun initialize() {
        if (isUsable()) {
            Log.d(TAG, "ClipboardSyncManager already initialized and usable")
            return
        }
        
        try {
            // Always recreate scope to ensure it's fresh
            if (isInitialized || !scope.isActive) {
                Log.d(TAG, "Recreating scope for fresh initialization")
                scope.cancel() // Cancel any existing scope
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            }
            
            // 设置WebSocketClient的tokenProvider，以便重连或连接前获取最新token
            webSocketClient.setTokenProvider {
                try {
                    authRepository.getValidAccessToken()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to fetch latest access token for WebSocket", e)
                    null
                }
            }
            
            // Start observing connection status immediately
            startObservingConnectionStatus()
            
            // Get current device ID - use the one from auth repository (matches JWT)
            currentDeviceId = authRepository.getDeviceId() ?: DeviceUtils.generateDeviceId(context)
            Log.d(TAG, "Using device ID from auth: $currentDeviceId")
            
            // Start WebSocket connection if user is logged in
            val accessToken = getAccessToken()
            Log.d(TAG, "Access token retrieved: ${if (accessToken != null) "OK" else "MISSING"}")
            Log.d(TAG, "Device ID: $currentDeviceId")
            
            if (accessToken != null && currentDeviceId != null) {
                // Start observing WebSocket updates before initiating connection
                observeWebSocketUpdates()
                startWebSocketConnection(accessToken, currentDeviceId!!)
                Log.d(TAG, "WebSocket connection started automatically on initialization")
            } else {
                Log.w(TAG, "Cannot start WebSocket - missing token or device ID")
            }
            
            // Report the current app and OS version, an upgrade does not require a new login
            if (accessToken != null) {
                scope.launch {
                    deviceRepository.registerDevice(
                        DeviceUtils.generateDeviceId(context),
                        DeviceUtils.getDeviceName(),
                        DeviceUtils.getOsVersion(),
                        DeviceUtils.getAppVersion(context)
                    ).onFailure { Log.w(TAG, "Failed to report device info: ${it.message}") }
                }
            }
            
            // Initialize advanced monitoring system
            initializeAdvancedMonitoring()
            
            isInitialized = true
            Log.d(TAG, "ClipboardSyncManager initialized successfully")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize ClipboardSyncManager", e)
            _syncStatus.value = SyncStatus.ERROR
        }
    }
    
    /**
     * Start observing WebSocket connection status
     */
    private fun startObservingConnectionStatus() {
        // Cancel existing observer first
        connectionJob?.cancel()
        
        connectionJob = scope.launch {
            Log.d(TAG, "Starting to observe WebSocket connection status")
            try {
                webSocketClient.connectionStatus.collect { status ->
                    // Check if we're still active before processing
                    if (!isActive) {
                        Log.d(TAG, "Observer cancelled, stopping status collection")
                        return@collect
                    }
                    
                    Log.d(TAG, "=== WebSocket Status Update ===")
                    Log.d(TAG, "WebSocket status changed to: $status")
                    Log.d(TAG, "Current sync status: ${_syncStatus.value}")
                    val newSyncStatus = when (status) {
                        WebSocketClient.ConnectionStatus.CONNECTING -> SyncStatus.CONNECTING
                        WebSocketClient.ConnectionStatus.CONNECTED -> SyncStatus.CONNECTED
                        WebSocketClient.ConnectionStatus.DISCONNECTED -> SyncStatus.DISCONNECTED
                        WebSocketClient.ConnectionStatus.RECONNECTING -> SyncStatus.CONNECTING
                        WebSocketClient.ConnectionStatus.FAILED -> SyncStatus.ERROR
                    }
                    Log.d(TAG, "Mapping to sync status: $newSyncStatus")
                    _syncStatus.value = newSyncStatus
                    Log.d(TAG, "Sync status updated to: ${_syncStatus.value}")
                    Log.d(TAG, "=== Status Update Complete ===")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                Log.d(TAG, "Connection status observer cancelled normally")
                // Don't log cancellation as error - it's expected during cleanup
            } catch (e: Exception) {
                Log.e(TAG, "Error in connection status observer", e)
            }
        }
    }
    
    /**
     * Start WebSocket connection
     */
    private fun startWebSocketConnection(accessToken: String, deviceId: String) {
        scope.launch {
            try {
                Log.d(TAG, "Starting WebSocket connection for device: $deviceId")
                
                // Get user ID from auth repository
                val currentUser = authRepository.getCurrentUser()
                if (currentUser == null) {
                    Log.e(TAG, "Cannot start WebSocket connection: User not available")
                    _syncStatus.value = SyncStatus.ERROR
                    return@launch
                }
                
                // 确保使用有效的最新token
                val latestAccess = authRepository.getValidAccessToken() ?: accessToken
                
                // Connect to WebSocket - the connection status observer will handle status updates
                webSocketClient.connect(latestAccess, currentUser.id, deviceId)
                Log.d(TAG, "WebSocket connect() called, waiting for status updates from observer")
                
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start WebSocket connection", e)
                _syncStatus.value = SyncStatus.ERROR
            }
        }
    }
    
    /**
     * Observe incoming clipboard updates from WebSocket
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeWebSocketUpdates() {
        Log.d(TAG, "Setting up WebSocket updates observer")
        scope.launch {
            try {
                Log.d(TAG, "Starting to collect clipboard updates from WebSocket flow")
                webSocketClient.clipboardUpdates
                    .debounce(SYNC_DEBOUNCE_MS) // Prevent rapid updates
                    .collect { clipboardItem ->
                        // Check if we're still active before processing
                        if (!isActive) {
                            Log.d(TAG, "WebSocket updates observer cancelled, stopping collection")
                            return@collect
                        }
                        
                        Log.d(TAG, "Received clipboard item from flow: $clipboardItem")
                        handleIncomingClipboardUpdate(clipboardItem)
                    }
            } catch (e: kotlinx.coroutines.CancellationException) {
                Log.d(TAG, "WebSocket updates observer cancelled normally")
                // Don't log cancellation as error - it's expected during cleanup
            } catch (e: Exception) {
                Log.e(TAG, "Error in WebSocket updates observer", e)
            }
        }
    }
    
    /**
     * Handle incoming clipboard update from other devices
     */
    private suspend fun handleIncomingClipboardUpdate(clipboardItem: ClipboardItem) {
        try {
            Log.d(TAG, "=== INCOMING CLIPBOARD UPDATE ===")
            Log.d(TAG, "From device: ${clipboardItem.deviceName} (${clipboardItem.deviceId})")
            Log.d(TAG, "Current device: $currentDeviceId")
            Log.d(TAG, "Content: '${clipboardItem.content}'")
            Log.d(TAG, "Content type: ${clipboardItem.contentType}")
            
            // Don't update if it's from our own device
            if (clipboardItem.deviceId == currentDeviceId) {
                Log.d(TAG, "Skipping - update from own device")
                return
            }
            
            _syncStatus.value = SyncStatus.SYNCING
            
            // CRITICAL: Mark content as synced BEFORE setting clipboard
            // This prevents the Xposed/Root hook from re-syncing the same content
            // when it detects the clipboard change we're about to make
            markContentAsSynced(clipboardItem.content)
            if (clipboardItem.contentType == "text") {
                lastReceivedText = normalizeText(clipboardItem.content)
            }
            
            // Update local clipboard
            when (clipboardItem.contentType) {
                "text" -> {
                    Log.d(TAG, "Setting clipboard content: '${clipboardItem.content}'")
                    ClipboardUtils.setTextToClipboard(context, clipboardItem.content)
                    Log.d(TAG, "Successfully updated local clipboard with text content")
                    
                    // Verify the clipboard was updated
                    val currentClipboard = ClipboardUtils.getCurrentClipboardText(context)
                    Log.d(TAG, "Verification - Current clipboard: '$currentClipboard'")
                }
                "image", "file" -> {
                    Log.d(TAG, "Handling file sync: ${clipboardItem.fileName}")
                    handleIncomingFileSync(clipboardItem)
                }
            }
            
            _lastSyncedItem.value = clipboardItem
            _syncStatus.value = SyncStatus.CONNECTED
            Log.d(TAG, "=== CLIPBOARD UPDATE COMPLETE ===")
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to handle incoming clipboard update", e)
            _syncStatus.value = SyncStatus.ERROR
        }
    }
    
    /**
     * Handle incoming file sync from other devices
     */
    private suspend fun handleIncomingFileSync(clipboardItem: ClipboardItem) {
        try {
            Log.d(TAG, "Processing incoming file sync: ${clipboardItem.fileName}")
            
            val result = fileSyncManager.handleReceivedFileSync(clipboardItem)
            
            if (result.isSuccess) {
                val downloadedUri = result.getOrNull()
                if (downloadedUri != null) {
                    Log.d(TAG, "File downloaded successfully: $downloadedUri")
                    // Copy file URI to clipboard
                    ClipboardUtils.setUriToClipboard(context, downloadedUri)
                } else {
                    Log.d(TAG, "File exceeds limits, added to history only (manual download available)")
                }
            } else {
                Log.e(TAG, "Failed to handle file sync: ${result.exceptionOrNull()?.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling incoming file sync", e)
        }
    }
    
    private fun normalizeText(text: String): String = text.replace("\r\n", "\n")

    /**
     * Mark content as recently synced to prevent upload loops
     */
    private fun markContentAsSynced(content: String) {
        val contentHash = content.hashCode().toString()
        val currentTime = System.currentTimeMillis()
        
        synchronized(recentlySyncedContent) {
            recentlySyncedContent.add(contentHash)
            syncedContentTimestamps[contentHash] = currentTime
            
            // Clean up old entries
            cleanupOldSyncedContent(currentTime)
        }
        
        Log.d(TAG, "Marked content as recently synced (hash=$contentHash): ${content.take(50)}...")
    }
    
    /**
     * Check if content was recently synced from another device
     */
    private fun isRecentlySynced(content: String): Boolean {
        if (normalizeText(content) == lastReceivedText) {
            Log.i(TAG, "Content is what another device sent, skipping re-upload")
            return true
        }
        // The user copied something else, so copying the old text again is intentional
        lastReceivedText = null
        val contentHash = content.hashCode().toString()
        val currentTime = System.currentTimeMillis()
        
        synchronized(recentlySyncedContent) {
            cleanupOldSyncedContent(currentTime)
            
            val isRecent = recentlySyncedContent.contains(contentHash)
            val timestamp = syncedContentTimestamps[contentHash]
            val age = if (timestamp != null) currentTime - timestamp else -1
            
            Log.d(TAG, "isRecentlySynced check: hash=$contentHash, found=$isRecent, age=${age}ms, content=${content.take(50)}...")
            
            if (isRecent) {
                Log.i(TAG, "Content was recently synced from remote device, skipping re-upload")
            }
            return isRecent
        }
    }
    
    /**
     * Clean up old synced content entries
     */
    private fun cleanupOldSyncedContent(currentTime: Long) {
        val expiredHashes = syncedContentTimestamps.filter { (_, timestamp) ->
            currentTime - timestamp > SYNC_DEDUPLICATION_WINDOW_MS
        }.keys
        
        expiredHashes.forEach { hash ->
            recentlySyncedContent.remove(hash)
            syncedContentTimestamps.remove(hash)
        }
    }
    
    /**
     * Sync local clipboard content to other devices
     */
    suspend fun syncLocalClipboard(content: String, contentType: String = "text"): Result<ClipboardItem> {
        return try {
            if (currentDeviceId == null) {
                return Result.failure(Exception("Device ID not available"))
            }
            
            // Check if this content was recently synced from another device
            if (isRecentlySynced(content)) {
                Log.d(TAG, "Skipping sync - content was recently received from another device")
                return Result.failure(Exception("Content recently synced from another device"))
            }
            
            _syncStatus.value = SyncStatus.SYNCING
            
            // Smart sync strategy: WebSocket-first, HTTP fallback
            if (webSocketClient.isConnected()) {
                Log.d(TAG, "WebSocket connected - using WebSocket-only sync")
                syncViaWebSocketOnly(content, contentType)
            } else {
                Log.d(TAG, "WebSocket disconnected - using HTTP sync")
                syncViaHttpOnly(content, contentType)
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync local clipboard", e)
            _syncStatus.value = SyncStatus.ERROR
            Result.failure(e)
        }
    }
    
    /**
     * Sync via WebSocket only (when connected)
     */
    private suspend fun syncViaWebSocketOnly(content: String, contentType: String): Result<ClipboardItem> {
        return try {
            // Create a temporary ClipboardItem for WebSocket sync
            val clipboardItem = ClipboardItem(
                id = "temp-${System.currentTimeMillis()}", // Temporary ID
                content = content,
                contentType = contentType,
                deviceId = currentDeviceId!!,
                deviceName = android.os.Build.MODEL,
                createdAt = com.siw.clipboardsync.utils.TimeUtils.getCurrentIsoTimestamp(),
                hash = com.siw.clipboardsync.utils.DeviceUtils.generateContentHash(content),
                fileUrl = null,
                fileName = null,
                fileSize = null
            )
            
            // Send via WebSocket only
            webSocketClient.sendClipboardSync(clipboardItem)
            Log.d(TAG, "Sent clipboard sync via WebSocket only")
            
            // Don't set _lastSyncedItem here - this is outgoing sync, not incoming
            // _lastSyncedItem should only be set for incoming updates from other devices
            _syncStatus.value = SyncStatus.CONNECTED
            
            Result.success(clipboardItem)
            
        } catch (e: Exception) {
            Log.e(TAG, "WebSocket sync failed, falling back to HTTP", e)
            // Fallback to HTTP if WebSocket fails
            syncViaHttpOnly(content, contentType)
        }
    }
    
    /**
     * Sync via HTTP only (when WebSocket disconnected or failed)
     */
    private suspend fun syncViaHttpOnly(content: String, contentType: String): Result<ClipboardItem> {
        return try {
            // Use HTTP API only
            val result = clipboardRepository.syncClipboard(content, contentType, currentDeviceId!!)
            
            if (result.isSuccess) {
                val clipboardItem = result.getOrNull()!!
                Log.d(TAG, "Sent clipboard sync via HTTP only")
                
                // Don't set _lastSyncedItem here - this is outgoing sync, not incoming
                // _lastSyncedItem should only be set for incoming updates from other devices
                _syncStatus.value = SyncStatus.CONNECTED
                
                Result.success(clipboardItem)
            } else {
                _syncStatus.value = SyncStatus.ERROR
                result
            }
            
        } catch (e: Exception) {
            _syncStatus.value = SyncStatus.ERROR
            Result.failure(e)
        }
    }
    
    /**
     * Check if sync is available
     */
    fun isSyncAvailable(): Boolean {
        return _syncStatus.value in listOf(SyncStatus.CONNECTED, SyncStatus.SYNCING)
    }
    
    /**
     * Reconnect WebSocket if needed
     */
    suspend fun reconnectIfNeeded() {
        Log.d(TAG, "Reconnect requested - current status: ${_syncStatus.value}, usable: ${isUsable()}")
        
        // If manager is not usable, reinitialize first
        if (!isUsable()) {
            Log.d(TAG, "Manager not usable, reinitializing...")
            initialize()
        }
        
        if (_syncStatus.value == SyncStatus.DISCONNECTED || _syncStatus.value == SyncStatus.ERROR) {
            val accessToken = getAccessToken()
            if (accessToken != null && currentDeviceId != null) {
                Log.d(TAG, "Starting WebSocket connection for reconnect")
                startWebSocketConnection(accessToken, currentDeviceId!!)
            } else {
                Log.w(TAG, "Cannot reconnect - missing token or device ID")
            }
        } else {
            Log.d(TAG, "Reconnect not needed - already connected or connecting")
        }
    }
    
    /**
     * Disconnect and cleanup
     */
    fun disconnect() {
        webSocketClient.disconnect()
        _syncStatus.value = SyncStatus.DISCONNECTED
    }
    
    /**
     * Cleanup resources
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up ClipboardSyncManager")
        
        // Cancel jobs first to stop observers
        connectionJob?.cancel()
        connectionJob = null
        
        // Disable advanced monitoring
        scope.launch {
            disableAdvancedMonitoring()
        }
        
        // Then disconnect WebSocket
        disconnect()
        
        // Clean up WebSocket client
        webSocketClient.cleanup()
        
        // Cancel scope last
        scope.cancel()
        
        // Reset state
        isInitialized = false
        isAdvancedMonitoringEnabled = false
        
        Log.d(TAG, "ClipboardSyncManager cleanup complete")
    }
    
    /**
     * Soft disconnect - disconnect WebSocket but keep manager ready for reconnection
     */
    fun softDisconnect() {
        Log.d(TAG, "Soft disconnect - keeping manager initialized")
        webSocketClient.disconnect()
        _syncStatus.value = SyncStatus.DISCONNECTED
    }
    
    /**
     * Get access token from auth repository
     */
    private suspend fun getAccessToken(): String? {
        return try {
            authRepository.getAccessToken()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get access token", e)
            null
        }
    }
    
    // Advanced Monitoring Integration
    
    /**
     * Initialize the advanced monitoring system
     */
    private suspend fun initializeAdvancedMonitoring() {
        try {
            Log.d(TAG, "Initializing advanced clipboard monitoring system")
            
            // Perform migration from legacy polling if needed
            if (!migrationManager.isMigrationCompleted()) {
                Log.i(TAG, "Performing migration from legacy polling to advanced monitoring")
                val migrationResult = migrationManager.performMigration()
                Log.i(TAG, "Migration result: ${migrationResult.javaClass.simpleName}")
            }
            
            clipboardMonitorManager.initialize()
            
            // Observe monitoring state changes
            scope.launch {
                clipboardMonitorManager.currentMethod.collect { method ->
                    _monitoringMethod.value = method
                    Log.d(TAG, "Monitoring method changed to: ${method?.name ?: "NONE"}")
                }
            }
            
            scope.launch {
                clipboardMonitorManager.isMonitoring.collect { isActive ->
                    _isMonitoringActive.value = isActive
                    Log.d(TAG, "Advanced monitoring active: $isActive")
                }
            }
            
            Log.d(TAG, "Advanced monitoring system initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize advanced monitoring", e)
        }
    }
    
    /**
     * Enable advanced clipboard monitoring
     */
    suspend fun enableAdvancedMonitoring(): Boolean {
        return try {
            if (isAdvancedMonitoringEnabled) {
                Log.d(TAG, "Advanced monitoring already enabled")
                return true
            }
            
            Log.i(TAG, "Enabling advanced clipboard monitoring")
            clipboardMonitorManager.startMonitoring(this)
            isAdvancedMonitoringEnabled = true
            
            Log.i(TAG, "Advanced monitoring enabled successfully")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to enable advanced monitoring", e)
            false
        }
    }
    
    /**
     * Pick up a monitoring method that became available, e.g. permission granted
     * in another app.
     */
    fun reevaluateMonitoringMethod() {
        clipboardMonitorManager.reevaluateStrategy()
    }
    
    /**
     * Disable advanced clipboard monitoring
     */
    suspend fun disableAdvancedMonitoring() {
        try {
            if (!isAdvancedMonitoringEnabled) {
                Log.d(TAG, "Advanced monitoring already disabled")
                return
            }
            
            Log.i(TAG, "Disabling advanced clipboard monitoring")
            clipboardMonitorManager.stopMonitoring()
            isAdvancedMonitoringEnabled = false
            
            Log.i(TAG, "Advanced monitoring disabled successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disable advanced monitoring", e)
        }
    }
    
    /**
     * Switch to a specific monitoring method
     */
    suspend fun switchMonitoringMethod(method: MonitoringMethod): Boolean {
        return try {
            Log.i(TAG, "Switching to monitoring method: ${method.name}")
            clipboardMonitorManager.switchMonitoringMethod(method)
            Log.i(TAG, "Successfully switched to monitoring method: ${method.name}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to switch monitoring method to ${method.name}", e)
            false
        }
    }
    
    /**
     * Get current monitoring status
     */
    fun getAdvancedMonitoringStatus(): ClipboardMonitorManager.MonitoringStatus {
        return clipboardMonitorManager.getMonitoringStatus()
    }
    
    /**
     * Check if advanced monitoring is available.
     * This is a suspend function that ensures the ClipboardMonitorManager is initialized first.
     */
    suspend fun isAdvancedMonitoringAvailable(): Boolean {
        // Ensure ClipboardMonitorManager is initialized
        clipboardMonitorManager.initialize()
        
        // Wait for fallback chain to be populated (max 5 seconds)
        var waitCount = 0
        while (clipboardMonitorManager.getMonitoringStatus().availableStrategies.isEmpty() && waitCount < 50) {
            kotlinx.coroutines.delay(100)
            waitCount++
        }
        
        val status = clipboardMonitorManager.getMonitoringStatus()
        val available = status.availableStrategies.isNotEmpty()
        Log.d(TAG, "isAdvancedMonitoringAvailable: $available (${status.availableStrategies.size} strategies)")
        return available
    }
    
    /**
     * Get detailed diagnostic information for debugging monitoring issues
     */
    suspend fun getMonitoringDiagnostics(): Map<String, Any?> {
        return try {
            val rootDetectionService = com.siw.clipboardsync.service.RootDetectionService(context)
            val rootCapabilities = rootDetectionService.getRootCapabilities()
            val monitoringStatus = clipboardMonitorManager.getMonitoringStatus()
            
            mapOf(
                "isRooted" to rootDetectionService.isRooted(),
                "rootCapabilities" to mapOf(
                    "hasSystemHooks" to rootCapabilities.hasSystemHooks,
                    "hasXposedFramework" to rootCapabilities.hasXposedFramework,
                    "hasNativeAccess" to rootCapabilities.hasNativeAccess,
                    "rootMethod" to rootCapabilities.rootMethod.name,
                    "suBinaryPath" to rootCapabilities.suBinaryPath,
                    "isRootAccessible" to rootCapabilities.isRootAccessible,
                    "hasRootAccess" to rootCapabilities.hasRootAccess,
                    "canUseSystemLevelMonitoring" to rootCapabilities.canUseSystemLevelMonitoring
                ),
                "monitoringStatus" to mapOf(
                    "isMonitoring" to monitoringStatus.isMonitoring,
                    "currentMethod" to monitoringStatus.currentMethod?.name,
                    "availableStrategies" to monitoringStatus.availableStrategies.map { 
                        mapOf(
                            "method" to it.method.name,
                            "priority" to it.priority,
                            "isAvailable" to it.isAvailable,
                            "capabilities" to it.capabilities.map { cap -> cap.name }
                        )
                    },
                    "fallbackIndex" to monitoringStatus.fallbackIndex
                ),
                "advancedMonitoringEnabled" to isAdvancedMonitoringEnabled,
                "monitoringActive" to _isMonitoringActive.value,
                "currentMonitoringMethod" to _monitoringMethod.value?.name
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error getting monitoring diagnostics", e)
            mapOf(
                "error" to (e.message ?: "Unknown error"),
                "exception" to e.javaClass.simpleName
            )
        }
    }
    
    /**
     * Explicitly request root access and reinitialize monitoring if successful
     */
    suspend fun requestRootAccessAndReinitialize(): Boolean {
        return try {
            Log.i(TAG, "Requesting root access and reinitializing monitoring...")
            
            val rootDetectionService = com.siw.clipboardsync.service.RootDetectionService(context)
            val rootGranted = rootDetectionService.requestRootAccess()
            
            if (rootGranted) {
                Log.i(TAG, "Root access granted! Reinitializing advanced monitoring...")
                
                // Disable current monitoring
                if (isAdvancedMonitoringEnabled) {
                    disableAdvancedMonitoring()
                }
                
                // Reinitialize the monitoring system
                clipboardMonitorManager.initialize()
                
                // Try to enable advanced monitoring again
                val success = enableAdvancedMonitoring()
                if (success) {
                    Log.i(TAG, "Advanced monitoring successfully enabled with root access!")
                } else {
                    Log.w(TAG, "Failed to enable advanced monitoring even with root access")
                }
                
                success
            } else {
                Log.w(TAG, "Root access was not granted")
                false
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting root access and reinitializing", e)
            false
        }
    }
    
    // ClipboardListener implementation for advanced monitoring
    
    override suspend fun onClipboardChanged(content: ClipboardContent, timestamp: Long) {
        try {
            Log.i(TAG, "=== ADVANCED MONITORING CLIPBOARD CHANGE ===")
            Log.d(TAG, "Content type: ${content.type}, size: ${content.size} bytes, source: ${content.source}")
            
            // Handle file content
            if (content.type == ClipboardContent.ContentType.FILE || 
                content.type == ClipboardContent.ContentType.URI) {
                handleFileClipboardContent(content)
                return
            }
            
            // Convert ClipboardContent to string for sync
            val contentString = when (content.type) {
                ClipboardContent.ContentType.TEXT -> String(content.data, Charsets.UTF_8)
                ClipboardContent.ContentType.HTML -> String(content.data, Charsets.UTF_8)
                else -> {
                    Log.d(TAG, "Unsupported content type for sync: ${content.type}")
                    return
                }
            }
            
            Log.d(TAG, "Content string (hash=${contentString.hashCode()}): ${contentString.take(100)}...")
            
            // Check if content should be synced
            if (!ClipboardUtils.shouldSyncContent(contentString)) {
                Log.d(TAG, "Content filtered out from sync by advanced monitoring")
                return
            }
            
            // CRITICAL: Check if this content was recently synced FROM another device
            // This prevents the sync loop in Root/Xposed/Shizuku mode where:
            // 1. Device receives content from server
            // 2. Sets it to local clipboard
            // 3. Monitor detects the change and tries to sync it back
            if (isRecentlySynced(contentString)) {
                Log.d(TAG, "Content was recently synced from another device, skipping re-upload")
                Log.i(TAG, "=== ADVANCED MONITORING CLIPBOARD CHANGE END (SKIPPED - FROM REMOTE) ===")
                return
            }
            
            // Deduplication check: prevent duplicate syncs of the same content
            val contentHash = DeviceUtils.generateContentHash(contentString)
            val currentTime = System.currentTimeMillis()
            
            synchronized(this) {
                if (contentHash == lastSyncedContentHash && 
                    currentTime - lastSyncedTimestamp < DUPLICATE_SYNC_THRESHOLD_MS) {
                    Log.d(TAG, "Duplicate content detected within ${DUPLICATE_SYNC_THRESHOLD_MS}ms, skipping sync")
                    Log.i(TAG, "=== ADVANCED MONITORING CLIPBOARD CHANGE END (SKIPPED DUPLICATE) ===")
                    return
                }
                
                // Update last synced content tracking
                lastSyncedContentHash = contentHash
                lastSyncedTimestamp = currentTime
            }
            
            // Sync the content
            val contentType = when (content.type) {
                ClipboardContent.ContentType.TEXT -> "text"
                ClipboardContent.ContentType.HTML -> "html"
                ClipboardContent.ContentType.IMAGE -> "image"
                ClipboardContent.ContentType.FILE -> "file"
                ClipboardContent.ContentType.URI -> "uri"
                else -> "text"
            }
            
            Log.d(TAG, "Syncing content via advanced monitoring...")
            val result = syncLocalClipboard(contentString, contentType)
            if (result.isSuccess) {
                Log.i(TAG, "Advanced monitoring sync completed successfully")
            } else {
                Log.w(TAG, "Advanced monitoring sync failed: ${result.exceptionOrNull()?.message}")
            }
            Log.i(TAG, "=== ADVANCED MONITORING CLIPBOARD CHANGE END ===")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error handling advanced monitoring clipboard change", e)
        }
    }
    
    /**
     * Handle file content from clipboard
     */
    private suspend fun handleFileClipboardContent(content: ClipboardContent) {
        try {
            Log.d(TAG, "Handling file clipboard content")
            
            // Get URI from content
            val uriString = String(content.data, Charsets.UTF_8)
            val uri = android.net.Uri.parse(uriString)
            
            Log.d(TAG, "File URI: $uri")
            
            // Check if auto-sync is enabled (you can add a setting for this)
            // For now, we'll auto-sync files that pass validation
            
            // Validate and upload file
            val shouldSync = fileSyncManager.shouldAutoSync(uri)
            if (!shouldSync) {
                Log.d(TAG, "File does not meet sync criteria, skipping")
                return
            }
            
            Log.d(TAG, "Uploading and syncing file...")
            val result = fileSyncManager.uploadAndSyncFile(uri)
            
            if (result.isSuccess) {
                Log.i(TAG, "File synced successfully: ${result.getOrNull()?.fileName}")
            } else {
                Log.w(TAG, "File sync failed: ${result.exceptionOrNull()?.message}")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error handling file clipboard content", e)
        }
    }
    
    override suspend fun onMonitoringError(error: ClipboardError) {
        Log.w(TAG, "Advanced monitoring error: ${error.javaClass.simpleName}")
        
        when (error) {
            is ClipboardError.RootAccessLost -> {
                Log.i(TAG, "Root access lost, advanced monitoring will fallback automatically")
            }
            is ClipboardError.PermissionDenied -> {
                Log.w(TAG, "Permission denied for advanced monitoring")
            }
            is ClipboardError.AllMonitoringMethodsFailed -> {
                Log.e(TAG, "All advanced monitoring methods failed, disabling advanced monitoring")
                scope.launch {
                    disableAdvancedMonitoring()
                }
            }
            else -> {
                Log.w(TAG, "Advanced monitoring error: $error")
            }
        }
    }
}