package com.volya.vpn.ui.components

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private const val BYTES_PER_GIGABYTE = 1_073_741_824.0

fun formatGigabytes(bytes: Long, locale: Locale = Locale.getDefault()): String =
    DecimalFormat("0.#", DecimalFormatSymbols(locale)).format(bytes / BYTES_PER_GIGABYTE)
