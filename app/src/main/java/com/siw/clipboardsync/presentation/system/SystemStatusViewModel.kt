package com.siw.clipboardsync.presentation.system

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.siw.clipboardsync.data.model.SystemStatus
import com.siw.clipboardsync.manager.ClipboardSyncManager
import com.siw.clipboardsync.monitor.ClipboardMonitorManager
import com.siw.clipboardsync.service.SystemStatusService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SystemStatusViewModel @Inject constructor(
    private val systemStatusService: SystemStatusService,
    private val clipboardSyncManager: ClipboardSyncManager,
    private val monitorManager: ClipboardMonitorManager
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(SystemStatusUiState())
    val uiState: StateFlow<SystemStatusUiState> = _uiState.asStateFlow()
    
    /**
     * Refresh system status information
     */
    fun refreshSystemStatus() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            
            try {
                val systemStatus = systemStatusService.getSystemStatus()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    systemStatus = systemStatus
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = str(R.string.failed_to_load_system_status, e.message)
                )
            }
        }
    }
    
    /**
     * Start clipboard monitoring
     */
    fun startMonitoring() {
        viewModelScope.launch {
            try {
                // Use ClipboardSyncManager to enable advanced monitoring with proper listener
                clipboardSyncManager.enableAdvancedMonitoring()
                
                // Refresh status to show updated monitoring state
                refreshSystemStatus()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.failed_to_start_monitoring, e.message)
                )
            }
        }
    }
    
    /**
     * Stop clipboard monitoring
     */
    fun stopMonitoring() {
        viewModelScope.launch {
            try {
                clipboardSyncManager.disableAdvancedMonitoring()
                
                // Refresh status to show updated monitoring state
                refreshSystemStatus()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.failed_to_stop_monitoring, e.message)
                )
            }
        }
    }
    
    /**
     * Connect WebSocket
     */
    fun connectWebSocket() {
        viewModelScope.launch {
            try {
                clipboardSyncManager.reconnectIfNeeded()
                
                // Refresh status to show updated connection state
                refreshSystemStatus()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.failed_to_connect, e.message)
                )
            }
        }
    }
    
    /**
     * Disconnect WebSocket
     */
    fun disconnectWebSocket() {
        viewModelScope.launch {
            try {
                clipboardSyncManager.softDisconnect()
                
                // Refresh status to show updated connection state
                refreshSystemStatus()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.failed_to_disconnect, e.message)
                )
            }
        }
    }
    
    /**
     * Request battery optimization exemption
     */
    fun requestBatteryOptimization() {
        viewModelScope.launch {
            try {
                val success = systemStatusService.requestIgnoreBatteryOptimizations()
                if (success) {
                    // Refresh status after a short delay to allow settings to update
                    kotlinx.coroutines.delay(1000)
                    refreshSystemStatus()
                } else {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = str(R.string.failed_to_request_battery_optimization)
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.error_requesting_battery_optimization, e.message)
                )
            }
        }
    }
    
    /**
     * Open accessibility settings
     */
    fun openAccessibilitySettings() {
        try {
            systemStatusService.openAccessibilitySettings()
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                errorMessage = str(R.string.failed_to_open_accessibility_settings, e.message)
            )
        }
    }
    
    /**
     * Request Shizuku permission
     */
    fun requestShizukuPermission() {
        viewModelScope.launch {
            try {
                val success = systemStatusService.requestShizukuPermission()
                if (success) {
                    // Refresh status after a short delay to allow permission to update
                    kotlinx.coroutines.delay(1000)
                    refreshSystemStatus()
                } else {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = str(R.string.shizuku_is_not_running_please)
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = str(R.string.error_requesting_shizuku_permission, e.message)
                )
            }
        }
    }
    
    /**
     * Open Shizuku app or install it
     */
    fun openShizukuApp() {
        try {
            systemStatusService.openShizukuApp()
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                errorMessage = str(R.string.failed_to_open_shizuku, e.message)
            )
        }
    }
    
    /**
     * Clear error message
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }
}

/**
 * UI state for system status screen
 */
data class SystemStatusUiState(
    val isLoading: Boolean = false,
    val systemStatus: SystemStatus? = null,
    val errorMessage: String? = null
)