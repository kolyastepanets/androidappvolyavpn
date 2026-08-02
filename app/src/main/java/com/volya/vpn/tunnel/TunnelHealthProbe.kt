package com.volya.vpn.tunnel

import com.volya.vpn.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Post-handshake throughput check.
 *
 * A completed WireGuard handshake only proves the server answered once — it says
 * nothing about whether the tunnel can actually carry traffic. On networks that
 * throttle by destination IP (e.g. Russian TSPU in occupied territory choking
 * foreign exits), the handshake succeeds but the tunnel then moves only a few KB/s,
 * so nothing loads. This pulls a small fixed-size payload from the backend through
 * the freshly-established tunnel and requires it to arrive at a usable rate; a
 * throttled exit can't deliver [minBytes] within the client's call timeout and fails.
 */
@Singleton
class TunnelHealthProbe @Inject constructor() {

    // Test seams: overridable so a unit test can point the probe at a local server
    // and use tiny thresholds/timeouts. Production keeps the defaults below.
    // Dedicated client with a hard call deadline — not the shared app client — so
    // there's no auth header or body logging on the download and a throttled tunnel
    // trips the timeout quickly instead of hanging the connect flow.
    internal var baseUrl: String = BuildConfig.API_BASE_URL
    internal var minBytes: Long = DEFAULT_MIN_BYTES
    internal var client: OkHttpClient = buildClient(DEFAULT_TIMEOUT_MS)

    /**
     * Downloads through the (already UP) tunnel and returns true only if the payload
     * flows at a usable rate. Any failure — timeout, reset, DNS stall, non-2xx — is
     * treated as "not usable": from the user's side it's all the same, the exit
     * doesn't work here. Never throws.
     */
    suspend fun isExitUsable(): Boolean = withContext(Dispatchers.IO) {
        val url = baseUrl.trimEnd('/') + PROBE_PATH
        val request = Request.Builder()
            .url(url)
            .header("Cache-Control", "no-store")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext false
                val stream = response.body?.byteStream() ?: return@withContext false
                val buffer = ByteArray(READ_CHUNK_BYTES)
                var read = 0L
                while (read < minBytes) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    read += n
                }
                // On a throttled tunnel the callTimeout aborts the read long before we
                // reach the threshold; getting here at all means data really moved.
                read >= minBytes
            }
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        private const val PROBE_PATH = "/api/v1/net_check"
        // Must be <= the payload the endpoint serves. 64 KB inside the 10s window is
        // ~6.5 KB/s — trivial for any working exit, unreachable for a TSPU-throttled
        // one (~1.6 KB/s → ~40s for the same bytes → callTimeout fires first).
        private const val DEFAULT_MIN_BYTES = 64L * 1024
        private const val DEFAULT_TIMEOUT_MS = 10_000L
        private const val READ_CHUNK_BYTES = 16 * 1024

        internal fun buildClient(timeoutMs: Long): OkHttpClient =
            OkHttpClient.Builder()
                .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .build()
    }
}
