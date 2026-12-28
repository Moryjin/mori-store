package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.security.MoriSecurityPolicy
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared hardened OkHttp client factory enforcing HTTPS-only across EVERY network hop,
 * including HTTP redirects, and disabling HTTPS -> HTTP downgrades.
 */
object MoriTrustedHttp {
    fun newClient(connectTimeoutSec: Long = 20L, readTimeoutSec: Long = 60L): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .addNetworkInterceptor { chain ->
                val url = chain.request().url.toString()
                if (!MoriSecurityPolicy.isSafeHttpsUrl(url)) {
                    throw IOException("تم حظر تحويل غير مشفّر أو غير صالح: $url")
                }
                chain.proceed(chain.request())
            }
            .build()
}
