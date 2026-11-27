package com.volya.vpn.tunnel

import com.volya.vpn.data.api.dto.TransportDto
import com.volya.vpn.data.api.dto.VpnSessionDto

sealed interface ConnectRoute {
    val transportName: String

    data object Direct : ConnectRoute {
        override val transportName = "direct"
    }

    data class Wss(val transport: TransportDto, val isFallback: Boolean) : ConnectRoute {
        override val transportName = "wss"
    }
}

data class ConnectStats(val transport: String, val attempts: Int)

internal fun planConnectRoutes(session: VpnSessionDto): List<ConnectRoute> {
    session.transport?.takeIf { it.isWss }?.let { forced ->
        return List(FORCED_WSS_ATTEMPTS) { ConnectRoute.Wss(forced, isFallback = false) }
    }
    session.fallbackTransport?.takeIf { it.isWss }?.let { fallback ->
        return List<ConnectRoute>(DIRECT_ATTEMPTS_BEFORE_FALLBACK) { ConnectRoute.Direct } +
            ConnectRoute.Wss(fallback, isFallback = true)
    }
    return List(DIRECT_ATTEMPTS) { ConnectRoute.Direct }
}

private const val FORCED_WSS_ATTEMPTS = 2
private const val DIRECT_ATTEMPTS_BEFORE_FALLBACK = 2
private const val DIRECT_ATTEMPTS = 3
