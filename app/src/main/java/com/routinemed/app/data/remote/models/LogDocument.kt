package com.routinemed.app.data.remote.models

data class LogDocument(
    val logId: String = "",
    val medicationId: String = "",
    val medicationName: String = "",
    val medicationFingerprint: String = "",
    val timestamp: Long = 0L,
    val status: String = "",       // "TAKEN" | "MISSED" | "SKIPPED"
    val routineType: String = "",
    val routineSlotKey: String = "",
    val syncedAt: Long = 0L
)
