package com.routinemed.app.data.local

import androidx.room.TypeConverter
import com.routinemed.app.data.models.LogStatus
import com.routinemed.app.data.models.RoutineType

class Converters {
    @TypeConverter
    fun fromRoutineType(value: RoutineType): String = value.name

    @TypeConverter
    fun toRoutineType(value: String): RoutineType = RoutineType.valueOf(value)

    @TypeConverter
    fun fromLogStatus(value: LogStatus): String = value.name

    @TypeConverter
    fun toLogStatus(value: String): LogStatus = LogStatus.valueOf(value)
}
