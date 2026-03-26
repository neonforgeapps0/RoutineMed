package com.routinemed.app.accessibility

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TTSManager @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "TTSManager"
        private const val UTTERANCE_REMINDER = "reminder"
    }

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val pendingUtterances = mutableListOf<String>()

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.getDefault())
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.UK)
                Log.w(TAG, "Default locale not supported, falling back to en-GB")
            }
            tts?.setSpeechRate(0.85f)  // Slightly slower for elderly users
            tts?.setPitch(1.0f)
            isInitialized = true
            // Speak any pending utterances
            pendingUtterances.forEach { speakNow(it) }
            pendingUtterances.clear()
            Log.d(TAG, "TTS initialized successfully")
        } else {
            Log.e(TAG, "TTS initialization failed with status: $status")
        }
    }

    fun speakReminder(medicationName: String, dose: String, routineLabel: String) {
        val message = "Time to take your medication. $medicationName. $dose. $routineLabel."
        speak(message)
    }

    fun speak(text: String) {
        if (!isInitialized) {
            pendingUtterances.add(text)
            return
        }
        speakNow(text)
    }

    private fun speakNow(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_REMINDER)
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
    }
}
