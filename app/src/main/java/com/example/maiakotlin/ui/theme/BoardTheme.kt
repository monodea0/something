package com.example.maiakotlin.ui.theme

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.example.maiakotlin.chess.ChessPiece
import java.io.File

data class BoardTheme(
    val lightTileColor: Color = Color(0xFF4A4238),
    val darkTileColor: Color = Color(0xFF231F1C),
    val pieceSetName: String = "cburnett"
)

data class PieceImportResult(
    val success: Boolean,
    val importedCount: Int,
    val message: String
)

object BoardThemePrefs {
    private const val PREFS_NAME = "board_theme_prefs"
    private const val KEY_LIGHT_TILE = "light_tile_argb"
    private const val KEY_DARK_TILE = "dark_tile_argb"
    private const val KEY_PIECE_SET = "piece_set_name"
    private const val KEY_PIECE_LABEL = "piece_set_label"

    private val bitmapCache = mutableMapOf<String, Map<ChessPiece, ImageBitmap>>()

    var currentTheme by mutableStateOf(
        BoardTheme(
            lightTileColor = Color(0xFF4A4238),
            darkTileColor = Color(0xFF231F1C),
            pieceSetName = "cburnett"
        )
    )
        private set

    var pieceRevision by mutableIntStateOf(0)
        private set

    var pieceSetLabel by mutableStateOf("Default pieces • Tap to import")
        private set

    fun init(context: Context) {
        currentTheme = load(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        pieceSetLabel = prefs.getString(
            KEY_PIECE_LABEL,
            if (currentTheme.pieceSetName == "custom") {
                "Custom piece set active • Tap to replace"
            } else {
                "Default pieces • Tap to import"
            }
        ) ?: "Default pieces • Tap to import"
    }

    fun bumpPieceRevision() {
        bitmapCache.clear()
        pieceRevision++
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

    fun saveAndApply(context: Context, theme: BoardTheme, label: String? = null) {
        val setChanged = currentTheme.pieceSetName != theme.pieceSetName
        currentTheme = theme
        if (setChanged) {
            bitmapCache.clear()
            pieceRevision++
        }
        if (label != null) {
            pieceSetLabel = label
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_LIGHT_TILE, theme.lightTileColor.toArgb())
            .putInt(KEY_DARK_TILE, theme.darkTileColor.toArgb())
            .putString(KEY_PIECE_SET, theme.pieceSetName)
            .apply {
                if (label != null) putString(KEY_PIECE_LABEL, label)
            }
            .apply()
    }

    fun customPieceDir(context: Context): File =
        PieceSetExtractor.customPieceDir(context)

    fun importPieceSetFromUri(
        context: Context,
        uri: Uri,
        displayName: String
    ): PieceImportResult {
        val extracted = PieceSetExtractor.extractFromUri(context, uri, displayName)
        if (!extracted.success || extracted.extractedCount == 0) {
            return PieceImportResult(
                success = false,
                importedCount = 0,
                message = extracted.message
            )
        }

        bitmapCache.clear()
        val label = "Custom: $displayName (${extracted.extractedCount} pieces) • Tap to replace"
        val updatedTheme = currentTheme.copy(pieceSetName = "custom")
        saveAndApply(context, updatedTheme, label = label)
        pieceRevision++

        return PieceImportResult(
            success = true,
            importedCount = extracted.extractedCount,
            message = "Imported ${extracted.extractedCount} custom piece files"
        )
    }

    fun resetToDefaultPieces(context: Context) {
        PieceSetExtractor.clearExtracted(context)
        bitmapCache.clear()
        val updatedTheme = currentTheme.copy(pieceSetName = "cburnett")
        saveAndApply(context, updatedTheme, label = "Default pieces • Tap to import")
        pieceRevision++
    }

    fun customPieceBitmap(
        context: Context,
        piece: ChessPiece,
        sizePx: Int = 256
    ): ImageBitmap? {
        if (currentTheme.pieceSetName != "custom") return null
        val map = loadAllCustomPieceBitmaps(context, sizePx)
        return map[piece]
    }

    fun loadAllCustomPieceBitmaps(
        context: Context,
        sizePx: Int = 256
    ): Map<ChessPiece, ImageBitmap> {
        if (currentTheme.pieceSetName != "custom") return emptyMap()
        val cacheKey = "${pieceRevision}_$sizePx"
        bitmapCache[cacheKey]?.let { return it }

        val loaded = PieceSetExtractor.loadAllBitmaps(
            context = context,
            sizePx = sizePx,
            cachePrefix = cacheKey
        )
        bitmapCache[cacheKey] = loaded
        return loaded
    }
}