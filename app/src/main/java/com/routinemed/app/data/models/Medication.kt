package com.routinemed.app.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray

@Entity(tableName = "medications")
data class Medication(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val dose: String,
    val routineType: RoutineType,      // primary routine — kept for backward compatibility
    val notes: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val photoPath: String? = null,     // absolute path inside app's private filesDir — never uploaded
    /** JSON array of RoutineType names, e.g. ["BREAKFAST","DINNER"].
     *  Empty string = single-routine legacy record; falls back to [routineType]. */
    val routineTypesJson: String = "",
    /** Comma-separated "HH:MM" strings, e.g. "08:30,13:00".
     *  Only populated when CUSTOM is in [routineTypesJson]. */
    val customTimesJson: String = ""
) {
    /** All selected RoutineTypes in ordinal order. Falls back to [routineType] for legacy records. */
    fun selectedRoutineTypes(): List<RoutineType> {
        if (routineTypesJson.isBlank()) return listOf(routineType)
        return try {
            val arr = JSONArray(routineTypesJson)
            (0 until arr.length())
                .map { RoutineType.valueOf(arr.getString(it)) }
                .sortedBy { it.ordinal }
        } catch (e: Exception) {
            listOf(routineType)
        }
    }

    /** Custom times as (hour, minute) pairs. Empty if CUSTOM was not selected. */
    fun customTimesList(): List<Pair<Int, Int>> {
        if (customTimesJson.isBlank()) return emptyList()
        return customTimesJson.split(",").mapNotNull { token ->
            val parts = token.trim().split(":")
            if (parts.size == 2) runCatching {
                Pair(parts[0].toInt(), parts[1].toInt())
            }.getOrNull() else null
        }
    }
}
