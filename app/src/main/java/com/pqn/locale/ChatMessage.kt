package com.pqn.locale

data class ChatMessage(
    val type: String,
    val sender: String,
    val timestamp: Long,
    val content: String,
    val isSentByMe: Boolean
)
