package com.example.maiakotlin.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.caverock.androidsvg.SVG
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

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

    private val bitmapCache = mutableMapOf<String, ImageBitmap>()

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
        File(context.filesDir, "piece_sets/custom")

    fun importPieceSetFromUri(
        context: Context,
        uri: Uri,
        displayName: String
    ): PieceImportResult {
        val targetDir = customPieceDir(context).apply {
            deleteRecursively()
            mkdirs()
        }

        val lowerName = displayName.lowercase()
        var importedCount = 0

        val readOk: Boolean = runCatching {
            context.contentResolver.openInputStream(uri)?.use { rawInput ->
                if (lowerName.endsWith(".zip")) {
                    ZipInputStream(rawInput.buffered()).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val rawFileName = File(entry.name).name
                                val normalized = normalizePieceFileName(rawFileName)
                                if (normalized != null) {
                                    val outFile = File(targetDir, normalized)
                                    FileOutputStream(outFile).use { out ->
                                        zip.copyTo(out)
                                    }
                                    if (outFile.length() > 0L) importedCount++
                                }
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                } else {
                    val normalized = normalizePieceFileName(displayName)
                        ?: File(displayName).name.ifBlank { "piece.svg" }
                    val outFile = File(targetDir, normalized)
                    FileOutputStream(outFile).use { out ->
                        rawInput.copyTo(out)
                    }
                    if (outFile.length() > 0L) importedCount++
                }
                true
            } ?: false
        }.getOrDefault(false)

        if (!readOk || importedCount == 0) {
            return PieceImportResult(
                success = false,
                importedCount = 0,
                message = "Could not read piece files from $displayName"
            )
        }

        bitmapCache.clear()
        val label = "Custom: $displayName ($importedCount pieces) • Tap to replace"
        val updatedTheme = currentTheme.copy(pieceSetName = "custom")
        saveAndApply(context, updatedTheme, label = label)
        pieceRevision++

        return PieceImportResult(
            success = true,
            importedCount = importedCount,
            message = "Imported $importedCount custom piece files"
        )
    }

    fun resetToDefaultPieces(context: Context) {
        customPieceDir(context).deleteRecursively()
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
        val sidePrefix = if (piece.isWhite) "w" else "b"
        val roleChar = piece.role.symbol.lowercaseChar()
        val baseStem = "$sidePrefix$roleChar"

        val cacheKey = "${pieceRevision}_${baseStem}_$sizePx"
        bitmapCache[cacheKey]?.let { return it }

        val dir = customPieceDir(context)
        if (!dir.exists()) return null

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

        val decoded = if (file.extension.equals("svg", ignoreCase = true)) {
            decodeSvgToBitmap(file, sizePx)?.asImageBitmap()
        } else {
            runCatching {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
            }.getOrNull()
        }

        if (decoded != null) {
            bitmapCache[cacheKey] = decoded
        }
        return decoded
    }

    fun loadAllCustomPieceBitmaps(context: Context, sizePx: Int = 256): Map<ChessPiece, ImageBitmap> {
        if (currentTheme.pieceSetName != "custom") return emptyMap()
        val map = mutableMapOf<ChessPiece, ImageBitmap>()
        for (isWhite in listOf(true, false)) {
            for (role in PieceRole.entries) {
                val piece = ChessPiece(isWhite, role)
                customPieceBitmap(context, piece, sizePx)?.let { bmp ->
                    map[piece] = bmp
                }
            }
        }
        return map
    }

    private fun normalizePieceFileName(rawName: String): String? {
        val clean = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext !in setOf("svg", "png", "webp", "jpg", "jpeg")) return null

        val stem = clean.substringBeforeLast('.').lowercase().replace('-', '_')
        val mappedStem = when (stem) {
            "wp", "white_pawn", "w_pawn", "pawn_w" -> "wp"
            "wn", "white_knight", "w_knight", "knight_w" -> "wn"
            "wb", "white_bishop", "w_bishop", "bishop_w" -> "wb"
            "wr", "white_rook", "w_rook", "rook_w" -> "wr"
            "wq", "white_queen", "w_queen", "queen_w" -> "wq"
            "wk", "white_king", "w_king", "king_w" -> "wk"
            "bp", "black_pawn", "b_pawn", "pawn_b" -> "bp"
            "bn", "black_knight", "b_knight", "knight_b" -> "bn"
            "bb", "black_bishop", "b_bishop", "bishop_b" -> "bb"
            "br", "black_rook", "b_rook", "rook_b" -> "br"
            "bq", "black_queen", "b_queen", "queen_b" -> "bq"
            "bk", "black_king", "b_king", "king_b" -> "bk"
            else -> stem
        }
        val safeExt = if (ext == "jpeg") "jpg" else ext
        return "$mappedStem.$safeExt"
    }

    private fun decodeSvgToBitmap(file: File, sizePx: Int): Bitmap? {
        return runCatching {
            FileInputStream(file).use { input ->
                val svg = SVG.getFromInputStream(input)
                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)

                val viewBox = svg.documentViewBox
                if (viewBox != null && viewBox.width() > 0f && viewBox.height() > 0f) {
                    val scale = minOf(sizePx / viewBox.width(), sizePx / viewBox.height())
                    val dx = (sizePx - viewBox.width() * scale) * 0.5f - viewBox.left * scale
                    val dy = (sizePx - viewBox.height() * scale) * 0.5f - viewBox.top * scale
                    canvas.translate(dx, dy)
                    canvas.scale(scale, scale)
                    svg.renderToCanvas(canvas)
                } else {
                    svg.setDocumentWidth(sizePx.toFloat())
                    svg.setDocumentHeight(sizePx.toFloat())
                    svg.renderToCanvas(canvas)
                }
                bitmap
            }
        }.getOrNull()
    }
}
