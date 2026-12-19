package com.volya.vpn.tunnel

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.TransportDto
import com.volya.vpn.data.api.dto.VpnSessionRequest
import com.volya.vpn.data.api.dto.VpnSessionDto
import com.volya.vpn.data.local.WgKeyStore
import com.volya.vpn.data.telemetry.ConnectReporter
import org.amnezia.awg.backend.Backend
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.Config
import org.amnezia.awg.crypto.Key
import org.amnezia.awg.crypto.KeyPair
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.BufferedReader
import java.io.StringReader
import javax.inject.Inject
import javax.inject.Singleton

enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

/**
 * The local tunnel interface came up but no WireGuard handshake completed in time,
 * so the server is effectively unreachable — it's down, the endpoint is wrong, or
 * the network is dropping WireGuard traffic (DPI). Thrown instead of reporting a
 * fake "Connected" with no internet.
 */
class HandshakeTimeoutException(cause: Throwable? = null) : Exception(
    "Couldn't reach the VPN server. Your network may be blocking the connection.",
    cause
)

/**
 * The tunnel handshaked but couldn't carry data at a usable rate — the exit is being
 * throttled from this network (typical of destination-IP throttling of foreign exits,
 * e.g. TSPU in occupied territory). Distinct from [HandshakeTimeoutException] so the
 * UI can suggest a different location instead of reporting a generic failure.
 * [serverName] is the exit that failed the probe.
 */
class ExitUnreachableException(val serverName: String) : Exception(
    "This location isn't carrying traffic from your network right now."
)

class TunnelConnectException(
    val stats: ConnectStats,
    override val cause: Exception
) : Exception(cause.message, cause)

