package com.siw.clipboardsync.utils

import android.content.Context
import androidx.annotation.StringRes

/**
 * Localized strings for code that has no Context at hand (models, parsers,
 * repositories). Initialized by the Application; follows the system language.
 */
object Strings {
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun get(@StringRes id: Int, vararg args: Any?): String =
        if (args.isEmpty()) appContext.getString(id) else appContext.getString(id, *args)
}

fun str(@StringRes id: Int, vararg args: Any?): String = Strings.get(id, *args)
