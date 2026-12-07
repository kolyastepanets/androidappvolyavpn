package com.volya.vpn.data.api

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.io.IOException

class ApiFailoverInterceptorTest {

    private lateinit var primary: MockWebServer
    private lateinit var secondary: MockWebServer
    private lateinit var hosts: ApiHosts
    private lateinit var client: OkHttpClient

    @Before
    fun setup() {
        primary = MockWebServer().apply { start() }
        secondary = MockWebServer().apply { start() }
        hosts = ApiHosts(listOf(primary.url("/").toString(), secondary.url("/").toString()))
        client = OkHttpClient.Builder().addInterceptor(ApiFailoverInterceptor(hosts)).build()
    }

    @After
    fun teardown() {
        runCatching { primary.shutdown() }
        runCatching { secondary.shutdown() }
    }

    private fun get(path: String = "/api/v1/me"): String =
        client.newCall(Request.Builder().url(hosts.all.first().resolve(path)!!).build())
            .execute()
            .use { it.body!!.string() }

    @Test
    fun `uses the primary host while it answers`() {
        primary.enqueue(MockResponse().setBody("primary"))

        assertEquals("primary", get())
        assertEquals(0, secondary.requestCount)
    }

    @Test
    fun `falls over to the next host and sticks to it`() {
        primary.shutdown()
        secondary.enqueue(MockResponse().setBody("first"))
        secondary.enqueue(MockResponse().setBody("second"))

        assertEquals("first", get())
        assertEquals(hosts.all[1], hosts.current())
        assertEquals("second", get("/api/v1/servers"))
        secondary.takeRequest()
        assertEquals("/api/v1/servers", secondary.takeRequest().path)
    }

    @Test
    fun `a cloudflare challenge counts as a failed host`() {
        primary.enqueue(MockResponse().setResponseCode(403).setHeader("cf-mitigated", "challenge"))
        secondary.enqueue(MockResponse().setBody("secondary"))

        assertEquals("secondary", get())
    }

    @Test
    fun `an http error from a reachable host is returned as is`() {
        primary.enqueue(MockResponse().setResponseCode(401).setBody("nope"))

        assertEquals("nope", get())
        assertEquals(0, secondary.requestCount)
    }

    @Test
    fun `requests to other hosts are not rewritten`() {
        val other = MockWebServer().apply { start() }
        other.enqueue(MockResponse().setBody("other"))

        val body = client.newCall(Request.Builder().url(other.url("/x")).build()).execute().use { it.body!!.string() }

        assertEquals("other", body)
        assertEquals(0, primary.requestCount)
        other.shutdown()
    }

    @Test
    fun `throws when every host is unreachable`() {
        primary.shutdown()
        secondary.shutdown()

        assertThrows(IOException::class.java) { get() }
    }
}
