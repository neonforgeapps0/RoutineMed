package com.routinemed.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.firebase.auth.FirebaseAuth
import com.routinemed.app.data.preferences.UserPreferences
import com.routinemed.app.ui.components.BottomNavBar
import com.routinemed.app.ui.screens.AddMedicationScreen
import com.routinemed.app.ui.screens.AuditHistoryScreen
import com.routinemed.app.ui.screens.CaregiverAccessScreen
import com.routinemed.app.ui.screens.DoseSuccessScreen
import com.routinemed.app.ui.screens.EditMedicationScreen
import com.routinemed.app.ui.screens.HistoryScreen
import com.routinemed.app.ui.screens.HomeScreen
import com.routinemed.app.ui.screens.LowStockAlertScreen
import com.routinemed.app.ui.screens.MissedDoseAlertScreen
import com.routinemed.app.ui.screens.PatientMessagesHubScreen
import com.routinemed.app.ui.screens.PatientMessagingScreen
import com.routinemed.app.ui.screens.RefillReceivedScreen
import com.routinemed.app.ui.screens.RefillSetupScreen
import com.routinemed.app.ui.screens.ReminderScreen
import com.routinemed.app.ui.screens.ScheduleScreen
import com.routinemed.app.ui.screens.SettingsScreen
import com.routinemed.app.ui.screens.WeeklyAdherenceReportScreen
import com.routinemed.app.ui.screens.auth.LoginScreen
import com.routinemed.app.ui.screens.auth.RegisterScreen
import com.routinemed.app.ui.screens.auth.RoleSelectionScreen
import com.routinemed.app.ui.screens.caregiver.CaregiverDashboardScreen
import com.routinemed.app.ui.screens.caregiver.CaregiverMedicationEditorScreen
import com.routinemed.app.ui.screens.caregiver.CaregiverMessagesHubScreen
import com.routinemed.app.ui.screens.caregiver.CaregiverMessagingScreen
import com.routinemed.app.ui.screens.caregiver.PatientProfileScreen
import com.routinemed.app.ui.screens.caregiver.RemoteAlertSentScreen
import com.routinemed.app.ui.screens.caregiver.SendRemoteAlertScreen
import com.routinemed.app.ui.screens.linking.EnterInviteScreen
import com.routinemed.app.ui.screens.linking.GenerateInviteScreen
import com.routinemed.app.ui.viewmodel.AuthViewModel
import com.routinemed.app.ui.viewmodel.CaregiverViewModel
import com.routinemed.app.ui.viewmodel.HomeViewModel

