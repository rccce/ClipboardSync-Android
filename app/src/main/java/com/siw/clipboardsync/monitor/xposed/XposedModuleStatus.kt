package com.siw.clipboardsync.monitor.xposed

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Asks the module running in the system framework whether it is active.
 *
 * LSPosed never lists a module in its own scope, so the app cannot hook itself.
 * Instead [ClipboardHookEntry] registers a receiver inside system_server that
 * answers this ordered broadcast.
 */
object XposedModuleStatus {
    const val ACTION_PING = "com.siw.clipboardsync.XPOSED_PING"
    const val RESULT_ACTIVE = Activity.RESULT_FIRST_USER

    @Volatile
    private var active = false

    /** Result of the last [refresh]. */
    fun isActive(): Boolean = active

    suspend fun refresh(context: Context): Boolean {
        active = withTimeoutOrNull(2000) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                val reply = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (continuation.isActive) continuation.resume(resultCode == RESULT_ACTIVE)
                    }
                }
                context.sendOrderedBroadcast(
                    Intent(ACTION_PING).setPackage("android"),
                    null, reply, null, Activity.RESULT_CANCELED, null, null
                )
            }
        } ?: false
        return active
    }
}
