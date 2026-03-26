package com.routinemed.app.data.remote.models

data class InviteCodeDocument(
    val code: String = "",
    val patientId: String = "",
    val expiresAt: Long = 0L
)
