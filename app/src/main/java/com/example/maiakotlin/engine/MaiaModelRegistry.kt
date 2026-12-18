package com.example.maiakotlin.engine

import java.io.File

/**
 * Describes the Elo calibration range and metadata of a Maia ONNX model.
 *
 * Why this exists:
 * - First-generation Maia-1 checkpoints only cover 1100..1900 (step 100).
 * - Maia-3 checkpoints cover 600..2600 (step 100).
 * - The app can infer a profile from the filename/metadata (or let the user pick
 *   one manually) and clamp the Elo slider + inference inputs to that range.
 */
enum class MaiaModelKind(
    val displayName: String,
    val minElo: Int,
    val maxElo: Int,
    val stepElo: Int,
    val defaultElo: Int
) {
    MAIA_1(
        displayName = "Maia-1 (Gen 1)",
        minElo = 1100,
        maxElo = 1900,
        stepElo = 100,
        defaultElo = 1500
    ),
    MAIA_3(
        displayName = "Maia-3",
        minElo = 600,
        maxElo = 2600,
        stepElo = 100,
        defaultElo = 1500
    ),
    CUSTOM(
        displayName = "Custom ONNX",
        minElo = 600,
        maxElo = 2600,
        stepElo = 100,
        defaultElo = 1500
    );

    fun clampElo(elo: Int): Int = elo.coerceIn(minElo, maxElo)

    companion object {
        /**
         * Best-effort detection from filename and ONNX input metadata.
         * Falls back to MAIA_3 / CUSTOM so the user is never blocked from importing.
         */
        fun detectFrom(fileName: String, inputNames: Set<String>, hasHistory97: Boolean): MaiaModelKind {
            val lower = fileName.lowercase()
            return when {
                "maia-1" in lower || "maia1" in lower || "gen1" in lower -> MAIA_1
                "maia-3" in lower || "maia3" in lower || hasHistory97 -> MAIA_3
                "elo_self" in inputNames || "elo_oppo" in inputNames -> MAIA_3
                else -> CUSTOM
            }
        }
    }
}

data class ImportedModelInfo(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val kind: MaiaModelKind,
    val inputNames: List<String>,
    val expectsHistory97: Boolean,
    val warning: String? = null
)

object MaiaModelStorage {
    private const val MODELS_DIR = "maia_models"
    private const val ACTIVE_MODEL_FILE = "active_model.onnx"

    fun modelsDir(filesDir: File): File =
        File(filesDir, MODELS_DIR).apply { mkdirs() }

    fun activeModelFile(filesDir: File): File =
        File(modelsDir(filesDir), ACTIVE_MODEL_FILE)
}