@Singleton
class TunnelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val wgKeyStore: WgKeyStore,
    private val wstunnel: WstunnelClient,
    private val healthProbe: TunnelHealthProbe,
    private val connectReporter: ConnectReporter,
    private val api: VolyaApi
) {
    private val backend: Backend by lazy { GoBackend(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var tunnel: VolyaTunnel? = null
    @Volatile private var activeRoute: ConnectRoute = ConnectRoute.Direct
    @Volatile private var watchdog: Job? = null
    private var currentKeyPair: KeyPair? = null

    private val _state = MutableStateFlow(VpnState.DISCONNECTED)
    val state: StateFlow<VpnState> = _state

    private val _connectedServer = MutableStateFlow<String?>(null)
    val connectedServer: StateFlow<String?> = _connectedServer

    // Reuse the device's stored keypair so the backend sees one peer per device,
    // instead of allocating a new IP on every connect.
    fun getOrCreateKeyPair(): KeyPair {
        currentKeyPair?.let { return it }

        val keyPair = wgKeyStore.getPrivateKey()
            ?.let { KeyPair(Key.fromBase64(it)) }
            ?: KeyPair().also { wgKeyStore.savePrivateKey(it.privateKey.toBase64()) }

        currentKeyPair = keyPair
        return keyPair
    }

    fun getPublicKey(): String {
        return getOrCreateKeyPair().publicKey.toBase64()
    }

    fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}"

    suspend fun connect(session: VpnSessionDto, serverName: String, serverId: Long): ConnectStats {
        val stats = establish(session, serverName)
        startWatchdog(session, serverName, serverId)
        return stats
    }

    private suspend fun establish(session: VpnSessionDto, serverName: String): ConnectStats {
        _state.value = VpnState.CONNECTING

        // Constructed up front so the catch block can tear it down; its constructor
        // can't throw. Config parsing can, so it stays inside the try.
        val newTunnel = VolyaTunnel(TUNNEL_NAME, ::onTunnelStateChange)
        val routes = planConnectRoutes(session)
        var route = routes.first()
        var attempts = 0

        try {
            val privateKey = getOrCreateKeyPair().privateKey

            var timeout: HandshakeTimeoutException? = null
            for ((index, next) in routes.withIndex()) {
                if (index > 0) tearDownBeforeRetry(newTunnel)
                route = next
                attempts = index + 1
                timeout = attemptHandshake(newTunnel, privateKey, session, next, handshakeTimeoutMs(routes, index))
                if (timeout == null) break
            }
            timeout?.let { throw it }

            // A handshake only proves the server answered — not that the tunnel can
            // move data. Some networks (e.g. TSPU throttling foreign exits by
            // destination IP) let the handshake through, then choke the tunnel to a
            // few KB/s. Probe real throughput before claiming CONNECTED, so a throttled
            // exit surfaces as ExitUnreachableException (→ "try another location")
            // instead of a "Connected" tunnel that loads nothing. The probe runs while
            // the tunnel is UP, so on a direct route its request goes through the tunnel
            // being tested; on a wss route this app is excluded from the tunnel, so it doesn't.
            if (!healthProbe.isExitUsable()) {
                throw ExitUnreachableException(serverName)
            }

            tunnel = newTunnel
            activeRoute = route
            _connectedServer.value = serverName
            _state.value = VpnState.CONNECTED
            return ConnectStats(route.transportName, attempts)
        } catch (e: Exception) {
            // Tear the half-open tunnel back down so we don't leave a dead interface up,
            // and kill the wstunnel process so it doesn't linger after a failed connect.
            runCatching {
                withContext(NonCancellable + Dispatchers.IO) { backend.setState(newTunnel, Tunnel.State.DOWN, null) }
            }
            runCatching { withContext(NonCancellable + Dispatchers.IO) { wstunnel.stop() } }
            tunnel = null
            _connectedServer.value = null
            _state.value = VpnState.DISCONNECTED
            if (e is CancellationException) throw e
            throw TunnelConnectException(ConnectStats(route.transportName, attempts), e)
        }
    }

    private suspend fun attemptHandshake(
        tunnel: Tunnel,
        privateKey: Key,
        session: VpnSessionDto,
        route: ConnectRoute,
        timeoutMs: Long
    ): HandshakeTimeoutException? {
        return try {
            bringUp(tunnel, privateKey, session, route)

            // Bringing the local TUN interface UP always "succeeds" — it says nothing
            // about whether we can actually reach the server. Wait for a real handshake
            // before claiming CONNECTED, so a blackholed tunnel (server down, wrong
            // endpoint, or DPI dropping WireGuard) surfaces as a failure instead of a
            // fake "Connected" with no internet.
            awaitHandshake(tunnel, timeoutMs)
            null
        } catch (e: HandshakeTimeoutException) {
            e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((route is ConnectRoute.Wss && route.isFallback) || route is ConnectRoute.Relay) {
                return HandshakeTimeoutException(e)
            }
            throw e
        }
    }

    private suspend fun bringUp(tunnel: Tunnel, privateKey: Key, session: VpnSessionDto, route: ConnectRoute) {
        val wss = (route as? ConnectRoute.Wss)?.transport
        val config = buildConfig(privateKey, session, wss, (route as? ConnectRoute.Relay)?.endpoint)

        // For a wss route the awg Endpoint is 127.0.0.1:<localPort>, so the local
        // wstunnel client must be listening BEFORE the tunnel comes up or the first
        // handshake packets hit a closed port. Blocks until its listener is ready.
        wss?.let { withContext(Dispatchers.IO) { wstunnel.start(it) } }

        // setState resolves the endpoint hostname and blocks — must run off the main thread.
        withContext(Dispatchers.IO) {
            backend.setState(tunnel, Tunnel.State.UP, config)
        }
    }

    private fun startWatchdog(initial: VpnSessionDto, serverName: String, serverId: Long) {
        watchdog?.cancel()
        watchdog = scope.launch {
            val detector = StallDetector()
            var session = initial
            while (isActive) {
                delay(STALL_POLL_INTERVAL_MS)
                val current = tunnel ?: break
                val latest = latestHandshakeMillis(current)
                val now = System.currentTimeMillis()
                if (!detector.shouldReconnect(latest, now, SystemClock.elapsedRealtime())) continue
                try {
                    session = reconnect(current, session, serverName, serverId, if (latest > 0) now - latest else null)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    markDisconnected()
                    break
                }
            }
        }
    }

    private fun latestHandshakeMillis(tunnel: Tunnel): Long {
        val stats = backend.getStatistics(tunnel)
        return stats.peers().maxOfOrNull { stats.peer(it)?.latestHandshakeEpochMillis ?: 0L } ?: 0L
    }

    private suspend fun reconnect(
        stale: VolyaTunnel,
        session: VpnSessionDto,
        serverName: String,
        serverId: Long,
        silentMs: Long?
    ): VpnSessionDto {
        val route = activeRoute
        tunnel = null
        _state.value = VpnState.CONNECTING
        tearDownBeforeRetry(stale)

        val note = "auto-reconnect: " + (silentMs?.let { "no handshake for ${it / 1000}s" } ?: "no handshake since the tunnel came up")
        val report = connectReporter.begin(session.peerId)
        try {
            connectReporter.connected(report, establish(session, serverName), note)
            return session
        } catch (e: TunnelConnectException) {
            _state.value = VpnState.CONNECTING
            connectReporter.failed(report, e, note)
        }

        return when (recoveryAfterFailedReconnect(checkPlan())) {
            Recovery.FRESH_SESSION -> reconnectWithFreshSession(session, serverName, serverId, route)
            Recovery.DISCONNECT -> {
                markDisconnected()
                session
            }
            Recovery.RESTORE -> {
                delay(RETRY_TEARDOWN_DELAY_MS)
                restore(session, serverName, route)
                session
            }
        }
    }

    private suspend fun checkPlan(): PlanCheck =
        try {
            PlanCheck.Answered(subscribed = api.me().subscribed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            PlanCheck.Failed(httpCode = (e as? HttpException)?.code())
        }

    private suspend fun reconnectWithFreshSession(
        cached: VpnSessionDto,
        serverName: String,
        serverId: Long,
        route: ConnectRoute
    ): VpnSessionDto {
        val fresh = try {
            api.createVpnSession(VpnSessionRequest(serverId, deviceName(), getPublicKey())).vpnSession
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (recoveryAfterSessionError((e as? HttpException)?.code()) == Recovery.DISCONNECT) {
                markDisconnected()
            } else {
                delay(RETRY_TEARDOWN_DELAY_MS)
                restore(cached, serverName, route)
            }
            return cached
        }

        delay(RETRY_TEARDOWN_DELAY_MS)
        val note = "auto-reconnect: new session"
        val report = connectReporter.begin(fresh.peerId)
        try {
            connectReporter.connected(report, establish(fresh, serverName), note)
        } catch (e: TunnelConnectException) {
            _state.value = VpnState.CONNECTING
            connectReporter.failed(report, e, note)
            delay(RETRY_TEARDOWN_DELAY_MS)
            restore(fresh, serverName, route)
        }
        return fresh
    }

    private suspend fun restore(session: VpnSessionDto, serverName: String, route: ConnectRoute) {
        val restored = VolyaTunnel(TUNNEL_NAME, ::onTunnelStateChange)
        try {
            bringUp(restored, getOrCreateKeyPair().privateKey, session, route)
        } catch (e: Exception) {
            runCatching {
                withContext(NonCancellable + Dispatchers.IO) {
                    backend.setState(restored, Tunnel.State.DOWN, null)
                    wstunnel.stop()
                }
            }
            if (e is CancellationException) throw e
            markDisconnected()
            return
        }
        tunnel = restored
        activeRoute = route
        _connectedServer.value = serverName
        _state.value = VpnState.CONNECTED
    }

    private fun onTunnelStateChange(changed: VolyaTunnel, newState: Tunnel.State) {
        if (newState != Tunnel.State.DOWN || changed !== tunnel) return
        tunnel = null
        watchdog?.cancel()
        watchdog = null
        scope.launch { runCatching { wstunnel.stop() } }
        markDisconnected()
    }

    private fun markDisconnected() {
        _connectedServer.value = null
        _state.value = VpnState.DISCONNECTED
    }

    private suspend fun tearDownBeforeRetry(tunnel: Tunnel) {
        withContext(Dispatchers.IO) {
            backend.setState(tunnel, Tunnel.State.DOWN, null)
            wstunnel.stop()
        }
        delay(RETRY_TEARDOWN_DELAY_MS)
    }

    /**
     * Polls the backend until a peer reports a completed handshake, or throws
     * [HandshakeTimeoutException] after [timeoutMs]. The handshake is the
     * first thing that requires the server to actually answer, so it's our earliest
     * reliable proof the tunnel can carry traffic.
     */
    private suspend fun awaitHandshake(tunnel: Tunnel, timeoutMs: Long) {
        withContext(Dispatchers.IO) {
            var waited = 0L
            while (waited < timeoutMs) {
                val stats = backend.getStatistics(tunnel)
                val handshaken = stats.peers().any { key ->
                    (stats.peer(key)?.latestHandshakeEpochMillis ?: 0L) > 0L
                }
                if (handshaken) return@withContext
                delay(HANDSHAKE_POLL_INTERVAL_MS)
                waited += HANDSHAKE_POLL_INTERVAL_MS
            }
            throw HandshakeTimeoutException()
        }
    }

    suspend fun disconnect() {
        watchdog?.cancelAndJoin()
        watchdog = null
        val current = tunnel
        tunnel = null
        try {
            current?.let {
                withContext(Dispatchers.IO) {
                    backend.setState(it, Tunnel.State.DOWN, null)
                }
            }
        } finally {
            // Always stop wstunnel (no-op if it wasn't running) so a wss disconnect
            // doesn't leave the child process holding the local UDP port.
            runCatching { withContext(Dispatchers.IO) { wstunnel.stop() } }
            markDisconnected()
        }
    }

    /**
     * Builds the tunnel config from a wg-quick-style text blob and parses it with the
     * AmneziaWG parser. We go via text rather than the builder setters so the
     * obfuscation keys (Jc/Jmin/.../H4) are expressed in their canonical config form —
     * AmneziaWG's stable public contract — and are only emitted for obfuscated servers,
     * keeping plain-WireGuard configs byte-identical.
     */
    private fun buildConfig(privateKey: Key, session: VpnSessionDto, wss: TransportDto?, relayEndpoint: String?): Config {
        val iface = session.iface
        val peer = session.peer

        val text = buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = ${privateKey.toBase64()}")
            appendLine("Address = ${iface.address}")
            appendLine("DNS = ${iface.dns}")
            appendLine("MTU = ${iface.mtu}")
            // Route our own package around the tunnel. The wstunnel child runs under this
            // app's UID, so excluding the package keeps its TLS uplink off the VPN it
            // feeds — otherwise awg would try to tunnel wstunnel's own traffic (a loop).
            if (wss != null) {
                appendLine("ExcludedApplications = ${context.packageName}")
            }
            if (iface.amnezia) {
                val awg = iface.awg
                appendLine("Jc = ${awg.jc}")
                appendLine("Jmin = ${awg.jmin}")
                appendLine("Jmax = ${awg.jmax}")
                appendLine("S1 = ${awg.s1}")
                appendLine("S2 = ${awg.s2}")
                appendLine("H1 = ${awg.h1}")
                appendLine("H2 = ${awg.h2}")
                appendLine("H3 = ${awg.h3}")
                appendLine("H4 = ${awg.h4}")
            }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = ${peer.publicKey}")
            // For wss, awg talks to the local wstunnel listener instead of the real host;
            // wstunnel carries it to the server inside TLS. Otherwise dial the endpoint.
            val endpoint = when {
                wss != null -> "127.0.0.1:${wss.localPort}"
                relayEndpoint != null -> relayEndpoint
                else -> peer.endpoint
            }
            appendLine("Endpoint = $endpoint")
            appendLine("AllowedIPs = ${peer.allowedIps}")
            appendLine("PersistentKeepalive = ${peer.persistentKeepalive}")
        }

        return BufferedReader(StringReader(text)).use { Config.parse(it) }
    }

    private class VolyaTunnel(
        private val tunnelName: String,
        private val onChange: (VolyaTunnel, Tunnel.State) -> Unit
    ) : Tunnel {
        override fun getName(): String = tunnelName
        override fun onStateChange(newState: Tunnel.State) = onChange(this, newState)
    }

    companion object {
        private const val TUNNEL_NAME = "volya"
        private const val HANDSHAKE_POLL_INTERVAL_MS = 500L
        private const val RETRY_TEARDOWN_DELAY_MS = 1_500L
    }
}
