package com.routinemed.app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow
import com.routinemed.app.ui.theme.NavyHeaderGradient
import com.routinemed.app.ui.viewmodel.AuthUiState
import com.routinemed.app.ui.viewmodel.AuthViewModel

@Composable
fun RegisterScreen(
    onRegistered: () -> Unit,
    onNavigateBack: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var name            by remember { mutableStateOf("") }
    var email           by remember { mutableStateOf("") }
    var password        by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    LaunchedEffect(state) {
        if (state is AuthUiState.Success) {
            viewModel.resetState()
            onRegistered()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyHeaderGradient)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp)
    ) {
        Spacer(Modifier.height(52.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onNavigateBack) {
                Icon(Icons.Default.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            "Create Account",
            style = MaterialTheme.typography.headlineLarge.copy(
                color = LuminaYellow, fontWeight = FontWeight.Bold
            )
        )
        Text(
            "Join RoutineMed",
            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.7f))
        )

        Spacer(Modifier.height(40.dp))

        OutlinedTextField(
            value         = name,
            onValueChange = { name = it },
            label         = { Text("Full Name") },
            modifier      = Modifier.fillMaxWidth().height(72.dp),
            singleLine    = true,
            shape         = RoundedCornerShape(14.dp),
            colors        = OutlinedTextFieldDefaults.colors(
                focusedTextColor     = Color.White,
                unfocusedTextColor   = Color.White,
                focusedLabelColor    = LuminaYellow,
                unfocusedLabelColor  = Color.White.copy(alpha = 0.7f),
                focusedBorderColor   = LuminaYellow,
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                cursorColor          = LuminaYellow
            )
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value           = email,
            onValueChange   = { email = it },
            label           = { Text("Email") },
            modifier        = Modifier.fillMaxWidth().height(72.dp),
            singleLine      = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape           = RoundedCornerShape(14.dp),
            colors          = OutlinedTextFieldDefaults.colors(
                focusedTextColor     = Color.White,
                unfocusedTextColor   = Color.White,
                focusedLabelColor    = LuminaYellow,
                unfocusedLabelColor  = Color.White.copy(alpha = 0.7f),
                focusedBorderColor   = LuminaYellow,
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                cursorColor          = LuminaYellow
            )
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value                = password,
            onValueChange        = { password = it },
            label                = { Text("Password") },
            modifier             = Modifier.fillMaxWidth().height(72.dp),
            singleLine           = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions      = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape                = RoundedCornerShape(14.dp),
            colors               = OutlinedTextFieldDefaults.colors(
                focusedTextColor     = Color.White,
                unfocusedTextColor   = Color.White,
                focusedLabelColor    = LuminaYellow,
                unfocusedLabelColor  = Color.White.copy(alpha = 0.7f),
                focusedBorderColor   = LuminaYellow,
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                cursorColor          = LuminaYellow
            )
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value                = confirmPassword,
            onValueChange        = { confirmPassword = it },
            label                = { Text("Confirm Password") },
            modifier             = Modifier.fillMaxWidth().height(72.dp),
            singleLine           = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions      = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape                = RoundedCornerShape(14.dp),
            isError              = confirmPassword.isNotEmpty() && password != confirmPassword,
            colors               = OutlinedTextFieldDefaults.colors(
                focusedTextColor     = Color.White,
                unfocusedTextColor   = Color.White,
                focusedLabelColor    = LuminaYellow,
                unfocusedLabelColor  = Color.White.copy(alpha = 0.7f),
                focusedBorderColor   = LuminaYellow,
                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                errorBorderColor     = MaterialTheme.colorScheme.error,
                errorLabelColor      = MaterialTheme.colorScheme.error,
                cursorColor          = LuminaYellow
            )
        )
        if (confirmPassword.isNotEmpty() && password != confirmPassword) {
            Text("Passwords don't match", color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        }

        if (state is AuthUiState.Error) {
            Spacer(Modifier.height(12.dp))
            Text(
                (state as AuthUiState.Error).message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(32.dp))

        val canSubmit = name.isNotBlank() && email.isNotBlank() &&
                password.length >= 6 && password == confirmPassword

        if (state is AuthUiState.Loading) {
            CircularProgressIndicator(color = LuminaYellow, modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            Button(
                onClick  = { viewModel.register(email, password, name) },
                enabled  = canSubmit,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
            ) {
                Text("CREATE ACCOUNT", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}
