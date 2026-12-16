package com.example.maiakotlin.rating

import android.content.Context
import kotlin.math.*

data class RatingPoint(
    val timestampMillis: Long,
    val rating: Double,
    val rd: Double
)

class Glicko2Manager(context: Context) {
    private val prefs = context.getSharedPreferences("glicko2_ladder", Context.MODE_PRIVATE)

    var currentRating: Double = prefs.getFloat("rating", 1500f).toDouble()
        private set
    var currentRd: Double = prefs.getFloat("rd", 200f).toDouble()
        private set
    var currentVolatility: Double = prefs.getFloat("vol", 0.06f).toDouble()
        private set

    var history: List<RatingPoint> = loadHistory()
        private set

    fun recordMatch(opponentRating: Double, score: Double, opponentRd: Double = 60.0) {
        val scale = 173.7178
        val mu = (currentRating - 1500.0) / scale
        val phi = currentRd / scale
        val muJ = (opponentRating - 1500.0) / scale
        val phiJ = opponentRd / scale

        val g = 1.0 / sqrt(1.0 + 3.0 * phiJ * phiJ / (PI * PI))
        val expected = 1.0 / (1.0 + exp(-g * (mu - muJ)))
        val v = 1.0 / (g * g * expected * (1.0 - expected))
        val delta = v * g * (score - expected)

        val phiStar = sqrt(phi * phi + currentVolatility * currentVolatility)
        val newPhi = 1.0 / sqrt(1.0 / (phiStar * phiStar) + 1.0 / v)
        val newMu = mu + newPhi * newPhi * g * (score - expected)

        currentRating = (newMu * scale + 1500.0).coerceIn(400.0, 3000.0)
        currentRd = (newPhi * scale).coerceIn(30.0, 350.0)

        val updatedHistory = (history + RatingPoint(System.currentTimeMillis(), currentRating, currentRd))
            .takeLast(50)
        history = updatedHistory
        persist()
    }

    private fun persist() {
        val serialized = history.joinToString(";") { "${it.timestampMillis},${it.rating},${it.rd}" }
        prefs.edit()
            .putFloat("rating", currentRating.toFloat())
            .putFloat("rd", currentRd.toFloat())
            .putFloat("vol", currentVolatility.toFloat())
            .putString("history", serialized)
            .apply()
    }

    private fun loadHistory(): List<RatingPoint> {
        val raw = prefs.getString("history", null)
        if (raw.isNullOrBlank()) {
            return listOf(RatingPoint(System.currentTimeMillis(), currentRating, currentRd))
        }
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split(",")
            if (parts.size == 3) {
                RatingPoint(
                    timestampMillis = parts[0].toLongOrNull() ?: return@mapNotNull null,
                    rating = parts[1].toDoubleOrNull() ?: return@mapNotNull null,
                    rd = parts[2].toDoubleOrNull() ?: return@mapNotNull null
                )
            } else null
        }
    }
}