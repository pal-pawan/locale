package com.pqn.locale

import android.util.Log
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

class ClientThread(
    private val hostIp: String,
    private val port: Int = DEFAULT_PORT,
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val onConnected: (Socket) -> Unit,
    private val onReconnecting: (attempt: Int, max: Int) -> Unit,
    private val onFailure: (String) -> Unit
) : Thread() {
    private var socket: Socket? = null

    override fun run() {
        for (attempt in 1..maxRetries) {
            try {
                socket = Socket()
                socket?.connect(InetSocketAddress(hostIp, port), CONNECT_TIMEOUT_MS)
                Log.i(TAG, "Connection established with host $hostIp:$port")
                socket?.let(onConnected)
                return
            } catch (ioException: IOException) {
                Log.e(TAG, "ClientThread connection attempt $attempt failed", ioException)
                closeThread()

                if (attempt < maxRetries) {
                    val nextAttempt = attempt + 1
                    onReconnecting(nextAttempt, maxRetries)
                    try {
                        sleep(RETRY_DELAY_MS)
                    } catch (_: InterruptedException) {
                        return
                    }
                } else {
                    onFailure("Unable to connect after $maxRetries attempts")
                }
            }
        }
    }

    fun closeThread() {
        try {
            socket?.close()
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close client socket", ioException)
        }
    }

    companion object {
        private const val TAG = "ClientThread"
        private const val DEFAULT_PORT = 8888
        private const val DEFAULT_MAX_RETRIES = 3
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val RETRY_DELAY_MS = 2_000L
    }
}
