package com.moryjin.moristore.core.data

import com.moryjin.moristore.core.security.MoriSecurityPolicy
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared hardened OkHttp client factory enforcing HTTPS-only across EVERY network hop,
 * including HTTP redirects, and disabling HTTPS -> HTTP downgrades.
 */
object MoriTrustedHttp {
    fun newClient(connectTimeoutSec: Long = 20L, readTimeoutSec: Long = 60L): OkHttpClient =
        baseBuilder(connectTimeoutSec, readTimeoutSec).build()

    /**
     * High-throughput client tuned for parallel HTTP Range APK downloads:
     * - Forces HTTP/1.1 sockets so parallel Range workers open independent TCP streams
     *   (overcoming single-connection BDP/throttling on high-RTT GitHub Release CDNs).
     * - Raises per-host concurrency to 8 with connection pooling.
     * - Preserves the exact same HTTPS-only redirect NetworkInterceptor.
     */
    fun newDownloadClient(connectTimeoutSec: Long = 20L, readTimeoutSec: Long = 90L): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 8
        }
        return baseBuilder(connectTimeoutSec, readTimeoutSec)
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun baseBuilder(connectTimeoutSec: Long, readTimeoutSec: Long): OkHttpClient.Builder =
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
}
