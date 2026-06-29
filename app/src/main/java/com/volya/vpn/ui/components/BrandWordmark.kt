package com.volya.vpn.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.volya.vpn.ui.theme.VolyaIndigo

/** The "VolyaVPN" wordmark, shared so the login and home screens render it identically. */
@Composable
fun BrandWordmark() {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = VolyaIndigo)) { append("Volya") }
            withStyle(SpanStyle(color = Color.White)) { append("VPN") }
        },
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    )
}
