package com.routinemed.app.data.remote.models

data class UserDocument(
    val userId: String = "",
    val displayName: String = "",
    val roles: List<String> = listOf("PATIENT"),   // "PATIENT", "CAREGIVER"
    val linkedPatients: List<String> = emptyList(),
    val linkedCaregivers: List<String> = emptyList(),
    val caregiverPermissions: Map<String, String> = emptyMap(),
    val activeMedicationCount: Int = 0
)
