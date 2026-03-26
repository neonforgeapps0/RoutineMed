package com.routinemed.app.safety

data class PermissionFollowUpState(
    val lastPromptAt: Long = 0L,
    val lastDeferredAt: Long = 0L,
    val lastAttemptAt: Long = 0L,
    val lastResolvedAt: Long = 0L
)
