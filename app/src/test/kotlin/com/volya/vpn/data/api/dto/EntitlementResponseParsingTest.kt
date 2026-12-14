package com.volya.vpn.data.api.dto

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EntitlementResponseParsingTest {

    private val adapter = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        .adapter(EntitlementResponse::class.java)

    @Test
    fun `free plan carries this month's usage`() {
        val entitlement = adapter.fromJson(
            """{"subscribed": false, "plan": "free", "free": {"used_bytes": 3435973837, "cap_bytes": 10737418240},
               "subscription": null}"""
        )!!

        assertFalse(entitlement.subscribed)
        assertEquals("free", entitlement.plan)
        assertEquals(3_435_973_837L, entitlement.free!!.usedBytes)
        assertEquals(10_737_418_240L, entitlement.free!!.capBytes)
    }

    @Test
    fun `older backends without plan still parse`() {
        val entitlement = adapter.fromJson("""{"subscribed": true, "subscription": null}""")!!

        assertNull(entitlement.plan)
        assertNull(entitlement.free)
    }
}
