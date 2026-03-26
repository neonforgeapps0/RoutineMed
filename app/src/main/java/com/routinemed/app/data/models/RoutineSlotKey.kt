package com.routinemed.app.data.models

fun buildRoutineSlotKey(
    routineType: RoutineType,
    routineLabel: String = routineType.displayName
): String {
    return if (routineType == RoutineType.CUSTOM) {
        "CUSTOM:${routineLabel.trim()}"
    } else {
        routineType.name
    }
}
