package com.pqn.locale

import org.json.JSONException
import org.json.JSONObject

data class SocketMessage(
    val type: String,
    val sender: String,
    val timestamp: Long,
    val content: String
) {
    fun toJson(): String {
        return JSONObject()
            .put("type", type)
            .put("sender", sender)
            .put("timestamp", timestamp)
            .put("content", content)
            .toString()
    }

    companion object {
        fun fromJson(raw: String): SocketMessage? {
            return try {
                val json = JSONObject(raw)
                SocketMessage(
                    type = json.optString("type", ""),
                    sender = json.optString("sender", ""),
                    timestamp = json.optLong("timestamp", 0L),
                    content = json.optString("content", "")
                )
            } catch (_: JSONException) {
                null
            }
        }
    }
}
