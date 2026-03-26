package com.routinemed.app.data.models

enum class RoutineType(val displayName: String, val defaultHour: Int, val defaultMinute: Int) {
    BREAKFAST("With Breakfast", 8, 0),
    LUNCH("After Lunch", 13, 0),
    DINNER("With Dinner", 18, 0),
    BEDTIME("Before Bed", 22, 0),
    CUSTOM("Custom Time", 9, 0)
}
