package com.pqn.locale

import android.util.Log
import java.net.Socket
import java.util.concurrent.CopyOnWriteArraySet

object ChatSessionManager {
    private const val TAG = "ChatSessionManager"
    private const val MESSAGE_TYPE_TEXT = "text"
    private const val MESSAGE_TYPE_SYSTEM = "system"

    private val listeners = CopyOnWriteArraySet<(ChatMessage) -> Unit>()
    private val statusListeners = CopyOnWriteArraySet<(String) -> Unit>()
    private val messages = mutableListOf<ChatMessage>()
    private var messageHandler: MessageHandler? = null
    private var status: String = "Disconnected"
    private var localDeviceName: String = "device"

    @Synchronized
    fun setLocalDeviceName(name: String) {
        if (name.isNotBlank()) {
            localDeviceName = name
        }
    }

    @Synchronized
    fun attachSocket(socket: Socket) {
        messageHandler?.close()
        messageHandler = MessageHandler(socket, localDeviceName).also { handler ->
            handler.startListening(
                onMessageReceived = { incoming ->
                    val message = ChatMessage(
                        type = incoming.type,
                        sender = incoming.sender,
                        timestamp = incoming.timestamp,
                        content = incoming.content,
                        isSentByMe = incoming.sender == localDeviceName
                    )
                    synchronized(this) {
                        messages.add(message)
                    }
                    notifyMessageListeners(message)
                },
                onConnectionLost = {
                    synchronized(this) {
                        messageHandler = null
                    }
                    setStatus("Connection lost")
                    Log.e(TAG, "Socket connection lost")
                }
            )
        }
        setStatus("Connected")
        sendSystemMessage("$localDeviceName joined")
        Log.i(TAG, "Socket attached for chat session")
    }

    @Synchronized
    fun sendMessage(text: String) {
        if (text.isBlank()) {
            return
        }

        val handler = messageHandler
        if (handler == null) {
            Log.e(TAG, "Cannot send message: no active connection")
            return
        }

        handler.sendMessage(content = text, type = MESSAGE_TYPE_TEXT)
        val message = ChatMessage(
            type = MESSAGE_TYPE_TEXT,
            sender = localDeviceName,
            timestamp = System.currentTimeMillis(),
            content = text,
            isSentByMe = true
        )
        messages.add(message)
        notifyMessageListeners(message)
    }

    @Synchronized
    private fun sendSystemMessage(content: String) {
        val handler = messageHandler ?: return
        handler.sendMessage(content = content, type = MESSAGE_TYPE_SYSTEM)
        val message = ChatMessage(
            type = MESSAGE_TYPE_SYSTEM,
            sender = localDeviceName,
            timestamp = System.currentTimeMillis(),
            content = content,
            isSentByMe = true
        )
        messages.add(message)
        notifyMessageListeners(message)
    }

    @Synchronized
    fun getMessages(): List<ChatMessage> = messages.toList()

    fun addListener(listener: (ChatMessage) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (ChatMessage) -> Unit) {
        listeners.remove(listener)
    }

    fun addStatusListener(listener: (String) -> Unit) {
        statusListeners.add(listener)
    }

    fun removeStatusListener(listener: (String) -> Unit) {
        statusListeners.remove(listener)
    }

    @Synchronized
    fun getStatus(): String = status

    @Synchronized
    fun setStatus(newStatus: String) {
        status = newStatus
        statusListeners.forEach { listener -> listener(newStatus) }
    }

    @Synchronized
    fun close() {
        sendSystemMessage("$localDeviceName left")
        messageHandler?.close()
        messageHandler = null
        setStatus("Disconnected")
        Log.i(TAG, "Chat session closed")
    }

    private fun notifyMessageListeners(message: ChatMessage) {
        listeners.forEach { listener ->
            listener(message)
        }
    }
}
