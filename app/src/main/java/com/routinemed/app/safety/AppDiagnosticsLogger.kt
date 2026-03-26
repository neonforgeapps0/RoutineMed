package com.routinemed.app.safety

import android.util.Log
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppDiagnosticsLogger @Inject constructor() {

    fun logInfo(category: String, message: String, extras: Map<String, Any?> = emptyMap()) {
        Log.i(category, format(message, extras))
    }

    fun logWarning(category: String, message: String, extras: Map<String, Any?> = emptyMap()) {
        Log.w(category, format(message, extras))
    }

    fun logFailure(
        category: String,
        message: String,
        throwable: Throwable? = null,
        extras: Map<String, Any?> = emptyMap()
    ) {
        Log.e(category, format(message, extras), throwable)
    }

    private fun format(message: String, extras: Map<String, Any?>): String {
        if (extras.isEmpty()) return message
        return buildString {
            append(message)
            append(" | ")
            append(
                extras.entries.joinToString(", ") { (key, value) ->
                    "$key=$value"
                }
            )
        }
    }
}
