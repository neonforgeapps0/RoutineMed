package com.routinemed.app.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.routinemed.app.data.remote.models.UserDocument
import com.routinemed.app.data.remote.models.UserPrivateDocument
import com.routinemed.app.safety.AppDiagnosticsLogger
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

sealed class AuthResult {
    data class Success(val user: FirebaseUser) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

@Singleton
class AuthService @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val appDiagnosticsLogger: AppDiagnosticsLogger
) {
    companion object {
        private const val TAG = "AuthService"
    }

    /** Emits the current Firebase user whenever auth state changes (null = signed out). */
    val currentUser: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    val isSignedIn: Boolean get() = auth.currentUser != null
    val userId: String? get() = auth.currentUser?.uid

    /** Maps a Firebase Auth exception to a short, plain-English message. */
    private fun friendlyAuthError(e: Exception): String {
        val code = (e as? FirebaseAuthException)?.errorCode ?: ""
        // Also check message text as a fallback for newer SDK consolidated codes
        val msg  = e.message?.lowercase() ?: ""
        return when {
            code == "ERROR_INVALID_EMAIL"         ||
            msg.contains("invalid email")          -> "That email address doesn't look right. Please check it and try again."

            code == "ERROR_EMAIL_ALREADY_IN_USE"  ||
            msg.contains("email address is already in use") -> "An account with this email already exists. Please sign in instead."

            code == "ERROR_WEAK_PASSWORD"         ||
            msg.contains("password should be at least") -> "Your password needs to be at least 6 characters long."

            // INVALID_CREDENTIAL covers wrong password + no account found in newer Firebase SDK
            code == "ERROR_WRONG_PASSWORD"        ||
            code == "ERROR_USER_NOT_FOUND"        ||
            code == "ERROR_INVALID_CREDENTIAL"    ||
            msg.contains("credential is incorrect") ||
            msg.contains("no user record")         -> "Your email or password is incorrect. Please check them and try again."

            code == "ERROR_USER_DISABLED"          -> "This account has been disabled. Please contact your pharmacy or carer for help."

            code == "ERROR_TOO_MANY_REQUESTS"     ||
            msg.contains("too many")               -> "Too many attempts. Please wait a few minutes and try again."

            msg.contains("network")               ||
            msg.contains("unable to resolve")      -> "No internet connection found. Please check your Wi-Fi or mobile data and try again."

            else -> "Something went wrong. Please try again, or ask someone to help you."
        }
    }

    private fun redactEmail(email: String): String {
        val parts = email.split("@")
        if (parts.size != 2) return "redacted"
        val local = parts[0]
        val domain = parts[1]
        val safeLocal = when {
            local.isEmpty() -> "*"
            local.length == 1 -> "*"
            else -> "${local.first()}***"
        }
        return "$safeLocal@$domain"
    }

    /** Register with email + password, then create Firestore user document. */
    suspend fun register(
        email: String,
        password: String,
        displayName: String
    ): AuthResult = try {
        val result = auth.createUserWithEmailAndPassword(email, password).await()
        val user = result.user!!
        val doc = UserDocument(
            userId = user.uid,
            displayName = displayName
        )
        val privateDoc = UserPrivateDocument(
            userId = user.uid,
            email = email
        )
        firestore.collection("users").document(user.uid).set(doc).await()
        firestore.collection("user_private").document(user.uid).set(privateDoc).await()
        AuthResult.Success(user)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Registration failed",
            e,
            mapOf("emailHint" to redactEmail(email))
        )
        AuthResult.Error(friendlyAuthError(e))
    }

    /** Sign in with email + password. */
    suspend fun signIn(email: String, password: String): AuthResult = try {
        val result = auth.signInWithEmailAndPassword(email, password).await()
        AuthResult.Success(result.user!!)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Sign-in failed",
            e,
            mapOf("emailHint" to redactEmail(email))
        )
        AuthResult.Error(friendlyAuthError(e))
    }

    fun signOut() = auth.signOut()

    /** Fetch the Firestore user document for the currently signed-in user. */
    suspend fun fetchUserDocument(userId: String): UserDocument? = try {
        migrateLegacyPrivateFieldsIfNeeded(userId)
        val snap = firestore.collection("users").document(userId).get().await()
        snap.toObject(UserDocument::class.java)
    } catch (e: Exception) {
        appDiagnosticsLogger.logFailure(
            TAG,
            "Could not fetch user document",
            e,
            mapOf("userId" to userId)
        )
        null
    }

    /** Persist roles for the user (called after RoleSelectionScreen). */
    suspend fun saveRoles(userId: String, roles: List<String>) {
        try {
            firestore.collection("users").document(userId)
                .update("roles", roles).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not save roles",
                e,
                mapOf("userId" to userId)
            )
        }
    }

    suspend fun updateDisplayName(userId: String, displayName: String): Boolean {
        return try {
            firestore.collection("users").document(userId)
                .update("displayName", displayName)
                .await()

            auth.currentUser?.updateProfile(
                UserProfileChangeRequest.Builder()
                    .setDisplayName(displayName)
                    .build()
            )?.await()

            true
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not update display name",
                e,
                mapOf("userId" to userId)
            )
            false
        }
    }

    /** Save or refresh the FCM device token for push notifications. */
    suspend fun saveFcmToken(userId: String, token: String) {
        try {
            migrateLegacyPrivateFieldsIfNeeded(userId)
            firestore.collection("user_private").document(userId)
                .set(
                    mapOf(
                        "userId" to userId,
                        "fcmToken" to token
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            appDiagnosticsLogger.logFailure(
                TAG,
                "Could not save FCM token",
                e,
                mapOf("userId" to userId)
            )
        }
    }

    private suspend fun migrateLegacyPrivateFieldsIfNeeded(userId: String) {
        val userRef = firestore.collection("users").document(userId)
        val privateRef = firestore.collection("user_private").document(userId)
        val privateSnap = privateRef.get().await()
        if (privateSnap.exists()) return

        val userSnap = userRef.get().await()
        if (!userSnap.exists()) return
        val data = userSnap.data ?: return

        val email = data["email"] as? String ?: ""
        val fcmToken = data["fcmToken"] as? String ?: ""
        val inviteCode = data["inviteCode"] as? String ?: ""
        val inviteCodeExpiry = (data["inviteCodeExpiry"] as? Number)?.toLong() ?: 0L
        if (email.isBlank() && fcmToken.isBlank() && inviteCode.isBlank() && inviteCodeExpiry == 0L) return

        privateRef.set(
            UserPrivateDocument(
                userId = userId,
                email = email,
                fcmToken = fcmToken,
                inviteCode = inviteCode,
                inviteCodeExpiry = inviteCodeExpiry
            )
        ).await()

        val updates = mutableMapOf<String, Any>(
            "email" to FieldValue.delete(),
            "fcmToken" to FieldValue.delete(),
            "inviteCode" to FieldValue.delete(),
            "inviteCodeExpiry" to FieldValue.delete()
        )
        userRef.update(updates).await()

        appDiagnosticsLogger.logInfo(
            TAG,
            "Migrated legacy private user fields into user_private",
            mapOf("userId" to userId)
        )
    }
}
