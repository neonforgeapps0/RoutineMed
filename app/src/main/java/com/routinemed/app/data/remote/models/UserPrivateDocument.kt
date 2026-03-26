package com.routinemed.app.data.remote.models

data class UserPrivateDocument(
    val userId: String = "",
    val email: String = "",
    val fcmToken: String = "",
    val inviteCode: String = "",
    val inviteCodeExpiry: Long = 0L,
    val pendingLinkInviteCode: String = ""
)
