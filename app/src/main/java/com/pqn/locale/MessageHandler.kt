package com.pqn.locale

import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MessageHandler(
    private val socket: Socket,
    private val localSender: String
) {
    @Volatile
    private var isListening = false
    @Volatile
    private var hasConnectionLossNotified = false
    @Volatile
    private var lastIncomingAtMs = 0L
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null
    private var heartbeatScheduler: ScheduledExecutorService? = null

    @Synchronized
    fun startListening(
        onMessageReceived: (SocketMessage) -> Unit,
        onConnectionLost: () -> Unit
    ) {
        if (isListening) {
            return
        }

        try {
            reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream()))
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to initialize message streams", ioException)
            return
        }

        isListening = true
        hasConnectionLossNotified = false
        lastIncomingAtMs = System.currentTimeMillis()
        startHeartbeat(onConnectionLost)

        thread(name = "MessageListenerThread") {
            try {
                while (isListening && !socket.isClosed) {
                    val incomingRaw = reader?.readLine() ?: break
                    lastIncomingAtMs = System.currentTimeMillis()
                    val incoming = SocketMessage.fromJson(incomingRaw)

                    when {
                        incoming == null -> {
                            Log.e(TAG, "Ignoring invalid JSON message: $incomingRaw")
                        }
                        incoming.type == MESSAGE_TYPE_PING && incoming.content == HEARTBEAT_PING -> {
                            sendRaw(
                                SocketMessage(
                                    type = MESSAGE_TYPE_PING,
                                    sender = localSender,
                                    timestamp = System.currentTimeMillis(),
                                    content = HEARTBEAT_PONG
                                )
                            )
                            Log.d(TAG, "Heartbeat ping received; pong sent")
                        }
                        incoming.type == MESSAGE_TYPE_PING && incoming.content == HEARTBEAT_PONG -> {
                            Log.d(TAG, "Heartbeat pong received")
                        }
                        else -> {
                            Log.i(TAG, "Incoming message: ${incoming.type} from ${incoming.sender}")
                            onMessageReceived(incoming)
                        }
                    }
                }
            } catch (ioException: IOException) {
                if (isListening) {
                    Log.e(TAG, "Message listening failed", ioException)
                }
            } finally {
                notifyConnectionLostOnce(onConnectionLost)
                close()
            }
        }
    }

    @Synchronized
    fun sendMessage(content: String, type: String = MESSAGE_TYPE_TEXT) {
        if (content.isBlank() && type != MESSAGE_TYPE_PING && type != MESSAGE_TYPE_SYSTEM) {
            return
        }

        sendRaw(
            SocketMessage(
                type = type,
                sender = localSender,
                timestamp = System.currentTimeMillis(),
                content = content
            )
        )
    }

    @Synchronized
    private fun sendRaw(message: SocketMessage) {
        try {
            writer?.write(message.toJson())
            writer?.newLine()
            writer?.flush()
            if (!(message.type == MESSAGE_TYPE_PING)) {
                Log.i(TAG, "Outgoing message: ${message.type} to socket")
            }
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to send message", ioException)
        }
    }

    @Synchronized
    fun close() {
        isListening = false
        heartbeatScheduler?.shutdownNow()
        heartbeatScheduler = null
        try {
            reader?.close()
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close reader", ioException)
        }
        try {
            writer?.close()
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close writer", ioException)
        }
        try {
            if (!socket.isClosed) {
                socket.close()
            }
        } catch (ioException: IOException) {
            Log.e(TAG, "Failed to close socket", ioException)
        }
    }

    private fun startHeartbeat(onConnectionLost: () -> Unit) {
        heartbeatScheduler?.shutdownNow()
        heartbeatScheduler = Executors.newSingleThreadScheduledExecutor()
        heartbeatScheduler?.scheduleAtFixedRate(
            {
                if (!isListening || socket.isClosed) {
                    return@scheduleAtFixedRate
                }

                val now = System.currentTimeMillis()
                if (now - lastIncomingAtMs > HEARTBEAT_TIMEOUT_MS) {
                    Log.e(TAG, "Heartbeat timeout. Connection considered lost")
                    notifyConnectionLostOnce(onConnectionLost)
                    close()
                    return@scheduleAtFixedRate
                }

                sendRaw(
                    SocketMessage(
                        type = MESSAGE_TYPE_PING,
                        sender = localSender,
                        timestamp = System.currentTimeMillis(),
                        content = HEARTBEAT_PING
                    )
                )
            },
            HEARTBEAT_INTERVAL_MS,
            HEARTBEAT_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        )
    }

    private fun notifyConnectionLostOnce(onConnectionLost: () -> Unit) {
        if (hasConnectionLossNotified) {
            return
        }
        hasConnectionLossNotified = true
        onConnectionLost()
    }

    companion object {
        private const val TAG = "MessageHandler"
        private const val MESSAGE_TYPE_TEXT = "text"
        private const val MESSAGE_TYPE_SYSTEM = "system"
        private const val MESSAGE_TYPE_PING = "ping"
        private const val HEARTBEAT_PING = "ping"
        private const val HEARTBEAT_PONG = "pong"
        private const val HEARTBEAT_INTERVAL_MS = 7_000L
        private const val HEARTBEAT_TIMEOUT_MS = 15_000L
    }
}