@Composable
fun AppNavigation(
    userPreferences: UserPreferences,
    pendingOpenRoute: String? = null,
    onPendingOpenHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snoozeMinutes by userPreferences.snoozeMinutes.collectAsStateWithLifecycle(10)
    val currentMode by userPreferences.currentMode.collectAsStateWithLifecycle("PATIENT")
    val userId by userPreferences.userId.collectAsStateWithLifecycle("")
    val authViewModel: AuthViewModel = hiltViewModel()
    val caregiverViewModel: CaregiverViewModel = hiltViewModel()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val isCaregiver = currentMode == "CAREGIVER"

    val showBottomNav = when {
        isCaregiver -> currentRoute in caregiverBottomNavRoutes
        else -> currentRoute in patientBottomNavRoutes
    }

    val isSignedIn = FirebaseAuth.getInstance().currentUser != null
    val startDest = when {
        !isSignedIn -> Screen.Login.route
        currentMode == "CAREGIVER" -> Screen.CaregiverDashboard.route
        else -> Screen.Home.route
    }

    LaunchedEffect(isSignedIn, pendingOpenRoute) {
        val targetRoute = pendingOpenRoute ?: return@LaunchedEffect
        if (!isSignedIn) return@LaunchedEffect

        navController.navigate(targetRoute) {
            launchSingleTop = true
        }
        onPendingOpenHandled()
    }

    Scaffold(
        bottomBar = {
            if (showBottomNav) {
                BottomNavBar(navController = navController, isCaregiver = isCaregiver)
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDest,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Login.route) {
                LoginScreen(
                    onLoginSuccess = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    },
                    onNavigateToRegister = { navController.navigate(Screen.Register.route) }
                )
            }

            composable(Screen.Register.route) {
                RegisterScreen(
                    onRegistered = {
                        navController.navigate(Screen.RoleSelection.route) {
                            popUpTo(Screen.Login.route)
                        }
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(Screen.RoleSelection.route) {
                RoleSelectionScreen(
                    onRoleSelected = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.Home.route) {
                val vm: HomeViewModel = hiltViewModel()
                LaunchedEffect(Unit) {
                    vm.logResult.collect { result ->
                        navController.navigate(
                            Screen.DoseSuccess.createRoute(result.medicationName, result.streak)
                        )
                    }
                }
                HomeScreen(
                    onNavigateToAdd = { navController.navigate(Screen.AddMedication.route) },
                    onNavigateToEdit = { id ->
                        navController.navigate(Screen.EditMedication.createRoute(id))
                    },
                    onNavigateToMissed = { name ->
                        navController.navigate(Screen.MissedDoseAlert.createRoute(name))
                    },
                    onNavigateToLowStock = { name ->
                        navController.navigate(Screen.LowStockAlert.createRoute(name))
                    },
                    onNavigateToWeeklyReport = {
                        navController.navigate(Screen.WeeklyAdherenceReport.route)
                    },
                    onNavigateToMessages = {
                        navController.navigate(Screen.PatientMessagesHub.route)
                    },
                    onNavigateToCaregiverSupport = {
                        navController.navigate(Screen.CaregiverAccess.route)
                    },
                    viewModel = vm
                )
            }

            composable(Screen.Schedule.route) {
                val vm: HomeViewModel = hiltViewModel()
                LaunchedEffect(Unit) {
                    vm.logResult.collect { result ->
                        navController.navigate(
                            Screen.DoseSuccess.createRoute(result.medicationName, result.streak)
                        )
                    }
                }
                ScheduleScreen(viewModel = vm)
            }

            composable(Screen.History.route) {
                HistoryScreen(
                    onNavigateToWeeklyReport = {
                        navController.navigate(Screen.WeeklyAdherenceReport.route)
                    }
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    onNavigateToCaregiverAccess = {
                        navController.navigate(Screen.CaregiverAccess.route)
                    },
                    onNavigateToAuditHistory = {
                        navController.navigate(Screen.AuditHistory.route)
                    },
                    onSignOut = {
                        authViewModel.signOut()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Screen.CaregiverDashboard.route) {
                CaregiverDashboardScreen(
                    onNavigateToPatient = { patientId ->
                        navController.navigate(Screen.PatientProfile.createRoute(patientId))
                    },
                    onNavigateToAddPatient = {
                        navController.navigate(Screen.EnterInvite.route)
                    },
                    viewModel = caregiverViewModel
                )
            }

            composable(Screen.CaregiverMessages.route) {
                CaregiverMessagesHubScreen(
                    onOpenConversation = { patientId ->
                        navController.navigate(Screen.CaregiverMessaging.createRoute(patientId))
                    },
                    viewModel = caregiverViewModel
                )
            }

            composable(Screen.AddMedication.route) {
                AddMedicationScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(
                route = Screen.EditMedication.route,
                arguments = listOf(navArgument("medicationId") { type = NavType.LongType })
            ) {
                EditMedicationScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(
                route = Screen.DoseSuccess.route,
                arguments = listOf(
                    navArgument("medicationName") { type = NavType.StringType },
                    navArgument("streak") { type = NavType.IntType }
                )
            ) { back ->
                DoseSuccessScreen(
                    medicationName = back.arguments?.getString("medicationName")?.decodeRouteSegment()
                        ?: "",
                    streak = back.arguments?.getInt("streak") ?: 0,
                    onReturnHome = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    },
                    onViewHistory = { navController.navigate(Screen.History.route) }
                )
            }

            composable(
                route = Screen.MissedDoseAlert.route,
                arguments = listOf(navArgument("medicationName") { type = NavType.StringType })
            ) { back ->
                val name = back.arguments?.getString("medicationName")?.decodeRouteSegment() ?: ""
                MissedDoseAlertScreen(
                    medicationName = name,
                    onLogAsTaken = {
                        navController.navigate(Screen.DoseSuccess.createRoute(name, 0)) {
                            popUpTo(Screen.Home.route)
                        }
                    },
                    onAcknowledge = { navController.popBackStack() },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.LowStockAlert.route,
                arguments = listOf(navArgument("medicationName") { type = NavType.StringType })
            ) { back ->
                val name = back.arguments?.getString("medicationName")?.decodeRouteSegment() ?: ""
                LowStockAlertScreen(
                    medicationName = name,
                    onSetupRefill = { navController.navigate(Screen.RefillSetup.createRoute(name)) },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.RefillSetup.route,
                arguments = listOf(navArgument("medicationName") { type = NavType.StringType })
            ) { back ->
                val name = back.arguments?.getString("medicationName")?.decodeRouteSegment() ?: ""
                RefillSetupScreen(
                    medicationName = name,
                    onNavigateBack = { navController.popBackStack() },
                    onRefillSaved = {
                        navController.navigate(Screen.RefillReceived.createRoute(name))
                    }
                )
            }

            composable(Screen.WeeklyAdherenceReport.route) {
                WeeklyAdherenceReportScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.CaregiverAccess.route) {
                CaregiverAccessScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToConnect = { navController.navigate(Screen.GenerateInvite.route) }
                )
            }

            composable(Screen.AuditHistory.route) {
                AuditHistoryScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.PatientMessagesHub.route) {
                PatientMessagesHubScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenConversation = { caregiverId ->
                        navController.navigate(Screen.PatientMessaging.createRoute(caregiverId))
                    }
                )
            }

            composable(
                route = Screen.PatientMessaging.route,
                arguments = listOf(navArgument("caregiverId") { type = NavType.StringType })
            ) { back ->
                val caregiverId = back.arguments?.getString("caregiverId") ?: ""
                PatientMessagingScreen(
                    caregiverId = caregiverId,
                    currentUserId = userId,
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.RefillReceived.route,
                arguments = listOf(navArgument("medicationName") { type = NavType.StringType })
            ) { back ->
                val name = back.arguments?.getString("medicationName")?.decodeRouteSegment() ?: ""
                RefillReceivedScreen(
                    medicationName = name,
                    onReturnHome = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    },
                    onViewSchedule = {
                        navController.navigate(Screen.Schedule.route) {
                            popUpTo(Screen.Home.route)
                        }
                    }
                )
            }

            composable(
                route = Screen.Reminder.route,
                arguments = listOf(
                    navArgument("medicationId") { type = NavType.LongType },
                    navArgument("routineType") { type = NavType.StringType }
                )
            ) { back ->
                ReminderScreen(
                    medicationId = back.arguments?.getLong("medicationId") ?: 0L,
                    routineTypeName = back.arguments?.getString("routineType") ?: "BREAKFAST",
                    routineLabel = back.arguments?.getString("routineType") ?: "BREAKFAST",
                    snoozeMinutes = snoozeMinutes,
                    onActionComplete = { navController.popBackStack() }
                )
            }

            composable(Screen.GenerateInvite.route) {
                GenerateInviteScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.EnterInvite.route) {
                EnterInviteScreen(
                    onLinked = {
                        navController.navigate(Screen.CaregiverDashboard.route) {
                            popUpTo(Screen.CaregiverDashboard.route) { inclusive = true }
                        }
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.PatientProfile.route,
                arguments = listOf(navArgument("patientId") { type = NavType.StringType })
            ) { back ->
                val patientId = back.arguments?.getString("patientId") ?: ""
                PatientProfileScreen(
                    patientId = patientId,
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToMedicationEditor = { pid, medicationId ->
                        navController.navigate(
                            Screen.CaregiverMedicationEditor.createRoute(pid, medicationId)
                        )
                    },
                    onNavigateToMessages = { pid ->
                        navController.navigate(Screen.CaregiverMessaging.createRoute(pid))
                    },
                    onNavigateToSendAlert = { pid ->
                        navController.navigate(Screen.SendRemoteAlert.createRoute(pid))
                    },
                    viewModel = caregiverViewModel
                )
            }

            composable(
                route = Screen.CaregiverMessaging.route,
                arguments = listOf(navArgument("patientId") { type = NavType.StringType })
            ) { back ->
                val patientId = back.arguments?.getString("patientId") ?: ""
                CaregiverMessagingScreen(
                    patientId = patientId,
                    currentUserId = userId,
                    onNavigateBack = { navController.popBackStack() },
                    viewModel = caregiverViewModel
                )
            }

            composable(
                route = Screen.CaregiverMedicationEditor.route,
                arguments = listOf(
                    navArgument("patientId") { type = NavType.StringType },
                    navArgument("medicationId") { type = NavType.StringType }
                )
            ) {
                CaregiverMedicationEditorScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(
                route = Screen.SendRemoteAlert.route,
                arguments = listOf(navArgument("patientId") { type = NavType.StringType })
            ) { back ->
                val patientId = back.arguments?.getString("patientId") ?: ""
                SendRemoteAlertScreen(
                    patientId = patientId,
                    caregiverId = userId,
                    onAlertSent = {
                        navController.navigate(Screen.RemoteAlertSent.createRoute(patientId))
                    },
                    onNavigateBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Screen.RemoteAlertSent.route,
                arguments = listOf(navArgument("patientId") { type = NavType.StringType })
            ) { back ->
                val patientId = back.arguments?.getString("patientId") ?: ""
                RemoteAlertSentScreen(
                    onBackToDashboard = {
                        navController.navigate(Screen.CaregiverDashboard.route) {
                            popUpTo(Screen.CaregiverDashboard.route) { inclusive = true }
                        }
                    },
                    onBackToPatient = {
                        navController.navigate(Screen.PatientProfile.createRoute(patientId)) {
                            popUpTo(Screen.CaregiverDashboard.route)
                        }
                    }
                )
            }
        }
    }
}
