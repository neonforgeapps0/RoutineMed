package com.routinemed.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppCheckInitializer @Inject constructor() {

    fun initialize(context: Context) {
        val firebaseAppCheck = FirebaseAppCheck.getInstance()
        val providerFactory = if (context.isDebugBuild()) {
            createDebugProviderFactory() ?: PlayIntegrityAppCheckProviderFactory.getInstance()
        } else {
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }
        firebaseAppCheck.installAppCheckProviderFactory(providerFactory)
        Log.i(TAG, "Firebase App Check initialized with ${providerFactory.javaClass.simpleName}")
    }

    private fun createDebugProviderFactory(): AppCheckProviderFactory? {
        return runCatching {
            val factoryClass = Class.forName(
                "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"
            )
            val getInstance = factoryClass.getMethod("getInstance")
            getInstance.invoke(null) as AppCheckProviderFactory
        }.onFailure {
            Log.w(TAG, "Debug App Check provider unavailable, falling back to Play Integrity", it)
        }.getOrNull()
    }

    private fun Context.isDebugBuild(): Boolean {
        return applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    }

    private companion object {
        private const val TAG = "AppCheckInitializer"
    }
}
