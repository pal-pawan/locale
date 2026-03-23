package com.pqn.locale

import android.util.Log
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

class ServerThread(
    private val port: Int = DEFAULT_PORT,
    private val onConnected: (Socket) -> Unit,
    private val onFailure: (String) -> Unit
) : Thread() {
    @Volatile
    private var isRunning = true
    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null

    override fun run() {
        try {
            serverSocket = ServerSocket(port)
            Log.i(TAG, "Server started on port $port. Waiting for client...")

            while (isRunning && !isInterrupted) {
                clientSocket = serverSocket?.accept()
                val remoteAddress = clientSocket?.inetAddress?.hostAddress ?: "unknown"
                Log.i(TAG, "Connection established with client: $remoteAddress")
                clientSocket?.let(onConnected)
                break
            }
        } catch (ioException: IOException) {
            if (isRunning) {
                Log.e(TAG, "ServerThread socket error", ioException)
                onFailure("Server connection lost: ${ioException.message ?: "unknown error"}")
            }
        } finally {
            closeServerSocket()
        }
    }

    fun closeThread() {
        isRunning = false
        interrupt()
        closeClientSocket()
        closeServerSocket()
    }

    private fun closeClientSocket() {
        try {
            clientSocket?.close()
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close client socket", ioException)
        }
    }

    private fun closeServerSocket() {
        try {
            serverSocket?.close()
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close server socket", ioException)
        }
    }

    companion object {
        private const val TAG = "ServerThread"
        private const val DEFAULT_PORT = 8888
    }
}
