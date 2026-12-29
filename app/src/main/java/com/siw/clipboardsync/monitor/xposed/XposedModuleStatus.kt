package com.siw.clipboardsync.monitor.xposed

/**
 * Tells the app whether the LSPosed module is enabled.
 *
 * [ClipboardHookEntry] replaces [isActive] with `true` inside our own process,
 * so the app must be ticked in the module scope (see xposed_scope).
 */
object XposedModuleStatus {
    @JvmStatic
    fun isActive(): Boolean = false
}
