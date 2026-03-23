package com.pqn.locale

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class ChatActivity : ComponentActivity() {
    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var messageInputEditText: EditText
    private lateinit var sendButton: Button
    private lateinit var chatStatusTextView: TextView
    private lateinit var adapter: ChatMessageAdapter

    private val messageListener: (ChatMessage) -> Unit = { message ->
        runOnUiThread {
            adapter.addMessage(message)
            chatRecyclerView.scrollToPosition(adapter.itemCount - 1)
        }
    }
    private val statusListener: (String) -> Unit = { status ->
        runOnUiThread {
            chatStatusTextView.text = status
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        chatRecyclerView = findViewById(R.id.chatRecyclerView)
        messageInputEditText = findViewById(R.id.chatMessageInputEditText)
        sendButton = findViewById(R.id.chatSendButton)
        chatStatusTextView = findViewById(R.id.chatStatusTextView)

        adapter = ChatMessageAdapter()
        chatRecyclerView.layoutManager = LinearLayoutManager(this)
        chatRecyclerView.adapter = adapter
        adapter.setMessages(ChatSessionManager.getMessages())
        chatStatusTextView.text = ChatSessionManager.getStatus()
        if (adapter.itemCount > 0) {
            chatRecyclerView.scrollToPosition(adapter.itemCount - 1)
        }

        sendButton.setOnClickListener {
            val message = messageInputEditText.text.toString().trim()
            if (message.isBlank()) {
                return@setOnClickListener
            }

            ChatSessionManager.sendMessage(message)
            messageInputEditText.text?.clear()
        }
    }

    override fun onStart() {
        super.onStart()
        ChatSessionManager.addListener(messageListener)
        ChatSessionManager.addStatusListener(statusListener)
    }

    override fun onStop() {
        super.onStop()
        ChatSessionManager.removeListener(messageListener)
        ChatSessionManager.removeStatusListener(statusListener)
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            ChatSessionManager.close()
        }
        super.onDestroy()
    }
}
