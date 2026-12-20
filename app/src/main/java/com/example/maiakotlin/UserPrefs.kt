package com.example.maiakotlin

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object UserPrefs {
    private const val PREFS_NAME = "maia_user_prefs"
    private const val KEY_USERNAME = "username"

    private var appContext: Context? = null

    var username by mutableStateOf("Dea")
        private set

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            val prefs = appContext!!.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            username = prefs.getString(KEY_USERNAME, "Dea")?.trim().orEmpty().ifEmpty { "Dea" }
        }
    }

    fun setUsername(name: String) {
        val cleaned = name.trim().ifEmpty { "Dea" }
        username = cleaned
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putString(KEY_USERNAME, cleaned)
            ?.apply()
    }

    fun formatPgnHeaders(
        whiteIsHuman: Boolean,
        humanElo: Int,
        maiaElo: Int,
        result: String = "*",
        event: String = "Maia Kotlin"
    ): String {
        val humanLabel = username.ifBlank { "Dea" }
        val maiaLabel = "Maia $maiaElo"
        val whiteName = if (whiteIsHuman) humanLabel else maiaLabel
        val blackName = if (whiteIsHuman) maiaLabel else humanLabel
        val whiteElo = if (whiteIsHuman) humanElo else maiaElo
        val blackElo = if (whiteIsHuman) maiaElo else humanElo

        return buildString {
            appendLine("[Event \"$event\"]")
            appendLine("[White \"$whiteName\"]")
            appendLine("[Black \"$blackName\"]")
            appendLine("[WhiteElo \"$whiteElo\"]")
            appendLine("[BlackElo \"$blackElo\"]")
            appendLine("[Result \"$result\"]")
        }
    }
}
