package com.volya.vpn.data.api

import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale

class ApiHeadersInterceptor(
    private val locale: () -> Locale = { Locale.getDefault() }
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("Accept", "application/json")
            .header("Accept-Language", locale().toLanguageTag())
            .build()
        return chain.proceed(request)
    }
}
