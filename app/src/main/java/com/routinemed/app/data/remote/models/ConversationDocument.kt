package com.routinemed.app.data.remote.models

data class ConversationDocument(
    val conversationId: String = "",
    val participantIds: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
