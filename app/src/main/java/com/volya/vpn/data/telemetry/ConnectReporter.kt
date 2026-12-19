package com.volya.vpn.data.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import com.volya.vpn.BuildConfig
import com.volya.vpn.data.api.VolyaApi
import com.volya.vpn.data.api.dto.ConnectReportDto
import com.volya.vpn.data.api.dto.ConnectReportRequest
import com.volya.vpn.tunnel.ConnectStats
import com.volya.vpn.tunnel.ExitUnreachableException
import com.volya.vpn.tunnel.HandshakeTimeoutException
import com.volya.vpn.tunnel.TunnelConnectException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

class PendingConnectReport internal constructor(
    val peerId: Long,
    val networkType: String,
    val startedAtMs: Long
)

@Singleton
class ConnectReporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: VolyaApi
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun begin(peerId: Long): PendingConnectReport =
        PendingConnectReport(peerId, currentNetworkType(), SystemClock.elapsedRealtime())

    fun connected(pending: PendingConnectReport, stats: ConnectStats, note: String? = null) {
        send(pending, OUTCOME_CONNECTED, stats, errorMessage = note)
    }

    fun failed(pending: PendingConnectReport, failure: TunnelConnectException, note: String? = null) {
        val (outcome, errorMessage) = when (val cause = failure.cause) {
            is HandshakeTimeoutException -> OUTCOME_HANDSHAKE_TIMEOUT to cause.cause?.let { describe(it) }
            is ExitUnreachableException -> OUTCOME_EXIT_UNREACHABLE to null
            else -> OUTCOME_TUNNEL_ERROR to describe(cause)
        }
        send(pending, outcome, failure.stats, listOfNotNull(note, errorMessage).joinToString("; ").ifEmpty { null })
    }

    private fun send(
        pending: PendingConnectReport,
        outcome: String,
        stats: ConnectStats,
        errorMessage: String?
    ) {
        val report = ConnectReportDto(
            peerId = pending.peerId,
            outcome = outcome,
            transport = stats.transport,
            attempts = stats.attempts,
            durationMs = SystemClock.elapsedRealtime() - pending.startedAtMs,
            networkType = pending.networkType,
            errorMessage = errorMessage?.take(MAX_ERROR_LENGTH),
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            platform = PLATFORM
        )
        scope.launch {
            runCatching { api.createConnectReport(ConnectReportRequest(report)) }
        }
    }

    private fun currentNetworkType(): String {
        val capabilities = runCatching {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            manager?.getNetworkCapabilities(manager.activeNetwork)
        }.getOrNull() ?: return NETWORK_NONE

        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NETWORK_WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NETWORK_CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NETWORK_ETHERNET
            else -> NETWORK_OTHER
        }
    }

    private fun describe(error: Throwable): String =
        "${error.javaClass.simpleName}: ${error.message}".take(MAX_ERROR_LENGTH)

    private companion object {
        const val PLATFORM = "android"
        const val OUTCOME_CONNECTED = "connected"
        const val OUTCOME_HANDSHAKE_TIMEOUT = "handshake_timeout"
        const val OUTCOME_EXIT_UNREACHABLE = "exit_unreachable"
        const val OUTCOME_TUNNEL_ERROR = "tunnel_error"
        const val NETWORK_WIFI = "wifi"
        const val NETWORK_CELLULAR = "cellular"
        const val NETWORK_ETHERNET = "ethernet"
        const val NETWORK_OTHER = "other"
        const val NETWORK_NONE = "none"
        const val MAX_ERROR_LENGTH = 500
    }
}
