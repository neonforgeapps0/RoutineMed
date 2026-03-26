package com.routinemed.app.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.OutlinedButton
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
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onNavigateToRegister: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var email    by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(state) {
        if (state is AuthUiState.Success) {
            viewModel.resetState()
            onLoginSuccess()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyHeaderGradient)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "RoutineMed",
            style = MaterialTheme.typography.displaySmall.copy(
                color = LuminaYellow, fontWeight = FontWeight.Bold
            )
        )
        Text(
            "Your medication companion",
            style = MaterialTheme.typography.bodyLarge.copy(color = Color.White.copy(alpha = 0.7f))
        )

        Spacer(Modifier.height(48.dp))

        OutlinedTextField(
            value           = email,
            onValueChange   = { email = it },
            label           = { Text("Email") },
            modifier        = Modifier.fillMaxWidth().height(72.dp),
            singleLine      = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape           = RoundedCornerShape(14.dp),
            colors          = OutlinedTextFieldDefaults.colors(
                focusedTextColor       = Color.White,
                unfocusedTextColor     = Color.White,
                focusedLabelColor      = LuminaYellow,
                unfocusedLabelColor    = Color.White.copy(alpha = 0.7f),
                focusedBorderColor     = LuminaYellow,
                unfocusedBorderColor   = Color.White.copy(alpha = 0.5f),
                cursorColor            = LuminaYellow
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
                focusedTextColor       = Color.White,
                unfocusedTextColor     = Color.White,
                focusedLabelColor      = LuminaYellow,
                unfocusedLabelColor    = Color.White.copy(alpha = 0.7f),
                focusedBorderColor     = LuminaYellow,
                unfocusedBorderColor   = Color.White.copy(alpha = 0.5f),
                cursorColor            = LuminaYellow
            )
        )

        if (state is AuthUiState.Error) {
            Spacer(Modifier.height(12.dp))
            Text(
                (state as AuthUiState.Error).message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(Modifier.height(32.dp))

        if (state is AuthUiState.Loading) {
            CircularProgressIndicator(color = LuminaYellow)
        } else {
            Button(
                onClick  = { viewModel.signIn(email, password) },
                enabled  = email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape    = RoundedCornerShape(14.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = LuminaYellow, contentColor = LuminaNavy)
            ) {
                Text("SIGN IN", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick  = onNavigateToRegister,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape    = RoundedCornerShape(14.dp),
                border   = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f))
            ) {
                Text("CREATE ACCOUNT", style = MaterialTheme.typography.titleSmall.copy(color = Color.White))
            }
        }

        Spacer(Modifier.height(40.dp))
    }
}
