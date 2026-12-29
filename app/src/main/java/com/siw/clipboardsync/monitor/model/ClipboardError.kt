package com.siw.clipboardsync.monitor.model

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
/**
 * Sealed class hierarchy for comprehensive clipboard monitoring error handling.
 */
sealed class ClipboardError(
    val message: String,
    val cause: Throwable? = null,
    val errorCode: String,
    val isRecoverable: Boolean = true
) {
    /**
     * Root access was lost during monitoring.
     */
    object RootAccessLost : ClipboardError(
        message = "Root access was lost during clipboard monitoring",
        errorCode = "ROOT_ACCESS_LOST",
        isRecoverable = true
    )
    
    /**
     * Required permissions were denied.
     */
    data class PermissionDenied(
        val permission: String
    ) : ClipboardError(
        message = "Required permission denied: $permission",
        errorCode = "PERMISSION_DENIED",
        isRecoverable = true
    )
    
    /**
     * System-level hooks failed to initialize or operate.
     */
    data class SystemHookFailed(
        val hookType: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "System-level hook failed: $hookType",
        cause = throwable,
        errorCode = "SYSTEM_HOOK_FAILED",
        isRecoverable = true
    )
    
    /**
     * Monitoring service was disconnected unexpectedly.
     */
    data class ServiceDisconnected(
        val serviceName: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Monitoring service disconnected: $serviceName",
        cause = throwable,
        errorCode = "SERVICE_DISCONNECTED",
        isRecoverable = true
    )
    
    /**
     * Clipboard content exceeds the maximum allowed size.
     */
    data class ContentTooLarge(
        val actualSize: Long,
        val maxSize: Long
    ) : ClipboardError(
        message = "Clipboard content too large: ${actualSize}B exceeds limit of ${maxSize}B",
        errorCode = "CONTENT_TOO_LARGE",
        isRecoverable = false
    )
    
    /**
     * Accessibility service is not enabled or available.
     */
    object AccessibilityServiceUnavailable : ClipboardError(
        message = "Accessibility service is not enabled or available",
        errorCode = "ACCESSIBILITY_SERVICE_UNAVAILABLE",
        isRecoverable = true
    )
    
    /**
     * Shizuku is not installed or not running.
     */
    object ShizukuUnavailable : ClipboardError(
        message = "Shizuku is not installed or not running",
        errorCode = "SHIZUKU_UNAVAILABLE",
        isRecoverable = true
    )
    
    /**
     * Foreground service failed to start or maintain.
     */
    data class ForegroundServiceFailed(
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Foreground service failed to start or maintain",
        cause = throwable,
        errorCode = "FOREGROUND_SERVICE_FAILED",
        isRecoverable = true
    )
    
    /**
     * Native library failed to load or execute.
     */
    data class NativeLibraryError(
        val libraryName: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Native library error: $libraryName",
        cause = throwable,
        errorCode = "NATIVE_LIBRARY_ERROR",
        isRecoverable = false
    )
    
    /**
     * Xposed/LSPosed framework is not available or failed.
     */
    data class XposedFrameworkError(
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Xposed/LSPosed framework error",
        cause = throwable,
        errorCode = "XPOSED_FRAMEWORK_ERROR",
        isRecoverable = true
    )
    
    /**
     * Clipboard content type is not supported.
     */
    data class UnsupportedContentType(
        val contentType: String,
        val mimeType: String
    ) : ClipboardError(
        message = "Unsupported clipboard content type: $contentType ($mimeType)",
        errorCode = "UNSUPPORTED_CONTENT_TYPE",
        isRecoverable = false
    )
    
    /**
     * Timing optimization failed or timed out.
     */
    data class TimingOptimizationFailed(
        val operation: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Timing optimization failed for operation: $operation",
        cause = throwable,
        errorCode = "TIMING_OPTIMIZATION_FAILED",
        isRecoverable = true
    )
    
    /**
     * Maximum retry attempts exceeded.
     */
    data class MaxRetriesExceeded(
        val operation: String,
        val attempts: Int
    ) : ClipboardError(
        message = "Maximum retry attempts exceeded for operation: $operation (attempts: $attempts)",
        errorCode = "MAX_RETRIES_EXCEEDED",
        isRecoverable = false
    )
    
    /**
     * Polling-based monitoring encountered an error.
     */
    data class PollingError(
        val operation: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Polling operation failed: $operation",
        cause = throwable,
        errorCode = "POLLING_ERROR",
        isRecoverable = true
    )
    
    /**
     * No monitoring method is available on this device.
     */
    object NoMonitoringMethodAvailable : ClipboardError(
        message = "No clipboard monitoring method is available on this device",
        errorCode = "NO_MONITORING_METHOD_AVAILABLE",
        isRecoverable = false
    )
    
    /**
     * Specific monitoring method is not available.
     */
    data class MonitoringMethodUnavailable(
        val methodName: String
    ) : ClipboardError(
        message = "Monitoring method not available: $methodName",
        errorCode = "MONITORING_METHOD_UNAVAILABLE",
        isRecoverable = true
    )
    
    /**
     * Monitoring method failed to start or operate.
     */
    data class MonitoringMethodFailed(
        val methodName: String,
        val throwable: Throwable? = null
    ) : ClipboardError(
        message = "Monitoring method failed: $methodName",
        cause = throwable,
        errorCode = "MONITORING_METHOD_FAILED",
        isRecoverable = true
    )
    
    /**
     * All available monitoring methods have failed.
     */
    object AllMonitoringMethodsFailed : ClipboardError(
        message = "All available monitoring methods have failed",
        errorCode = "ALL_MONITORING_METHODS_FAILED",
        isRecoverable = false
    )
    
    /**
     * Unknown or unexpected error occurred.
     */
    data class UnknownError(
        val throwable: Throwable
    ) : ClipboardError(
        message = "Unknown error occurred: ${throwable.message}",
        cause = throwable,
        errorCode = "UNKNOWN_ERROR",
        isRecoverable = true
    )
    
    /**
     * Gets a user-friendly error message for display.
     * @return user-friendly error message
     */
    fun getUserFriendlyMessage(): String {
        return when (this) {
            is RootAccessLost -> str(R.string.root_access_was_lost_switching)
            is PermissionDenied -> str(R.string.permission_required, permission)
            is SystemHookFailed -> str(R.string.system_monitoring_failed_trying_another)
            is ServiceDisconnected -> str(R.string.monitoring_service_disconnected_reconnecting)
            is ContentTooLarge -> str(R.string.content_is_too_large_to, actualSize / 1024)
            is AccessibilityServiceUnavailable -> str(R.string.please_enable_the_accessibility_service)
            is ShizukuUnavailable -> str(R.string.please_install_and_start_shizuku)
            is ForegroundServiceFailed -> str(R.string.background_service_failed_please_restart)
            is NativeLibraryError -> str(R.string.system_library_error_the_device)
            is XposedFrameworkError -> str(R.string.xposed_error_switching_method)
            is UnsupportedContentType -> str(R.string.this_content_type_is_not)
            is TimingOptimizationFailed -> str(R.string.timing_optimization_failed_using_defaults)
            is MaxRetriesExceeded -> str(R.string.failed_after_several_attempts, operation)
            is PollingError -> str(R.string.polling_error, operation)
            is NoMonitoringMethodAvailable -> str(R.string.no_monitoring_method_is_available)
            is MonitoringMethodUnavailable -> str(R.string.monitoring_method_is_not_available, methodName)
            is MonitoringMethodFailed -> str(R.string.monitoring_method_failed_to_start, methodName)
            is AllMonitoringMethodsFailed -> str(R.string.all_monitoring_methods_failed)
            is UnknownError -> str(R.string.something_went_wrong_please_try)
        }
    }
}