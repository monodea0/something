package com.example.maiakotlin.session

import com.example.maiakotlin.chess.BoardState
import com.example.maiakotlin.chess.GameResult
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecentSession(
    val id: String,
    val title: String,
    val resultLabel: String,
    val dateLabel: String,
    val fen: String,
    val moves: String
)

data class ActiveSessionSnapshot(
    val id: String,
    val modeKey: String,
    val playerIsWhite: Boolean,
    val elo: Int,
    val fen: String,
    val moves: String,
    val whiteTimeMillis: Long,
    val blackTimeMillis: Long
)

/**
 * Transactional JSON storage inspired by session_repository.dart:
 * Writes to .pending first and rotates .previous before replacing active files.
 */
class SessionRepository(private val rootDir: File) {
    private val gamesDir = File(rootDir, "games").apply { mkdirs() }
    private val activeIds = mutableMapOf<String, String>()

    private fun normalizeMode(modeKey: String): String =
        if (modeKey.equals("rated", ignoreCase = true)) "rated" else "unrated"

    private fun activeFileFor(modeKey: String): File =
        File(rootDir, "active_${normalizeMode(modeKey)}.json")

    fun saveActive(
        board: BoardState,
        playerIsWhite: Boolean,
        elo: Int,
        modeKey: String = "unrated",
        whiteTimeMillis: Long = 0L,
        blackTimeMillis: Long = 0L
    ) {
        val mode = normalizeMode(modeKey)
        val id = activeIds[mode] ?: loadActive(mode)?.id ?: System.currentTimeMillis().toString()
        activeIds[mode] = id
        val json = JSONObject().apply {
            put("id", id)
            put("modeKey", mode)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("whiteTimeMillis", whiteTimeMillis)
            put("blackTimeMillis", blackTimeMillis)
            put("result", "Incomplete")
        }
        writeTransactional(activeFileFor(mode), json.toString())
    }

    fun loadActive(modeKey: String): ActiveSessionSnapshot? {
        val mode = normalizeMode(modeKey)
        val file = activeFileFor(mode)
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            val id = obj.getString("id")
            activeIds[mode] = id
            ActiveSessionSnapshot(
                id = id,
                modeKey = obj.optString("modeKey", mode),
                playerIsWhite = obj.optBoolean("playerIsWhite", true),
                elo = obj.optInt("elo", 1500),
                fen = obj.optString("fen", BoardState.INITIAL_FEN),
                moves = obj.optString("moves", ""),
                whiteTimeMillis = obj.optLong("whiteTimeMillis", 0L),
                blackTimeMillis = obj.optLong("blackTimeMillis", 0L)
            )
        }.getOrNull()
    }

    fun clearActive(modeKey: String) {
        val mode = normalizeMode(modeKey)
        val file = activeFileFor(mode)
        file.delete()
        File("${file.path}.previous").delete()
        File("${file.path}.pending").delete()
        activeIds.remove(mode)
    }

    fun archiveCompleted(
        board: BoardState,
        playerIsWhite: Boolean,
        elo: Int,
        result: GameResult,
        modeKey: String = "unrated"
    ) {
        val mode = normalizeMode(modeKey)
        val id = activeIds[mode] ?: System.currentTimeMillis().toString()
        val json = JSONObject().apply {
            put("id", id)
            put("modeKey", mode)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("result", result.pgnTag)
        }
        writeTransactional(File(gamesDir, "$id.json"), json.toString())
        clearActive(mode)
    }

    fun archiveIncomplete(
        board: BoardState,
        playerIsWhite: Boolean,
        elo: Int,
        modeKey: String = "unrated"
    ) {
        val mode = normalizeMode(modeKey)
        val id = activeIds[mode] ?: System.currentTimeMillis().toString()
        val json = JSONObject().apply {
            put("id", id)
            put("modeKey", mode)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("result", "Incomplete")
        }
        writeTransactional(File(gamesDir, "$id.json"), json.toString())
        clearActive(mode)
    }

    fun listRecent(): List<RecentSession> {
        val formatter = SimpleDateFormat("yyyy/MM/dd", Locale.US)
        val files = gamesDir.listFiles { f -> f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val elo = obj.optInt("elo", 1500)
                val isWhite = obj.optBoolean("playerIsWhite", true)
                val title = if (isWhite) "You — Maia $elo" else "Maia $elo — You"
                val updated = obj.optLong("updatedAt", 0L)
                RecentSession(
                    id = obj.getString("id"),
                    title = title,
                    resultLabel = obj.optString("result", "Incomplete"),
                    dateLabel = if (updated > 0L) formatter.format(Date(updated)) else "Unknown",
                    fen = obj.optString("fen", BoardState.INITIAL_FEN),
                    moves = obj.optString("moves", "")
                )
            }.getOrNull()
        }.sortedByDescending { it.id }
    }

    fun delete(id: String) {
        File(gamesDir, "$id.json").delete()
        File(gamesDir, "$id.json.previous").delete()
        File(gamesDir, "$id.json.pending").delete()
    }

    private fun writeTransactional(target: File, payload: String) {
        target.parentFile?.mkdirs()
        val pending = File("${target.path}.pending")
        val previous = File("${target.path}.previous")
        pending.writeText(payload)
        if (target.exists()) {
            previous.delete()
            target.renameTo(previous)
        }
        pending.renameTo(target)
    }
}
