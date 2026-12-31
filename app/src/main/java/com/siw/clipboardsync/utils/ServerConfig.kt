package com.siw.clipboardsync.utils

import android.content.Context
import android.content.SharedPreferences
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The server this app talks to. Changeable on the login screen. */
object ServerConfig {
    const val DEFAULT_URL = "https://csyncloud.com"
    private const val KEY = "url"
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE)
    }

    val url: String get() = prefs?.getString(KEY, null) ?: DEFAULT_URL

    val webSocketUrl: String get() = url.replaceFirst("https://", "wss://")

    /**
     * Returns the address in canonical form, or null if it is not usable.
     * Only HTTPS is accepted because Android blocks cleartext traffic.
     */
    fun normalize(input: String): String? {
        val text = input.trim().trimEnd('/')
        if (text.isEmpty()) return DEFAULT_URL
        val parsed = (if ("://" in text) text else "https://$text").toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps || parsed.encodedPath != "/" || parsed.query != null || parsed.username.isNotEmpty()) return null
        return parsed.toString().trimEnd('/')
    }

    fun save(url: String) {
        prefs?.edit()?.putString(KEY, url)?.apply()
    }
}
