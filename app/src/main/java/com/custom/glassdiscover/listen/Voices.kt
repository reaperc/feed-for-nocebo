package com.custom.glassdiscover.listen

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech

/** The app that lends its voice to everything that is read aloud here. Android asks the person which one, not this app. */
object Voices {
    /** A free one that sounds much better than most phones do. The app only names it: nothing is asked of its page before a tap. */
    const val BETTER = "app.marmalade.tts"
    const val BETTER_PAGE = "https://f-droid.org/packages/app.marmalade.tts/"
    val settings: Intent get() = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun engines(context: Context) = runCatching { context.packageManager.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0) }.getOrDefault(emptyList())

    fun hasBetter(context: Context) = engines(context).any { it.serviceInfo?.packageName == BETTER }

    /** The name of the app whose voice is used now, or nothing when the phone doesn't say. */
    fun now(context: Context): String {
        val chosen = runCatching { Settings.Secure.getString(context.contentResolver, Settings.Secure.TTS_DEFAULT_SYNTH) }.getOrNull().orEmpty()
        val one = engines(context).firstOrNull { it.serviceInfo?.packageName == chosen } ?: return ""
        return runCatching { one.loadLabel(context.packageManager).toString().trim().take(40) }.getOrDefault("")
    }
}
