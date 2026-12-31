package com.siw.clipboardsync.data.network

import com.siw.clipboardsync.utils.ServerConfig
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Retrofit is built once with the default address; this sends its requests to the
 * configured server instead. Other hosts, such as file storage, are left alone.
 */
class ServerUrlInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val default = ServerConfig.DEFAULT_URL.toHttpUrl()
        if (request.url.host != default.host || request.url.port != default.port) {
            return chain.proceed(request)
        }
        val server = ServerConfig.url.toHttpUrl()
        val url = request.url.newBuilder().scheme(server.scheme).host(server.host).port(server.port).build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}
