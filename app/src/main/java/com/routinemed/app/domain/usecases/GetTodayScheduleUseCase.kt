package com.routinemed.app.domain.usecases

import com.routinemed.app.data.models.LogEntry
import com.routinemed.app.data.models.Medication
import com.routinemed.app.data.models.Routine
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.data.models.buildRoutineSlotKey
import com.routinemed.app.data.repository.LogRepository
import com.routinemed.app.data.repository.MedicationRepository
import com.routinemed.app.data.repository.RoutineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

data class ScheduledMedication(
    val medication: Medication,
    val routine: Routine?,
    val todayLog: LogEntry?,
    val activeRoutineType: RoutineType = medication.routineType,
    val routineLabel: String = medication.routineType.displayName,
    val slotKey: String = buildRoutineSlotKey(medication.routineType, medication.routineType.displayName)
)

class GetTodayScheduleUseCase @Inject constructor(
    private val medicationRepository: MedicationRepository,
    private val routineRepository: RoutineRepository,
    private val logRepository: LogRepository
) {
    operator fun invoke(): Flow<List<ScheduledMedication>> {
        return combine(
            medicationRepository.getAllActiveMedications(),
            routineRepository.getAllRoutines(),
            logRepository.getLogsForToday()
        ) { medications, routines, todayLogs ->
            medications
                .flatMap { medication ->
                    buildScheduledEntries(
                        medication = medication,
                        routines = routines,
                        todayLogs = todayLogs
                    )
                }
                .sortedBy { it.routine?.let { routine -> routine.hour * 60 + routine.minute } ?: Int.MAX_VALUE }
        }
    }

    private fun buildScheduledEntries(
        medication: Medication,
        routines: List<Routine>,
        todayLogs: List<LogEntry>
    ): List<ScheduledMedication> {
        val selectedTypes = medication.selectedRoutineTypes()
        val customTimes = medication.customTimesList()

        return selectedTypes.flatMap { routineType ->
            when (routineType) {
                RoutineType.CUSTOM -> {
                    customTimes.map { (hour, minute) ->
                        val routineLabel = "%02d:%02d".format(hour, minute)
                        val slotKey = buildRoutineSlotKey(RoutineType.CUSTOM, routineLabel)
                        ScheduledMedication(
                            medication = medication,
                            routine = Routine(type = RoutineType.CUSTOM, hour = hour, minute = minute),
                            todayLog = todayLogs.find { log ->
                                log.medicationId == medication.id &&
                                    log.routineType == RoutineType.CUSTOM &&
                                    log.routineSlotKey == slotKey
                            },
                            activeRoutineType = RoutineType.CUSTOM,
                            routineLabel = routineLabel,
                            slotKey = slotKey
                        )
                    }
                }

                else -> {
                    val slotKey = buildRoutineSlotKey(routineType)
                    listOf(
                        ScheduledMedication(
                            medication = medication,
                            routine = routines.find { it.type == routineType },
                            todayLog = todayLogs.find { log ->
                                log.medicationId == medication.id &&
                                    log.routineType == routineType &&
                                    (log.routineSlotKey.isBlank() || log.routineSlotKey == slotKey)
                            },
                            activeRoutineType = routineType,
                            routineLabel = routineType.displayName,
                            slotKey = slotKey
                        )
                    )
                }
            }
        }
    }
}
