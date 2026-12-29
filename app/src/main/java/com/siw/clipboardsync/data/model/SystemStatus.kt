package com.siw.clipboardsync.data.model

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import com.siw.clipboardsync.manager.ClipboardSyncManager
import com.siw.clipboardsync.monitor.model.MonitoringMethod
import com.siw.clipboardsync.monitor.model.RootCapabilities

/**
 * Comprehensive system status information
 */
data class SystemStatus(
    val rootStatus: RootStatus,
    val monitoringStatus: MonitoringStatus,
    val connectionStatus: ConnectionStatus,
    val batteryOptimizationStatus: BatteryOptimizationStatus,
    val permissionStatus: PermissionStatus,
    val deviceInfo: DeviceInfo
)

/**
 * Root access and capabilities status
 */
data class RootStatus(
    val isRooted: Boolean,
    val rootMethod: RootCapabilities.RootMethod,
    val isRootAccessible: Boolean,
    val hasSystemHooks: Boolean,
    val hasXposedFramework: Boolean,
    val hasNativeAccess: Boolean,
    val suBinaryPath: String?,
    val canUseSystemLevelMonitoring: Boolean
) {
    val statusText: String
        get() = when {
            !isRooted -> str(R.string.not_rooted)
            !isRootAccessible -> str(R.string.root_detected_not_accessible)
            canUseSystemLevelMonitoring -> str(R.string.root_available_system_access)
            else -> str(R.string.root_available_limited)
        }
    
    val statusColor: SystemStatusColor
        get() = when {
            canUseSystemLevelMonitoring -> SystemStatusColor.SUCCESS
            isRootAccessible -> SystemStatusColor.WARNING
            isRooted -> SystemStatusColor.WARNING
            else -> SystemStatusColor.NEUTRAL
        }
}

/**
 * Clipboard monitoring status
 * 
 * Simplified monitoring model (mutually exclusive):
 * - XPOSED_HOOKS: Full background sync (highest priority)
 * - SHIZUKU: Full background sync without root
 * - FOREGROUND_SYNC: Sync when app comes to foreground (fallback)
 */
data class MonitoringStatus(
    val isMonitoring: Boolean,
    val currentMethod: MonitoringMethod?,
    val isAdvancedMonitoring: Boolean,
    val availableMethods: List<MonitoringMethod>
) {
    val statusText: String
        get() = when {
            !isMonitoring -> str(R.string.not_monitoring)
            currentMethod == MonitoringMethod.XPOSED_HOOKS -> str(R.string.xposed_active_background_sync)
            currentMethod == MonitoringMethod.SHIZUKU -> str(R.string.shizuku_active_background_sync)
            currentMethod == MonitoringMethod.FOREGROUND_SYNC -> str(R.string.foreground_sync_active)
            else -> str(R.string.unknown_method)
        }
    
    val statusColor: SystemStatusColor
        get() = when {
            !isMonitoring -> SystemStatusColor.ERROR
            currentMethod == MonitoringMethod.XPOSED_HOOKS -> SystemStatusColor.SUCCESS
            currentMethod == MonitoringMethod.SHIZUKU -> SystemStatusColor.SUCCESS
            currentMethod == MonitoringMethod.FOREGROUND_SYNC -> SystemStatusColor.WARNING
            else -> SystemStatusColor.NEUTRAL
        }
}



/**
 * WebSocket and network connection status
 */
data class ConnectionStatus(
    val syncStatus: ClipboardSyncManager.SyncStatus,
    val isServiceRunning: Boolean,
    val lastSyncTime: Long?,
    val connectionLatency: Long?
) {
    val statusText: String
        get() = when (syncStatus) {
            ClipboardSyncManager.SyncStatus.CONNECTED -> str(R.string.connected)
            ClipboardSyncManager.SyncStatus.CONNECTING -> str(R.string.connecting)
            ClipboardSyncManager.SyncStatus.SYNCING -> str(R.string.syncing)
            ClipboardSyncManager.SyncStatus.ERROR -> str(R.string.error)
            ClipboardSyncManager.SyncStatus.DISCONNECTED -> str(R.string.disconnected)
        }
    
    val statusColor: SystemStatusColor
        get() = when (syncStatus) {
            ClipboardSyncManager.SyncStatus.CONNECTED -> SystemStatusColor.SUCCESS
            ClipboardSyncManager.SyncStatus.CONNECTING -> SystemStatusColor.WARNING
            ClipboardSyncManager.SyncStatus.SYNCING -> SystemStatusColor.WARNING
            ClipboardSyncManager.SyncStatus.ERROR -> SystemStatusColor.ERROR
            ClipboardSyncManager.SyncStatus.DISCONNECTED -> SystemStatusColor.ERROR
        }
}

