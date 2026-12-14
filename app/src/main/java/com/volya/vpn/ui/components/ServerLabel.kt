package com.volya.vpn.ui.components

import android.content.Context
import com.volya.vpn.R
import com.volya.vpn.data.api.dto.ServerDto

fun ServerDto.localizedName(context: Context): String = when (name) {
    "Ukraine" -> context.getString(R.string.country_ukraine)
    "USA" -> context.getString(R.string.country_usa)
    else -> name
}

fun ServerDto.label(context: Context): String = "$flagEmoji ${localizedName(context)}"
