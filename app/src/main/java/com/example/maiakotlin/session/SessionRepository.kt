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

/**
 * Transactional JSON storage inspired by session_repository.dart:
 * Writes to .pending first and rotates .previous before replacing active.json.
 */
class SessionRepository(private val rootDir: File) {
    private val activeFile = File(rootDir, "active.json")
    private val gamesDir = File(rootDir, "games").apply { mkdirs() }
    private var activeId: String? = null

    fun saveActive(board: BoardState, playerIsWhite: Boolean, elo: Int) {
        val id = activeId ?: System.currentTimeMillis().toString().also { activeId = it }
        val json = JSONObject().apply {
            put("id", id)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("result", "Incomplete")
        }
        writeTransactional(activeFile, json.toString())
    }

    fun archiveCompleted(board: BoardState, playerIsWhite: Boolean, elo: Int, result: GameResult) {
        val id = activeId ?: System.currentTimeMillis().toString()
        val json = JSONObject().apply {
            put("id", id)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("result", result.pgnTag)
        }
        writeTransactional(File(gamesDir, "$id.json"), json.toString())
        activeFile.delete()
        activeId = null
    }

    fun archiveIncomplete(board: BoardState, playerIsWhite: Boolean, elo: Int) {
        val id = activeId ?: System.currentTimeMillis().toString()
        val json = JSONObject().apply {
            put("id", id)
            put("updatedAt", System.currentTimeMillis())
            put("playerIsWhite", playerIsWhite)
            put("elo", elo)
            put("fen", board.toFen())
            put("moves", board.moveHistory.joinToString(" "))
            put("result", "Incomplete")
        }
        writeTransactional(File(gamesDir, "$id.json"), json.toString())
        activeFile.delete()
        activeId = null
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