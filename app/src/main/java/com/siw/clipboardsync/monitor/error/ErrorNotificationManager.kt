package com.siw.clipboardsync.monitor.error

import com.siw.clipboardsync.utils.str
import com.siw.clipboardsync.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.siw.clipboardsync.MainActivity
import com.siw.clipboardsync.monitor.model.MonitoringMethod
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ErrorNotificationManager @Inject constructor(
    private val context: Context
) {
    private val notificationManager = NotificationManagerCompat.from(context)
    
    companion object {
        private const val CHANNEL_ID_ERROR = "clipboard_error_channel"
        private const val CHANNEL_ID_RECOVERY = "clipboard_recovery_channel"
        private const val NOTIFICATION_ID_ERROR = 1001
        private const val NOTIFICATION_ID_RECOVERY = 1002
        private const val NOTIFICATION_ID_PERMISSION = 1003
    }
    
    init {
        createNotificationChannels()
    }
    
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val errorChannel = NotificationChannel(
                CHANNEL_ID_ERROR,
                str(R.string.monitoring_errors),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = str(R.string.clipboard_monitoring_errors)
                enableVibration(true)
            }
            
            val recoveryChannel = NotificationChannel(
                CHANNEL_ID_RECOVERY,
                str(R.string.monitoring_recovery),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = str(R.string.clipboard_monitoring_recovery_status)
            }
            
            val systemNotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            systemNotificationManager.createNotificationChannel(errorChannel)
            systemNotificationManager.createNotificationChannel(recoveryChannel)
        }
    }
    
    fun showRootAccessLostNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(str(R.string.root_access_lost))
            .setContentText(str(R.string.switched_to_another_monitoring_method))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.root_access_was_lost_monitoring)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_preferences,
                str(R.string.open_settings),
                pendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showAccessibilityPermissionNeeded() {
        val settingsIntent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            context, 0, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(str(R.string.accessibility_permission_required))
            .setContentText(str(R.string.enable_the_accessibility_service))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.tap_to_open_accessibility_settings)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(settingsPendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_preferences,
                str(R.string.open_accessibility_settings),
                settingsPendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_PERMISSION, notification)
    }
    
    fun showNotificationPermissionNeeded() {
        val settingsIntent = Intent().apply {
            action = Settings.ACTION_APP_NOTIFICATION_SETTINGS
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val settingsPendingIntent = PendingIntent.getActivity(
            context, 0, settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(str(R.string.notification_permission_required))
            .setContentText(str(R.string.enable_notifications_to_see_status))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.tap_to_open_notification_settings)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(settingsPendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_preferences,
                str(R.string.open_notification_settings),
                settingsPendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_PERMISSION, notification)
    }
    
    fun showForegroundServicePermissionNeeded() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(str(R.string.foreground_service_permission_required))
            .setContentText(str(R.string.needed_for_background_monitoring))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.the_foreground_service_permission_keeps)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_PERMISSION, notification)
    }
    
    fun showSystemHookFailedNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.system_hook_failed))
            .setContentText(str(R.string.switched_to_another_monitoring_method))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.system_hooks_could_not_start)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showContentTooLargeNotification(contentSize: Long, maxSize: Long) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val contentSizeMB = contentSize / (1024 * 1024)
        val maxSizeMB = maxSize / (1024 * 1024)
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.content_too_large))
            .setContentText(str(R.string.size_mb_limit_mb, contentSizeMB, maxSizeMB))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.the_content_mb_exceeds_the, contentSizeMB, maxSizeMB)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showUnknownErrorNotification(errorMessage: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.monitoring_error))
            .setContentText(str(R.string.something_went_wrong))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.monitoring_error_trying_to_recover, errorMessage)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showNoFallbackAvailableNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.monitoring_unavailable))
            .setContentText(str(R.string.no_monitoring_method_available))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.all_methods_failed_check_permissions)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_revert,
                str(R.string.open_app),
                pendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showRecoverySuccessNotification(method: MonitoringMethod) {
        val methodName = when (method) {
            MonitoringMethod.XPOSED_HOOKS -> str(R.string.xposed)
            MonitoringMethod.SHIZUKU -> "Shizuku"
            MonitoringMethod.FOREGROUND_SYNC -> str(R.string.foreground_sync)
        }
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_RECOVERY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(str(R.string.monitoring_recovered))
            .setContentText(str(R.string.now_using, methodName))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.monitoring_restored_using, methodName)))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_RECOVERY, notification)
    }
    
    /**
     * Shows notification for persistent failures.
     * Requirements: 10.3
     */
    fun showPersistentFailureNotification(
        errorCount: Int,
        lastError: com.siw.clipboardsync.monitor.model.ClipboardError,
        lastMethod: MonitoringMethod
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val methodName = when (lastMethod) {
            MonitoringMethod.XPOSED_HOOKS -> str(R.string.xposed)
            MonitoringMethod.SHIZUKU -> "Shizuku"
            MonitoringMethod.FOREGROUND_SYNC -> str(R.string.foreground_sync)
        }
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.repeated_monitoring_errors))
            .setContentText(str(R.string.errors_in_a_row, errorCount))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.errors_in_a_row_using, errorCount, methodName, lastError.getUserFriendlyMessage())))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_revert,
                str(R.string.open_app),
                pendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun showRecoveryFailedNotification() {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(str(R.string.recovery_failed))
            .setContentText(str(R.string.unable_to_restore_monitoring))
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText(str(R.string.please_restart_the_service_or)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .addAction(
                android.R.drawable.ic_menu_revert,
                str(R.string.open_app),
                pendingIntent
            )
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_ERROR, notification)
    }
    
    fun requestNotificationPermission() {
        // This would typically trigger a permission request dialog
        // Implementation depends on the UI framework being used
    }
    
    fun clearAllNotifications() {
        notificationManager.cancel(NOTIFICATION_ID_ERROR)
        notificationManager.cancel(NOTIFICATION_ID_RECOVERY)
        notificationManager.cancel(NOTIFICATION_ID_PERMISSION)
    }
}