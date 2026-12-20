package com.example.maiakotlin.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.caverock.androidsvg.SVG
import com.example.maiakotlin.chess.ChessPiece
import com.example.maiakotlin.chess.PieceRole
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class PieceExtractionResult(
    val success: Boolean,
    val extractedCount: Int,
    val targetDir: File,
    val message: String
)

object PieceSetExtractor {
    private const val TAG = "PieceSetExtractor"
    private const val MAX_ENTRY_BYTES = 8L * 1024L * 1024L

    private val supportedExtensions = setOf("svg", "png", "webp", "jpg", "jpeg")

    fun customPieceDir(context: Context): File =
        File(context.filesDir, "piece_sets/custom")

    fun extractFromUri(
        context: Context,
        uri: Uri,
        displayName: String
    ): PieceExtractionResult {
        val targetDir = customPieceDir(context).apply {
            deleteRecursively()
            mkdirs()
        }

        var extractedCount = 0

        val streamOpenedAndRead: Boolean = runCatching {
            val rawInput = context.contentResolver.openInputStream(uri) ?: return@runCatching false
            rawInput.use { input ->
                val buffered = input.buffered()
                val isZip = isZipStream(buffered, displayName)

                if (isZip) {
                    ZipInputStream(buffered).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val normalized = normalizePieceFileName(entry.name)
                                if (normalized != null) {
                                    val outFile = File(targetDir, normalized)
                                    val written = copyBounded(zip, outFile)
                                    if (written > 0L) {
                                        extractedCount++
                                    } else {
                                        outFile.delete()
                                    }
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
                    val written = copyBounded(buffered, outFile)
                    if (written > 0L) {
                        extractedCount++
                    } else {
                        outFile.delete()
                    }
                }
                true
            }
        }.getOrElse { err ->
            Log.e(TAG, "Failed to extract piece set from $uri ($displayName)", err)
            false
        }

        if (!streamOpenedAndRead || extractedCount == 0) {
            return PieceExtractionResult(
                success = false,
                extractedCount = 0,
                targetDir = targetDir,
                message = "Could not extract piece files from $displayName"
            )
        }

        return PieceExtractionResult(
            success = true,
            extractedCount = extractedCount,
            targetDir = targetDir,
            message = "Extracted $extractedCount piece files"
        )
    }

    fun clearExtracted(context: Context) {
        customPieceDir(context).deleteRecursively()
    }

    fun loadAllBitmaps(
        context: Context,
        sizePx: Int = 256,
        cachePrefix: String = "default"
    ): Map<ChessPiece, ImageBitmap> {
        val dir = customPieceDir(context)
        if (!dir.exists() || !dir.isDirectory) return emptyMap()

        val result = mutableMapOf<ChessPiece, ImageBitmap>()
        for (isWhite in listOf(true, false)) {
            for (role in PieceRole.entries) {
                val piece = ChessPiece(isWhite, role)
                loadPieceBitmap(dir, piece, sizePx, cachePrefix)?.let { bmp ->
                    result[piece] = bmp
                }
            }
        }
        return result
    }

    fun loadPieceBitmap(
        dir: File,
        piece: ChessPiece,
        sizePx: Int = 256,
        cachePrefix: String = "default"
    ): ImageBitmap? {
        val sidePrefix = if (piece.isWhite) "w" else "b"
        val roleChar = piece.role.symbol.lowercaseChar()
        val baseStem = "$sidePrefix$roleChar"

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
            }.getOrElse { err ->
                Log.e(TAG, "Raster decode failed for ${file.name} ($cachePrefix)", err)
                null
            }
        }
    }

    fun normalizePieceFileName(rawName: String): String? {
        val clean = rawName
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
        if (clean.isEmpty() || clean.startsWith("._")) return null

        val ext = clean.substringAfterLast('.', "").lowercase()
        if (ext !in supportedExtensions) return null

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

    private fun isZipStream(input: InputStream, displayName: String): Boolean {
        if (displayName.lowercase().endsWith(".zip")) return true
        if (!input.markSupported()) return false
        input.mark(4)
        val header = ByteArray(4)
        val read = input.read(header)
        input.reset()
        if (read < 2) return false
        return header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
    }

    private fun copyBounded(input: InputStream, outFile: File): Long {
        var total = 0L
        val buffer = ByteArray(8192)
        FileOutputStream(outFile).use { out ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_ENTRY_BYTES) {
                    throw IllegalStateException("Piece entry exceeds max size: ${outFile.name}")
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    private fun decodeSvgToBitmap(file: File, sizePx: Int): Bitmap? {
        return runCatching {
            FileInputStream(file).use { input ->
                val svg = SVG.getFromInputStream(input)
                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)

                val viewBox = svg.documentViewBox
                if (viewBox != null && viewBox.width() > 0f && viewBox.height() > 0f) {
                    // Render at the SVG's own viewBox size first, then fit into sizePx x sizePx
                    // so AndroidSVG doesn't clip before our canvas scale/translate.
                    svg.setDocumentWidth(viewBox.width())
                    svg.setDocumentHeight(viewBox.height())

                    val scale = minOf(sizePx / viewBox.width(), sizePx / viewBox.height())
                    val dx = (sizePx - viewBox.width() * scale) * 0.5f - viewBox.left * scale
                    val dy = (sizePx - viewBox.height() * scale) * 0.5f - viewBox.top * scale
                    canvas.save()
                    canvas.translate(dx, dy)
                    canvas.scale(scale, scale)
                    svg.renderToCanvas(canvas)
                    canvas.restore()
                } else {
                    svg.setDocumentWidth(sizePx.toFloat())
                    svg.setDocumentHeight(sizePx.toFloat())
                    svg.renderToCanvas(canvas)
                }
                bitmap
            }
        }.getOrElse { err ->
            Log.e(TAG, "SVG decode failed for ${file.name}", err)
            null
        }
    }
}