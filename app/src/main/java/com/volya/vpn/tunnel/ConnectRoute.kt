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

    data class Relay(val endpoint: String) : ConnectRoute {
        override val transportName = "relay"
    }
}

data class ConnectStats(val transport: String, val attempts: Int)

internal fun planConnectRoutes(session: VpnSessionDto): List<ConnectRoute> {
    session.transport?.takeIf { it.isWss }?.let { forced ->
        return List(FORCED_WSS_ATTEMPTS) { ConnectRoute.Wss(forced, isFallback = false) }
    }
    val wss = session.fallbackTransport?.takeIf { it.isWss }?.let { ConnectRoute.Wss(it, isFallback = true) }
    val relay = session.relayEndpoint?.takeIf { it.isNotBlank() }?.let { ConnectRoute.Relay(it) }
    if (relay == null) {
        wss?.let { return if (session.fallbackFirst) listOf(it, ConnectRoute.Direct) else listOf(ConnectRoute.Direct, it) }
        return List(DIRECT_ATTEMPTS) { ConnectRoute.Direct }
    }
    return when {
        session.relayFirst -> listOfNotNull(relay, ConnectRoute.Direct, wss)
        wss != null && session.fallbackFirst -> listOf(wss, ConnectRoute.Direct, relay)
        else -> listOf(ConnectRoute.Direct, relay, wss ?: ConnectRoute.Direct)
    }
}

internal fun handshakeTimeoutMs(routes: List<ConnectRoute>, index: Int): Long =
    if (routes[index] is ConnectRoute.Direct && routes.getOrNull(index + 1) is ConnectRoute.Relay) {
        DIRECT_BEFORE_RELAY_TIMEOUT_MS
    } else {
        HANDSHAKE_TIMEOUT_MS
    }

internal const val HANDSHAKE_TIMEOUT_MS = 12_000L
internal const val DIRECT_BEFORE_RELAY_TIMEOUT_MS = 7_000L
private const val FORCED_WSS_ATTEMPTS = 2
private const val DIRECT_ATTEMPTS = 3
