package com.routinemed.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.routinemed.app.reminders.NotificationHelper
import com.routinemed.app.reminders.ReminderIntegrityWorker
import com.routinemed.app.safety.AppDiagnosticsLogger
import com.routinemed.app.safety.AppStartupValidator
import com.routinemed.app.services.IncomingCommunicationNotifier
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class RoutineMedApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var appStartupValidator: AppStartupValidator

    @Inject
    lateinit var appDiagnosticsLogger: AppDiagnosticsLogger

    @Inject
    lateinit var appCheckInitializer: AppCheckInitializer

    @Inject
    lateinit var incomingCommunicationNotifier: IncomingCommunicationNotifier

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        appCheckInitializer.initialize(this)
        notificationHelper.createNotificationChannels()
        incomingCommunicationNotifier.ensureNotificationChannels()
        ReminderIntegrityWorker.schedulePeriodic(this)
        applicationScope.launch {
            runCatching { appStartupValidator.validateAndHeal() }
                .onFailure {
                    appDiagnosticsLogger.logFailure(
                        "RoutineMedApplication",
                        "Startup validation failed",
                        it
                    )
                }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
