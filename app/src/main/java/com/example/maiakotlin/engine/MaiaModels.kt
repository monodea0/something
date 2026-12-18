package com.example.maiakotlin.engine

import java.io.File

/**
 * Metadata and Elo rules for the actually installed Maia ONNX model.
 *
 * - Maia-1 models (like maia-1100.onnx) output 1858 move logits (Lc0/Maia policy head)
 *   and represent a single Elo checkpoint (e.g. 1100).
 * - Maia-3 models output 4352 move logits and support Elo ranges (e.g. 600..2600).
 */
enum class MaiaModelKind(
    val displayName: String,
    val expectedMoveLogits: Int,
    val defaultMinElo: Int,
    val defaultMaxElo: Int,
    val defaultElo: Int
) {
    MAIA_1(
        displayName = "Maia-1",
        expectedMoveLogits = 1858,
        defaultMinElo = 1100,
        defaultMaxElo = 1900,
        defaultElo = 1100
    ),
    MAIA_3(
        displayName = "Maia-3",
        expectedMoveLogits = 4352,
        defaultMinElo = 600,
        defaultMaxElo = 2600,
        defaultElo = 1500
    ),
    CUSTOM(
        displayName = "Custom ONNX",
        expectedMoveLogits = 4352,
        defaultMinElo = 600,
        defaultMaxElo = 2600,
        defaultElo = 1500
    );

    companion object {
        fun detectFrom(
            fileName: String,
            inputNames: Set<String>,
            hasHistory97: Boolean,
            outputMoveLogitsSize: Int? = null
        ): MaiaModelKind {
            val lower = fileName.lowercase()
            return when {
                outputMoveLogitsSize == 1858 -> MAIA_1
                outputMoveLogitsSize == 4352 -> MAIA_3
                "maia-1" in lower || "maia1" in lower || "gen1" in lower -> MAIA_1
                "/input/planes" in inputNames && "elo_self" !in inputNames -> MAIA_1
                "maia-3" in lower || "maia3" in lower || hasHistory97 -> MAIA_3
                "elo_self" in inputNames || "elo_oppo" in inputNames -> MAIA_3
                else -> CUSTOM
            }
        }

        fun extractAssignedElo(fileName: String): Int? {
            val match = Regex("""(?<!\d)(600|700|800|900|1000|1100|1200|1300|1400|1500|1600|1700|1800|1900|2000|2100|2200|2300|2400|2500|2600)(?!\d)""")
                .find(fileName)
            return match?.value?.toIntOrNull()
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
    val moveLogitsSize: Int,
    val fixedElo: Int? = null,
    val minElo: Int = kind.defaultMinElo,
    val maxElo: Int = kind.defaultMaxElo,
    val warning: String? = null
) {
    val isSingleElo: Boolean get() = fixedElo != null

    fun clampElo(elo: Int): Int {
        fixedElo?.let { return it }
        return elo.coerceIn(minElo, maxElo)
    }
}

data class MaiaOutcome(
    val winProb: Float,
    val drawProb: Float,
    val lossProb: Float
) {
    companion object {
        fun fromLogits(logits: FloatArray): MaiaOutcome {
            if (logits.size < 3) return MaiaOutcome(0.33f, 0.34f, 0.33f)
            val maxVal = maxOf(logits[0], logits[1], logits[2])
            val e0 = kotlin.math.exp((logits[0] - maxVal).toDouble()).toFloat()
            val e1 = kotlin.math.exp((logits[1] - maxVal).toDouble()).toFloat()
            val e2 = kotlin.math.exp((logits[2] - maxVal).toDouble()).toFloat()
            val sum = (e0 + e1 + e2).coerceAtLeast(1e-6f)
            return MaiaOutcome(e0 / sum, e1 / sum, e2 / sum)
        }
    }
}

data class MaiaInferenceResult(
    val moveLogits: FloatArray,
    val outcome: MaiaOutcome? = null
)

data class MaiaPlaySettings(
    val temperature: Float = 1.0f,
    val topP: Float = 0.95f
) {
    fun forFen(fen: String): MaiaPlaySettings = this
}

object MaiaModelStorage {
    private const val MODELS_DIR = "maia_models"
    private const val ACTIVE_MODEL_FILE = "active_model.onnx"

    fun modelsDir(filesDir: File): File =
        File(filesDir, MODELS_DIR).apply { mkdirs() }

    fun activeModelFile(filesDir: File): File =
        File(modelsDir(filesDir), ACTIVE_MODEL_FILE)
}