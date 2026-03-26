package com.routinemed.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.core.content.ContextCompat
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.routinemed.app.data.models.RoutineType
import com.routinemed.app.ui.components.routineAccentColor
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaNavyLight
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.viewmodel.AddMedicationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// Photo helpers (photosDir / createPhotoFile / copyUriToInternalStorage) live in PhotoUtils.kt

// ── Screen ─────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMedicationScreen(
    onNavigateBack: () -> Unit,
    viewModel: AddMedicationViewModel = hiltViewModel()
) {
    if (viewModel.showKeepAppOpenGuidance) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissKeepAppOpenGuidance() },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissKeepAppOpenGuidance() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LuminaNavy,
                        contentColor = LuminaYellow
                    )
                ) {
                    Text("OK")
                }
            },
            title = {
                Text(
                    "Keep reminders working",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column {
                    Text(
                        "For the best reminder alerts, go back to the Home screen instead of swiping RoutineMed away.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Some phones pause reminders when the app is fully closed from recent apps.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    LaunchedEffect(viewModel.saveSuccess, viewModel.showKeepAppOpenGuidance) {
        if (viewModel.saveSuccess && !viewModel.showKeepAppOpenGuidance) {
            viewModel.reset()
            onNavigateBack()
        }
    }

    val context = LocalContext.current
    val scope   = rememberCoroutineScope()

    // Stored as a path string in rememberSaveable so it survives Activity recreation
    // (which happens when Android puts the app in the background to open the camera)
    var cameraFilePath         by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPermissionDenied by rememberSaveable { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            scope.launch {
                val path = withContext(Dispatchers.IO) { copyUriToInternalStorage(context, it) }
                if (path != null) viewModel.photoPath = path
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) viewModel.photoPath = cameraFilePath
    }

    // Requests the CAMERA permission at runtime; launches camera immediately if granted
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            cameraFilePath?.let { path ->
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path as String))
                cameraLauncher.launch(uri)
            }
        } else {
            cameraPermissionDenied = true
        }
    }

    fun launchCamera() {
        val file = createPhotoFile(context)
        cameraFilePath = file.absolutePath          // saved — survives Activity recreation
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            cameraPermissionDenied = false
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title          = {},
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Go back", modifier = Modifier.size(32.dp))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LuminaNavy)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Step progress bars
            val stepLabels = listOf("Details", "Routine", "Review")
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                stepLabels.forEachIndexed { index, _ ->
                    val bg = when {
                        index < viewModel.currentStep  -> LuminaNavy.copy(alpha = 0.4f)
                        index == viewModel.currentStep -> LuminaNavy
                        else                           -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(bg)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Step ${viewModel.currentStep + 1} of ${viewModel.totalSteps}  ·  ${stepLabels[viewModel.currentStep]}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(28.dp))

            when (viewModel.currentStep) {
                0 -> StepDetails(
                    viewModel              = viewModel,
                    onLaunchCamera         = { launchCamera() },
                    onLaunchGallery        = { galleryLauncher.launch("image/*") },
                    cameraPermissionDenied = cameraPermissionDenied
                )
                1 -> StepRoutine(viewModel)
                2 -> StepReview(viewModel)
            }

            viewModel.errorMessage?.let { error ->
                Spacer(Modifier.height(12.dp))
                Text(error, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(32.dp))

            // Navigation buttons
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (viewModel.currentStep > 0) {
                    OutlinedButton(
                        onClick  = { viewModel.previousStep() },
                        modifier = Modifier.height(64.dp).weight(1f),
                        shape    = RoundedCornerShape(14.dp)
                    ) {
                        Text("BACK", style = MaterialTheme.typography.titleMedium)
                    }
                }

                val isLast = viewModel.currentStep == viewModel.totalSteps - 1
                Button(
                    onClick  = { if (isLast) viewModel.saveMedication() else viewModel.nextStep() },
                    modifier = Modifier
                        .height(64.dp)
                        .weight(if (viewModel.currentStep > 0) 2f else 1f),
                    enabled  = viewModel.canAdvance() && !viewModel.isLoading,
                    shape    = RoundedCornerShape(14.dp),
                    colors   = ButtonDefaults.buttonColors(containerColor = LuminaNavy, contentColor = LuminaYellow)
                ) {
                    if (viewModel.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), color = LuminaYellow)
                    } else {
                        Text(
                            if (isLast) "SAVE MEDICATION  ✓" else "NEXT  →",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

// ── Step 1: Details + Photo ────────────────────────────────────────────────

@Composable
private fun StepDetails(
    viewModel: AddMedicationViewModel,
    onLaunchCamera: () -> Unit,
    onLaunchGallery: () -> Unit,
    cameraPermissionDenied: Boolean = false
) {
    Column {
        Text(
            "Medication Details",
            style = MaterialTheme.typography.headlineMedium.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Enter the name, dose, and optionally add a photo of the packaging.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value           = viewModel.medicationName,
            onValueChange   = { viewModel.medicationName = it },
            label           = { Text("Medication Name") },
            placeholder     = { Text("e.g. Aspirin") },
            modifier        = Modifier.fillMaxWidth().height(88.dp),
            textStyle       = MaterialTheme.typography.titleMedium,
            singleLine      = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            shape           = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value         = viewModel.dose,
            onValueChange = { viewModel.dose = it },
            label         = { Text("Dose") },
            placeholder   = { Text("e.g. 100mg, 1 tablet") },
            modifier      = Modifier.fillMaxWidth().height(88.dp),
            textStyle     = MaterialTheme.typography.titleMedium,
            singleLine    = true,
            shape         = RoundedCornerShape(12.dp)
        )

        Spacer(Modifier.height(24.dp))

        // ── Photo section ──────────────────────────────────────────────────
        Text(
            "Photo (optional)",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Add a photo of the packaging so it shows on reminders.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        val photoPath = viewModel.photoPath
        if (photoPath != null) {
            // Show selected photo with remove button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                AsyncImage(
                    model          = File(photoPath as String),
                    contentDescription = "Medication photo",
                    modifier       = Modifier.fillMaxSize(),
                    contentScale   = ContentScale.Crop
                )
                // Remove button overlay
                IconButton(
                    onClick  = { viewModel.photoPath = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(36.dp)
                        .background(LuminaNavy.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
                ) {
                    Icon(Icons.Default.Close, "Remove photo", tint = LuminaYellow, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Tap × to remove",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            // Photo picker buttons
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PhotoPickerButton(
                    label    = "Camera",
                    icon     = Icons.Default.CameraAlt,
                    modifier = Modifier.weight(1f),
                    onClick  = onLaunchCamera
                )
                PhotoPickerButton(
                    label    = "Gallery",
                    icon     = Icons.Default.PhotoLibrary,
                    modifier = Modifier.weight(1f),
                    onClick  = onLaunchGallery
                )
            }
            if (cameraPermissionDenied) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Camera access was not allowed. You can use the Gallery button instead, " +
                    "or go to your phone's Settings → Apps → RoutineMed → Permissions to turn it on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PhotoPickerButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        // DESIGN.md: "1px borders are strictly prohibited" — depth via background shift only
        modifier = modifier
            .height(90.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LuminaNavyLight)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, modifier = Modifier.size(32.dp), tint = LuminaNavy)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge.copy(color = LuminaNavy, fontWeight = FontWeight.Bold))
        }
    }
}

// ── Step 2: Routine ────────────────────────────────────────────────────────

@Composable
private fun StepRoutine(viewModel: AddMedicationViewModel) {
    val context = LocalContext.current

    Column {
        Text(
            "When do you take it?",
            style = MaterialTheme.typography.headlineMedium.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Tap to select all the times you take this medication. You can choose more than one.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        RoutineType.values().forEach { routineType ->
            val isSelected  = routineType in viewModel.selectedRoutines
            val accentColor = routineAccentColor(routineType)

            Column {
                // ── Routine row ───────────────────────────────────────────
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) LuminaNavy else MaterialTheme.colorScheme.surface)
                        .border(
                            width = if (isSelected) 0.dp else 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { viewModel.toggleRoutine(routineType) }
                        .padding(20.dp)
                ) {
                    Row(
                        modifier          = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelected) LuminaYellow else accentColor)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                routineType.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    color      = if (isSelected) LuminaYellow else MaterialTheme.colorScheme.onSurface
                                )
                            )
                            Text(
                                if (routineType == RoutineType.CUSTOM) "Set your own times"
                                else "Around %02d:%02d".format(routineType.defaultHour, routineType.defaultMinute),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) LuminaYellow.copy(alpha = 0.7f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Default.Check, null, tint = LuminaYellow, modifier = Modifier.size(28.dp))
                        }
                    }
                }

                // ── Inline custom time section (only when CUSTOM is selected) ──
                if (routineType == RoutineType.CUSTOM && isSelected) {
                    Spacer(Modifier.height(6.dp))
                    CustomTimesSection(viewModel = viewModel, context = context)
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CustomTimesSection(
    viewModel: AddMedicationViewModel,
    context: android.content.Context
) {
    val times = viewModel.customTimesList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(LuminaNavyLight)
            .padding(16.dp)
    ) {
        Text(
            "Your Custom Times",
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                color      = LuminaNavy
            )
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "Add up to 4 times when you take this medication.",
            style = MaterialTheme.typography.bodySmall,
            color = LuminaNavy.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(12.dp))

        // ── List of added times ───────────────────────────────────────────
        times.forEachIndexed { index, (hour, minute) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(LuminaNavy.copy(alpha = 0.1f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Schedule, null,
                    tint     = LuminaNavy,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "%02d:%02d".format(hour, minute),
                    style    = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color      = LuminaNavy
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick  = { viewModel.removeCustomTime(index) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Close, "Remove time",
                        tint     = LuminaNavy.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (index < times.size - 1) Spacer(Modifier.height(6.dp))
        }

        // ── Add time button ───────────────────────────────────────────────
        if (times.size < 4) {
            if (times.isNotEmpty()) Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    // Pre-fill with 08:00 the first time; otherwise last time + 4 h
                    val defaultHour = if (times.isEmpty()) 8 else minOf(times.last().first + 4, 22)
                    val defaultMin  = if (times.isEmpty()) 0 else times.last().second
                    TimePickerDialog(
                        context,
                        { _, h, m -> viewModel.addCustomTime(h, m) },
                        defaultHour, defaultMin,
                        true   // 24-hour clock
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(10.dp),
                border   = BorderStroke(1.5.dp, LuminaNavy.copy(alpha = 0.35f))
            ) {
                Icon(Icons.Default.Add, null, tint = LuminaNavy, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (times.isEmpty()) "Add a Time" else "Add Another Time",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color      = LuminaNavy,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        } else {
            if (times.isNotEmpty()) Spacer(Modifier.height(8.dp))
            Text(
                "Maximum of 4 custom times reached.",
                style = MaterialTheme.typography.bodySmall,
                color = LuminaNavy.copy(alpha = 0.6f)
            )
        }
    }
}

// ── Step 3: Review ─────────────────────────────────────────────────────────

@Composable
private fun StepReview(viewModel: AddMedicationViewModel) {
    Column {
        Text(
            "Review & Save",
            style = MaterialTheme.typography.headlineMedium.copy(color = LuminaNavy, fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Check the details before saving.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        // Show photo preview in review if selected
        viewModel.photoPath?.let { path ->
            AsyncImage(
                model              = File(path as String),
                contentDescription = "Medication photo",
                modifier           = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale       = ContentScale.Crop
            )
            Spacer(Modifier.height(16.dp))
        }

        ReviewRow("Medication", viewModel.medicationName)
        Spacer(Modifier.height(10.dp))
        ReviewRow("Dose", viewModel.dose)
        Spacer(Modifier.height(10.dp))

        // Show all selected routines
        val routines = viewModel.selectedRoutines.sortedBy { it.ordinal }
        ReviewRow(
            label = if (routines.size == 1) "Routine" else "Routines",
            value = routines.joinToString(" · ") { it.displayName }
        )

        // Show custom times if CUSTOM was selected
        val customTimes = viewModel.customTimesList()
        if (customTimes.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ReviewRow(
                label = "Custom Times",
                value = customTimes.joinToString("  ·  ") { "%02d:%02d".format(it.first, it.second) }
            )
        }

        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value         = viewModel.notes,
            onValueChange = { viewModel.notes = it },
            label         = { Text("Notes (optional)") },
            placeholder   = { Text("e.g. Take with water") },
            modifier      = Modifier.fillMaxWidth(),
            textStyle     = MaterialTheme.typography.bodyLarge,
            maxLines      = 3,
            shape         = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LuminaNavyLight)
            .padding(16.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(
                color      = LuminaNavy.copy(alpha = 0.6f),
                fontWeight = FontWeight.Bold
            )
        )
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(color = LuminaNavy))
    }
}
