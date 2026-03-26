package com.routinemed.app.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "routines")
data class Routine(
    @PrimaryKey
    val type: RoutineType,
    val hour: Int,
    val minute: Int,
    // How many minutes before/after the anchor time a reminder is still valid
    val windowMinutesBefore: Int = 30,
    val windowMinutesAfter: Int = 60,
    val isEnabled: Boolean = true
)