/**
 * Battery optimization and power management status
 */
data class BatteryOptimizationStatus(
    val isBatteryOptimizationDisabled: Boolean,
    val isIgnoringBatteryOptimizations: Boolean,
    val isInDozeWhitelist: Boolean,
    val canRequestIgnoreBatteryOptimizations: Boolean,
    val powerSaveMode: PowerSaveMode
) {
    enum class PowerSaveMode {
        NORMAL, POWER_SAVE, ULTRA_POWER_SAVE, UNKNOWN
    }
    
    val statusText: String
        get() = when {
            isIgnoringBatteryOptimizations -> str(R.string.battery_optimization_disabled)
            isBatteryOptimizationDisabled -> str(R.string.system_battery_optimization_disabled)
            powerSaveMode == PowerSaveMode.POWER_SAVE -> str(R.string.power_save_mode_on)
            powerSaveMode == PowerSaveMode.ULTRA_POWER_SAVE -> str(R.string.ultra_power_save_mode_on)
            else -> str(R.string.battery_optimization_enabled)
        }
    
    val statusColor: SystemStatusColor
        get() = when {
            isIgnoringBatteryOptimizations -> SystemStatusColor.SUCCESS
            isBatteryOptimizationDisabled -> SystemStatusColor.SUCCESS
            powerSaveMode == PowerSaveMode.POWER_SAVE -> SystemStatusColor.WARNING
            powerSaveMode == PowerSaveMode.ULTRA_POWER_SAVE -> SystemStatusColor.ERROR
            else -> SystemStatusColor.WARNING
        }
}

/**
 * App permissions status
 */
data class PermissionStatus(
    val hasRequiredPermissions: Boolean,
    val missingPermissions: List<String>,
    val hasAccessibilityPermission: Boolean,
    val hasNotificationPermission: Boolean,
    val hasBootPermission: Boolean,
    val shizukuStatus: ShizukuStatus = ShizukuStatus()
) {
    val statusText: String
        get() = when {
            hasRequiredPermissions -> str(R.string.all_permissions_granted)
            missingPermissions.size == 1 -> str(R.string.n_1_permission_missing)
            else -> str(R.string.permissions_missing, missingPermissions.size)
        }
    
    val statusColor: SystemStatusColor
        get() = when {
            hasRequiredPermissions -> SystemStatusColor.SUCCESS
            missingPermissions.size <= 2 -> SystemStatusColor.WARNING
            else -> SystemStatusColor.ERROR
        }
}

/**
 * Shizuku permission and availability status
 */
data class ShizukuStatus(
    val isInstalled: Boolean = false,
    val isRunning: Boolean = false,
    val hasPermission: Boolean = false,
    val version: Int = -1
) {
    val statusText: String
        get() = when {
            !isInstalled -> str(R.string.shizuku_not_installed)
            !isRunning -> str(R.string.shizuku_not_running)
            !hasPermission -> str(R.string.permission_not_granted)
            else -> str(R.string.shizuku_ready_v, version)
        }
    
    val statusColor: SystemStatusColor
        get() = when {
            hasPermission && isRunning -> SystemStatusColor.SUCCESS
            isRunning && !hasPermission -> SystemStatusColor.WARNING
            isInstalled && !isRunning -> SystemStatusColor.WARNING
            else -> SystemStatusColor.NEUTRAL
        }
    
    val canRequestPermission: Boolean
        get() = isInstalled && isRunning && !hasPermission
}

/**
 * Device information
 */
data class DeviceInfo(
    val androidVersion: String,
    val apiLevel: Int,
    val deviceModel: String,
    val manufacturer: String,
    val buildType: String,
    val kernelVersion: String?,
    val totalMemory: Long,
    val availableMemory: Long
) {
    val memoryUsagePercentage: Float
        get() = if (totalMemory > 0) {
            ((totalMemory - availableMemory).toFloat() / totalMemory.toFloat()) * 100f
        } else 0f
}

/**
 * System status color indicators
 */
enum class SystemStatusColor {
    SUCCESS,    // Green - Everything working well
    WARNING,    // Yellow/Orange - Working but with limitations
    ERROR,      // Red - Not working or critical issue
    NEUTRAL     // Gray - Unknown or not applicable
}