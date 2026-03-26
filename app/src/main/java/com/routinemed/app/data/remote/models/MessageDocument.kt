package com.routinemed.app.data.remote.models

data class MessageDocument(
    val messageId: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
    val isTemplate: Boolean = false  // true = quick-reply template message
)
