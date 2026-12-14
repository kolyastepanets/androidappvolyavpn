package com.volya.vpn.data.api

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Locale

class ApiHeadersInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setup() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    private fun send(locale: Locale) {
        server.enqueue(MockResponse().setBody("{}"))
        OkHttpClient.Builder()
            .addInterceptor(ApiHeadersInterceptor { locale })
            .build()
            .newCall(Request.Builder().url(server.url("/api/v1/me")).build())
            .execute()
            .close()
    }

    @Test
    fun `sends the phone language and asks for JSON`() {
        send(Locale.forLanguageTag("uk-UA"))

        val request = server.takeRequest()
        assertEquals("uk-UA", request.getHeader("Accept-Language"))
        assertEquals("application/json", request.getHeader("Accept"))
    }

    @Test
    fun `follows the current locale on every request`() {
        send(Locale.forLanguageTag("ru-RU"))

        assertEquals("ru-RU", server.takeRequest().getHeader("Accept-Language"))
    }
}
