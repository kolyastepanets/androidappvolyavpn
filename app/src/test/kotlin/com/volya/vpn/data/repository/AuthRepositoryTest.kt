package com.volya.vpn.data.repository

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.local.TokenStore
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuthRepositoryTest {

    private lateinit var api: VolyaApi
    private lateinit var tokenStore: TokenStore
    private lateinit var repository: AuthRepository

    @Before
    fun setup() {
        api = mockk()
        tokenStore = mockk()
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        repository = AuthRepository(api, tokenStore, moshi, mockk<Context>(relaxed = true))
    }

    @Test
    fun `isLoggedIn returns true when token exists`() {
        every { tokenStore.isLoggedIn() } returns true
        assertTrue(repository.isLoggedIn())
    }

    @Test
    fun `isLoggedIn returns false when token does not exist`() {
        every { tokenStore.isLoggedIn() } returns false
        assertFalse(repository.isLoggedIn())
    }
}
