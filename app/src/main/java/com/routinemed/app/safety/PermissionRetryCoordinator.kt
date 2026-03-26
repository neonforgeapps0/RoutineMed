package com.routinemed.app.safety

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PermissionRetryCoordinator @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val PREFS_NAME = "permission_retry_state"
        private const val COOLDOWN_MS = 24L * 60L * 60L * 1000L
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun shouldPrompt(type: PermissionEducationType, currentlyGranted: Boolean): Boolean {
        if (currentlyGranted) {
            markResolved(type)
            return false
        }
        val state = getState(type)
        val now = System.currentTimeMillis()
        val lastRelevant = maxOf(state.lastDeferredAt, state.lastAttemptAt, state.lastPromptAt)
        return lastRelevant == 0L || now - lastRelevant >= COOLDOWN_MS
    }

    fun markPromptShown(type: PermissionEducationType) {
        prefs.edit().putLong(key(type, "last_prompt_at"), System.currentTimeMillis()).apply()
    }

    fun markDeferred(type: PermissionEducationType) {
        prefs.edit().putLong(key(type, "last_deferred_at"), System.currentTimeMillis()).apply()
    }

    fun markAttempted(type: PermissionEducationType) {
        prefs.edit().putLong(key(type, "last_attempt_at"), System.currentTimeMillis()).apply()
    }

    fun markResolved(type: PermissionEducationType) {
        prefs.edit()
            .putLong(key(type, "last_resolved_at"), System.currentTimeMillis())
            .remove(key(type, "last_prompt_at"))
            .remove(key(type, "last_deferred_at"))
            .remove(key(type, "last_attempt_at"))
            .apply()
    }

    fun getState(type: PermissionEducationType): PermissionFollowUpState {
        return PermissionFollowUpState(
            lastPromptAt = prefs.getLong(key(type, "last_prompt_at"), 0L),
            lastDeferredAt = prefs.getLong(key(type, "last_deferred_at"), 0L),
            lastAttemptAt = prefs.getLong(key(type, "last_attempt_at"), 0L),
            lastResolvedAt = prefs.getLong(key(type, "last_resolved_at"), 0L)
        )
    }

    private fun key(type: PermissionEducationType, suffix: String): String {
        return "${type.name.lowercase()}_$suffix"
    }
}
