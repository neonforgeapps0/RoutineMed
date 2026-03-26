package com.routinemed.app.data.remote.models

data class MedicationDocument(
    val medicationId: String = "",
    val name: String = "",
    val dose: String = "",
    val routineType: String = "",
    val notes: String = "",
    val isActive: Boolean = true,
    val photoPath: String? = null,   // device-local only; not synced
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val routineTypesJson: String = "",
    val customTimesJson: String = ""
)
