package com.volya.vpn.tunnel

import com.volya.vpn.data.api.dto.InterfaceDto
import com.volya.vpn.data.api.dto.PeerDto
import com.volya.vpn.data.api.dto.TransportDto
import com.volya.vpn.data.api.dto.VpnSessionDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectRouteTest {

    private val wss = TransportDto(type = "wss", host = "front.example", path = "secret", remotePort = 51820)

    private fun session(transport: TransportDto? = null, fallback: TransportDto? = null) = VpnSessionDto(
        peerId = 1,
        iface = InterfaceDto(address = "10.8.0.2/32", dns = "1.1.1.1", mtu = 1200),
        peer = PeerDto(
            publicKey = "key",
            endpoint = "203.0.113.1:51820",
            allowedIps = "0.0.0.0/0, ::/0",
            persistentKeepalive = 25
        ),
        transport = transport,
        fallbackTransport = fallback
    )

    @Test
    fun `direct server gets three direct attempts`() {
        assertEquals(List(3) { ConnectRoute.Direct }, planConnectRoutes(session()))
    }

    @Test
    fun `auto server gets two direct attempts then one wss fallback`() {
        assertEquals(
            listOf(ConnectRoute.Direct, ConnectRoute.Direct, ConnectRoute.Wss(wss, isFallback = true)),
            planConnectRoutes(session(fallback = wss))
        )
    }

    @Test
    fun `forced wss server gets two wss attempts and ignores the fallback`() {
        assertEquals(
            List(2) { ConnectRoute.Wss(wss, isFallback = false) },
            planConnectRoutes(session(transport = wss, fallback = wss))
        )
    }

    @Test
    fun `non-wss transport blocks are treated as direct`() {
        val direct = TransportDto(type = "direct")
        assertEquals(List(3) { ConnectRoute.Direct }, planConnectRoutes(session(transport = direct, fallback = direct)))
    }
}
