package com.volya.vpn.tunnel

import java.net.HttpURLConnection

internal sealed interface PlanCheck {
    data class Answered(val subscribed: Boolean) : PlanCheck
    data class Failed(val httpCode: Int?) : PlanCheck
}

internal enum class Recovery { FRESH_SESSION, DISCONNECT, RESTORE }

internal fun recoveryAfterFailedReconnect(check: PlanCheck): Recovery = when (check) {
    is PlanCheck.Answered -> if (check.subscribed) Recovery.FRESH_SESSION else Recovery.DISCONNECT
    is PlanCheck.Failed -> if (check.httpCode == HttpURLConnection.HTTP_UNAUTHORIZED) Recovery.DISCONNECT else Recovery.RESTORE
}

internal fun recoveryAfterSessionError(httpCode: Int?): Recovery = when (httpCode) {
    HttpURLConnection.HTTP_UNAUTHORIZED,
    HttpURLConnection.HTTP_PAYMENT_REQUIRED,
    HttpURLConnection.HTTP_FORBIDDEN,
    HttpURLConnection.HTTP_NOT_FOUND -> Recovery.DISCONNECT
    else -> Recovery.RESTORE
}
