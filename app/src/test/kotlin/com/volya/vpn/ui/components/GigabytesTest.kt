package com.volya.vpn.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GigabytesTest {

    private val gib = 1_073_741_824L

    @Test
    fun `whole gigabytes have no decimals`() {
        assertEquals("10", formatGigabytes(10 * gib, Locale.US))
    }

    @Test
    fun `fractions are rounded to one decimal`() {
        assertEquals("3.2", formatGigabytes((3.2 * gib).toLong(), Locale.US))
        assertEquals("0", formatGigabytes(0, Locale.US))
    }

    @Test
    fun `the decimal separator follows the locale`() {
        assertEquals("3,2", formatGigabytes((3.2 * gib).toLong(), Locale.forLanguageTag("uk")))
    }
}
