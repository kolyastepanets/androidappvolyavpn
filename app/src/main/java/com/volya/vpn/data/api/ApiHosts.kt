package com.volya.vpn.data.api

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.concurrent.atomic.AtomicReference

class ApiHosts(baseUrls: List<String>) {

    val all: List<HttpUrl> = baseUrls.map { it.toHttpUrl() }

    init {
        require(all.isNotEmpty()) { "at least one API base URL is required" }
    }

    private val preferred = AtomicReference(all.first())

    fun current(): HttpUrl = preferred.get()

    fun inTryOrder(): List<HttpUrl> {
        val first = current()
        return listOf(first) + all.filter { it != first }
    }

    fun markWorking(base: HttpUrl) {
        preferred.set(base)
    }

    fun owns(url: HttpUrl): Boolean = all.any { it.sameOrigin(url) }

    fun rebase(url: HttpUrl, base: HttpUrl): HttpUrl =
        url.newBuilder().scheme(base.scheme).host(base.host).port(base.port).build()

    private fun HttpUrl.sameOrigin(other: HttpUrl): Boolean =
        scheme == other.scheme && host == other.host && port == other.port
}
