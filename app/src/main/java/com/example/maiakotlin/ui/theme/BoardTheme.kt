package com.example.maiakotlin.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.caverock.androidsvg.SVG
import com.example.maiakotlin.chess.ChessPiece
import java.io.File
import java.io.FileInputStream

data class BoardTheme(
    val lightTileColor: Color = Color(0xFF4A4238),
    val darkTileColor: Color = Color(0xFF231F1C),
    val pieceSetName: String = "cburnett"
)

object BoardThemePrefs {
    private const val PREFS_NAME = "board_theme_prefs"
    private const val KEY_LIGHT_TILE = "light_tile_argb"
    private const val KEY_DARK_TILE = "dark_tile_argb"
    private const val KEY_PIECE_SET = "piece_set_name"

    // Reactive Compose state: any composable that reads `currentTheme`
    // will automatically recompose when `saveAndApply()` updates it.
    var currentTheme by mutableStateOf(
        BoardTheme(
            lightTileColor = Color(0xFF4A4238),
            darkTileColor = Color(0xFF231F1C),
            pieceSetName = "cburnett"
        )
    )
        private set

    fun init(context: Context) {
        currentTheme = load(context)
    }

    fun load(context: Context): BoardTheme {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaultLight = Color(0xFF4A4238).toArgb()
        val defaultDark = Color(0xFF231F1C).toArgb()

        val lightArgb = prefs.getInt(KEY_LIGHT_TILE, defaultLight)
        val darkArgb = prefs.getInt(KEY_DARK_TILE, defaultDark)
        val pieceSet = prefs.getString(KEY_PIECE_SET, "cburnett") ?: "cburnett"

        return BoardTheme(
            lightTileColor = Color(lightArgb),
            darkTileColor = Color(darkArgb),
            pieceSetName = pieceSet
        )
    }

    fun saveAndApply(context: Context, theme: BoardTheme) {
        currentTheme = theme
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_LIGHT_TILE, theme.lightTileColor.toArgb())
            .putInt(KEY_DARK_TILE, theme.darkTileColor.toArgb())
            .putString(KEY_PIECE_SET, theme.pieceSetName)
            .apply()
    }

    /**
     * Loads a custom chess piece image (SVG, PNG, WebP, or JPG) from
     * `filesDir/piece_sets/custom/`.
     *
     * Supports standard Lichess naming (`wp.svg`, `wn.svg`, ..., `bk.svg`)
     * as well as PNG/WebP/JPG equivalents.
     */
    fun customPieceBitmap(
        context: Context,
        piece: ChessPiece,
        sizePx: Int = 256
    ): ImageBitmap? {
        if (currentTheme.pieceSetName != "custom") return null
        val sidePrefix = if (piece.isWhite) "w" else "b"
        val roleChar = piece.role.symbol.lowercaseChar()
        val baseStem = "$sidePrefix$roleChar" // e.g., "wp", "bq", "wk"

        val dir = File(context.filesDir, "piece_sets/custom")
        if (!dir.exists()) return null

        // Check SVG first (Lichess default), then raster formats
        val candidates = listOf(
            File(dir, "$baseStem.svg"),
            File(dir, "$baseStem.png"),
            File(dir, "$baseStem.webp"),
            File(dir, "$baseStem.jpg"),
            File(dir, "${piece.toFenChar()}.svg"),
            File(dir, "${piece.toFenChar()}.png"),
            File(dir, "${piece.toFenChar().lowercaseChar()}.svg"),
            File(dir, "${piece.toFenChar().lowercaseChar()}.png")
        )

        val file = candidates.firstOrNull { it.exists() && it.length() > 0L } ?: return null

        return if (file.extension.equals("svg", ignoreCase = true)) {
            decodeSvgToBitmap(file, sizePx)?.asImageBitmap()
        } else {
            runCatching {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }
    }

    /**
     * Renders an `.svg` file into an ARGB_8888 Android Bitmap using AndroidSVG.
     */
    private fun decodeSvgToBitmap(file: File, sizePx: Int): Bitmap? {
        return runCatching {
            FileInputStream(file).use { input ->
                val svg = SVG.getFromInputStream(input)
                // Tell the SVG parser what dimensions we want it to render at
                svg.documentWidth = sizePx.toFloat()
                svg.documentHeight = sizePx.toFloat()

                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                svg.renderToCanvas(canvas)
                bitmap
            }
        }.getOrNull()
    }
}