package com.example.maiakotlin.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class BoardTheme(
    val lightTileColor: Color = Color(0xFFF0D9B5),
    val darkTileColor: Color = Color(0xFFB58863),
    val pieceSetName: String = "cburnett" // Default Lichess set name
)

object BoardThemePrefs {
    private const val PREFS_NAME = "board_theme_prefs"
    private const val KEY_LIGHT_TILE = "light_tile_argb"
    private const val KEY_DARK_TILE = "dark_tile_argb"
    private const val KEY_PIECE_SET = "piece_set_name"

    fun load(context: Context): BoardTheme {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaultLight = Color(0xFFF0D9B5).toArgb()
        val defaultDark = Color(0xFFB58863).toArgb()

        val lightArgb = prefs.getInt(KEY_LIGHT_TILE, defaultLight)
        val darkArgb = prefs.getInt(KEY_DARK_TILE, defaultDark)
        val pieceSet = prefs.getString(KEY_PIECE_SET, "cburnett") ?: "cburnett"

        return BoardTheme(
            lightTileColor = Color(lightArgb),
            darkTileColor = Color(darkArgb),
            pieceSetName = pieceSet
        )
    }

    fun save(context: Context, theme: BoardTheme) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_LIGHT_TILE, theme.lightTileColor.toArgb())
            .putInt(KEY_DARK_TILE, theme.darkTileColor.toArgb())
            .putString(KEY_PIECE_SET, theme.pieceSetName)
            .apply()
    }
}