package com.volya.vpn.tunnel

import android.content.Context
import com.volya.vpn.data.api.dto.VpnSessionDto
import com.volya.vpn.data.local.WgKeyStore
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.config.InetEndpoint
import com.wireguard.config.InetNetwork
import com.wireguard.config.Interface
import com.wireguard.config.Peer
import com.wireguard.crypto.Key
import com.wireguard.crypto.KeyPair
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

@Singleton
class TunnelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val wgKeyStore: WgKeyStore
) {
    private val backend: Backend by lazy { GoBackend(context) }
    private var tunnel: VolyaTunnel? = null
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

    suspend fun connect(session: VpnSessionDto, serverName: String) {
        _state.value = VpnState.CONNECTING

        try {
            val privateKey = getOrCreateKeyPair().privateKey

            val config = buildConfig(privateKey, session)
            val newTunnel = VolyaTunnel("volya")

            // setState resolves the endpoint hostname and blocks — must run off the main thread.
            withContext(Dispatchers.IO) {
                backend.setState(newTunnel, Tunnel.State.UP, config)
            }

            tunnel = newTunnel
            _connectedServer.value = serverName
            _state.value = VpnState.CONNECTED
        } catch (e: Exception) {
            _state.value = VpnState.DISCONNECTED
            _connectedServer.value = null
            throw e
        }
    }

    suspend fun disconnect() {
        try {
            tunnel?.let {
                withContext(Dispatchers.IO) {
                    backend.setState(it, Tunnel.State.DOWN, null)
                }
            }
        } finally {
            tunnel = null
            _connectedServer.value = null
            _state.value = VpnState.DISCONNECTED
        }
    }

    private fun buildConfig(privateKey: Key, session: VpnSessionDto): Config {
        val interfaceBuilder = Interface.Builder()
            .parsePrivateKey(privateKey.toBase64())
            .parseAddresses(session.iface.address)
            .parseDnsServers(session.iface.dns)
            .setMtu(session.iface.mtu)

        val peerBuilder = Peer.Builder()
            .parsePublicKey(session.peer.publicKey)
            .parseEndpoint(session.peer.endpoint)
            .parsePersistentKeepalive(session.peer.persistentKeepalive.toString())

        session.peer.allowedIps.split(",").map { it.trim() }.forEach { ip ->
            peerBuilder.parseAllowedIPs(ip)
        }

        return Config.Builder()
            .setInterface(interfaceBuilder.build())
            .addPeer(peerBuilder.build())
            .build()
    }

    private class VolyaTunnel(private val tunnelName: String) : Tunnel {
        override fun getName(): String = tunnelName
        override fun onStateChange(newState: Tunnel.State) {}
    }
}
