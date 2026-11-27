package com.volya.vpn.tunnel

import android.content.Context
import android.util.Log
import com.volya.vpn.data.api.dto.TransportDto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the bundled wstunnel binary as a child process to wrap WireGuard in
 * WebSocket-over-TLS. The client opens a local UDP listener on 127.0.0.1:[localPort]
 * and forwards it, inside a TLS/443 WebSocket, to the awg port on the server — so on the
 * wire it looks like plain HTTPS. [TunnelManager] then points the awg Endpoint at that
 * local port and excludes this app's own package from the tunnel (via
 * ExcludedApplications) so wstunnel's uplink isn't captured by the VPN it feeds.
 *
 * The binary ships as `libwstunnel.so` under jniLibs so it lands in nativeLibraryDir,
 * the one app-writable location Android still lets us exec from (filesDir is noexec on
 * API 29+). Build it for arm64-v8a/armeabi-v7a — see app/src/main/jniLibs/README.md.
 */
@Singleton
class WstunnelClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private var process: Process? = null
    private var reader: Thread? = null

    @get:Synchronized
    val isRunning: Boolean
        get() = process?.isAlive == true

    /**
     * Starts the wstunnel client and blocks until its local UDP listener is up (or fails).
     * Blocking — call from a background dispatcher. Throws [WstunnelException] if the binary
     * is missing, the process dies immediately, or the listener never comes up in time.
     */
    @Synchronized
    fun start(transport: TransportDto) {
        stopLocked() // never leave a stale process behind

        val binary = File(context.applicationInfo.nativeLibraryDir, BINARY_NAME)
        if (!binary.canExecute()) {
            throw WstunnelException(
                "wstunnel binary missing or not executable at ${binary.absolutePath}. " +
                    "Build it for this ABI into jniLibs (see jniLibs/README.md)."
            )
        }

        // udp://<local>:<remote>  — remote is the awg port as seen from the SERVER side,
        // which wstunnel is --restrict-to'd to (127.0.0.1:<remotePort>). timeout_sec=0 keeps
        // the UDP association open (WireGuard is long-lived, not request/response).
        val command = listOf(
            binary.absolutePath,
            "client",
            "-L", "udp://${transport.localPort}:127.0.0.1:${transport.remotePort}?timeout_sec=0",
            "--http-upgrade-path-prefix", transport.path,
            "wss://${transport.host}:${transport.port}"
        )
        Log.i(TAG, "starting wstunnel → wss://${transport.host}:${transport.port} (local udp ${transport.localPort})")

        val proc = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        process = proc

        // Drain output so the process can't block on a full pipe, mirror it to logcat,
        // and signal readiness when the UDP listener line appears.
        val ready = CountDownLatch(1)
        reader = Thread {
            runCatching {
                BufferedReader(InputStreamReader(proc.inputStream)).useLines { lines ->
                    for (line in lines) {
                        Log.d(TAG, line)
                        if (line.contains("listening", ignoreCase = true)) ready.countDown()
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        // The UDP listener is logged immediately, before any TLS dial (that happens lazily
        // on the first packet), so this only confirms the local socket is up — the real
        // end-to-end proof is TunnelManager's handshake poll. If we miss the log line but
        // the process is still alive past the grace window, proceed anyway (log-format drift
        // shouldn't block us); only a process that has EXITED is a hard failure.
        val signalled = ready.await(READY_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        if (!proc.isAlive) {
            val code = runCatching { proc.exitValue() }.getOrNull()
            stopLocked()
            throw WstunnelException("wstunnel exited before it was ready (exit=$code)")
        }
        if (!signalled) {
            Log.w(TAG, "wstunnel readiness line not seen in ${READY_TIMEOUT_MS}ms; proceeding (process alive)")
        }
    }

    @Synchronized
    fun stop() = stopLocked()

    private fun stopLocked() {
        process?.let { proc ->
            Log.i(TAG, "stopping wstunnel")
            proc.destroy()
            if (!proc.waitFor(2, TimeUnit.SECONDS)) proc.destroyForcibly()
        }
        process = null
        reader?.interrupt()
        reader = null
    }

    companion object {
        private const val TAG = "WstunnelClient"
        private const val BINARY_NAME = "libwstunnel.so"
        private const val READY_TIMEOUT_MS = 8_000L
    }
}

class WstunnelException(message: String) : Exception(message)
