package com.volya.vpn.data.api

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class ApiFailoverInterceptor(private val hosts: ApiHosts) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!hosts.owns(request.url)) return chain.proceed(request)

        var lastError: IOException? = null
        for (base in hosts.inTryOrder()) {
            val attempt = request.newBuilder().url(hosts.rebase(request.url, base)).build()
            try {
                val response = chain.proceed(attempt)
                if (response.header(CLOUDFLARE_MITIGATED) == null) {
                    hosts.markWorking(base)
                    return response
                }
                response.close()
                lastError = IOException("${base.host} answered with a Cloudflare challenge")
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e
                lastError = e
            }
        }
        throw lastError!!
    }

    private companion object {
        const val CLOUDFLARE_MITIGATED = "cf-mitigated"
    }
}
