package com.example.maiakotlin.rating

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class RatingPool(val key: String, val displayName: String) {
    Bullet("bullet", "Bullet"),
    Blitz("blitz", "Blitz"),
    Rapid("rapid", "Rapid"),
    Unlimited("unlimited", "Unlimited")
}

data class Glicko2Rating(
    val rating: Double = 1500.0,
    val rd: Double = 350.0,
    val volatility: Double = 0.06
)

data class Glicko2Match(
    val opponentRating: Double,
    val opponentRd: Double,
    val score: Double // 1.0 = win, 0.5 = draw, 0.0 = loss
)

data class RatingPoint(
    val rating: Double,
    val rd: Double = 350.0,
    val volatility: Double = 0.06,
    val gameIndex: Int = 0,
    val label: String = "",
    val timestampMs: Long = 0L
) {
    constructor(timestampMs: Long, rating: Double) : this(
        rating = rating,
        rd = 350.0,
        volatility = 0.06,
        gameIndex = timestampMs.toInt(),
        label = "",
        timestampMs = timestampMs
    )
}

object Glicko2 {
    private const val SCALE = 173.7178
    private const val EPSILON = 1e-6
    private const val PREFS_NAME = "maia_glicko2_ladder"
    private const val KEY_RATING = "rating"
    private const val KEY_RD = "rd"
    private const val KEY_VOLATILITY = "volatility"
    private const val KEY_HISTORY = "history"
    private const val KEY_CONSECUTIVE_WINS = "consecutive_wins"
    private const val RD_DECAY_FACTOR = 1.02
    private const val MAX_RD = 350.0

    private fun g(phi: Double): Double =
        1.0 / sqrt(1.0 + (3.0 * phi * phi) / (PI * PI))

    private fun e(mu: Double, muJ: Double, phiJ: Double): Double =
        1.0 / (1.0 + exp(-g(phiJ) * (mu - muJ)))

    fun update(
        player: Glicko2Rating,
        matches: List<Glicko2Match>,
        tau: Double = 0.5
    ): Glicko2Rating {
        val mu = (player.rating - 1500.0) / SCALE
        val phi = player.rd / SCALE
        val sigma = player.volatility

        if (matches.isEmpty()) {
            val phiStar = sqrt(phi * phi + sigma * sigma)
            return player.copy(rd = (phiStar * SCALE).coerceAtMost(350.0))
        }

        val oppMu = matches.map { (it.opponentRating - 1500.0) / SCALE }
        val oppPhi = matches.map { it.opponentRd / SCALE }

        var invV = 0.0
        var sumGScoreDiff = 0.0
        for (i in matches.indices) {
            val gVal = g(oppPhi[i])
            val eVal = e(mu, oppMu[i], oppPhi[i])
            invV += gVal * gVal * eVal * (1.0 - eVal)
            sumGScoreDiff += gVal * (matches[i].score - eVal)
        }
        val v = 1.0 / invV
        val delta = v * sumGScoreDiff

        val a = ln(sigma * sigma)
        fun f(x: Double): Double {
            val ex = exp(x)
            val phi2 = phi * phi
            val denom = phi2 + v + ex
            val term1 = (ex * (delta * delta - phi2 - v - ex)) / (2.0 * denom * denom)
            val term2 = (x - a) / (tau * tau)
            return term1 - term2
        }

        var bigA = a
        var bigB: Double
        if (delta * delta > phi * phi + v) {
            bigB = ln(delta * delta - phi * phi - v)
        } else {
            var k = 1.0
            while (f(a - k * tau) < 0.0) {
                k += 1.0
            }
            bigB = a - k * tau
        }

        var fA = f(bigA)
        var fB = f(bigB)
        var guards = 0
        while (abs(bigB - bigA) > EPSILON && guards < 200) {
            val c = bigA + (bigA - bigB) * fA / (fB - fA)
            val fC = f(c)
            if (fC * fB <= 0.0) {
                bigA = bigB
                fA = fB
            } else {
                fA /= 2.0
            }
            bigB = c
            fB = fC
            guards++
        }

        val sigmaPrime = exp(bigA / 2.0)
        val phiStar = sqrt(phi * phi + sigmaPrime * sigmaPrime)
        val phiPrime = 1.0 / sqrt(1.0 / (phiStar * phiStar) + 1.0 / v)
        val muPrime = mu + phiPrime * phiPrime * sumGScoreDiff

        return Glicko2Rating(
            rating = (1500.0 + SCALE * muPrime).coerceIn(100.0, 3500.0),
            rd = (SCALE * phiPrime).coerceIn(30.0, 3500.0),
            volatility = sigmaPrime
        )
    }

    private fun streakMultiplier(streak: Int): Double {
        return when (streak) {
            1 -> 1.0
            2 -> 1.1
            3 -> 1.2
            4 -> 1.3
            else -> 1.5
        }
    }

    fun recordGame(
        context: Context,
        opponentRating: Double,
        score: Double,
        opponentRd: Double = 60.0,
        tau: Double = 0.5,
        pool: RatingPool = RatingPool.Rapid,
        takebacksUsed: Int = 0
    ): Pair<Glicko2Rating, List<RatingPoint>> {
        if (pool == RatingPool.Unlimited) {
            return loadRating(context, pool) to loadHistory(context, pool)
        }
        val prefs = prefs(context)
        val current = loadRating(context, pool)
        val history = loadHistory(context, pool).toMutableList()

        // --- RD decay across consecutive games ---
        val decayedRd = (current.rd * RD_DECAY_FACTOR).coerceAtMost(MAX_RD)
        val decayedCurrent = current.copy(rd = decayedRd)

        // --- Win-streak tracking ---
        val streakKey = KEY_CONSECUTIVE_WINS + "_${pool.key}"
        val currentStreak = prefs.getInt(streakKey, 0)

        val rawUpdated = update(
            player = decayedCurrent,
            matches = listOf(
                Glicko2Match(
                    opponentRating = opponentRating,
                    opponentRd = opponentRd,
                    score = score.coerceIn(0.0, 1.0)
                )
            ),
            tau = tau
        )

        // --- Win-streak multiplier on positive rating gains ---
        var newStreak = currentStreak
        var streakMult = 1.0
        if (score >= 1.0) {
            newStreak = (currentStreak + 1).coerceAtMost(5)
            streakMult = streakMultiplier(newStreak)
        } else {
            newStreak = 0
        }

        val rawDelta = rawUpdated.rating - decayedCurrent.rating
        val streakAdjusted = if (rawDelta > 0.0) rawDelta * streakMult else rawDelta
        val takebackMult = (1.0 - 0.33 * takebacksUsed.coerceAtLeast(0)).coerceAtLeast(0.0)
        val finalDelta = streakAdjusted * takebackMult
        val updated = rawUpdated.copy(
            rating = (decayedCurrent.rating + finalDelta).coerceIn(100.0, 3500.0)
        )

        // Persist streak
        prefs.edit().putInt(streakKey, newStreak).apply()

        val nextIndex = (history.maxOfOrNull { it.gameIndex } ?: 0) + 1
        val deltaInt = (updated.rating - current.rating).roundToInt()
        val deltaLabel = if (deltaInt >= 0) "+$deltaInt" else "$deltaInt"
        history.add(
            RatingPoint(
                rating = updated.rating,
                rd = updated.rd,
                volatility = updated.volatility,
                gameIndex = nextIndex,
                label = "vs ${opponentRating.roundToInt()} ($deltaLabel)",
                timestampMs = System.currentTimeMillis()
            )
        )

        saveRating(prefs, updated, pool)
        saveHistory(prefs, history, pool)
        return updated to history
    }

    fun loadRating(context: Context, pool: RatingPool = RatingPool.Rapid): Glicko2Rating {
        val prefs = prefs(context)
        val suffix = "_${pool.key}"
        val rating = prefs.getFloat(KEY_RATING + suffix, prefs.getFloat(KEY_RATING, 1500f)).toDouble()
        val rd = prefs.getFloat(KEY_RD + suffix, prefs.getFloat(KEY_RD, 350f)).toDouble()
        val volatility = prefs.getFloat(KEY_VOLATILITY + suffix, prefs.getFloat(KEY_VOLATILITY, 0.06f)).toDouble()
        return Glicko2Rating(rating = rating, rd = rd, volatility = volatility)
    }

    fun loadHistory(context: Context, pool: RatingPool = RatingPool.Rapid): List<RatingPoint> {
        val prefs = prefs(context)
        val suffix = "_${pool.key}"
        val raw: String = prefs.getString(KEY_HISTORY + suffix, null)
            ?: (if (pool == RatingPool.Rapid) prefs.getString(KEY_HISTORY, null) else null)
            ?: ""
        if (raw.isBlank()) {
            return listOf(RatingPoint(rating = 1500.0, rd = 350.0, volatility = 0.06, gameIndex = 0, label = "Start"))
        }
        return raw.split(";").mapIndexedNotNull { fallbackIdx, entry ->
            val parts = entry.split("|")
            if (parts.size < 4) return@mapIndexedNotNull null
            val rating = parts[0].toDoubleOrNull() ?: return@mapIndexedNotNull null
            val rd = parts[1].toDoubleOrNull() ?: 350.0
            val vol = parts[2].toDoubleOrNull() ?: 0.06
            val idx = parts[3].toIntOrNull() ?: fallbackIdx
            val label = parts.getOrElse(4) { "" }
            val ts = parts.getOrElse(5) { "0" }.toLongOrNull() ?: 0L
            RatingPoint(rating = rating, rd = rd, volatility = vol, gameIndex = idx, label = label, timestampMs = ts)
        }.ifEmpty {
            listOf(RatingPoint(rating = 1500.0, rd = 350.0, volatility = 0.06, gameIndex = 0, label = "Start"))
        }
    }

    fun reset(context: Context, pool: RatingPool? = null): Pair<Glicko2Rating, List<RatingPoint>> {
        val prefs = prefs(context)
        val initial = Glicko2Rating()
        val history = listOf(RatingPoint(rating = initial.rating, rd = initial.rd, volatility = initial.volatility, gameIndex = 0, label = "Start"))
        val pools = if (pool != null) listOf(pool) else listOf(RatingPool.Bullet, RatingPool.Blitz, RatingPool.Rapid)
        pools.forEach { p ->
            saveRating(prefs, initial, p)
            saveHistory(prefs, history, p)
        }
        return initial to history
    }

    fun rating(context: Context, pool: RatingPool = RatingPool.Rapid): Double = loadRating(context, pool).rating

    fun ratingPoints(context: Context, pool: RatingPool = RatingPool.Rapid): List<RatingPoint> = loadHistory(context, pool)

    fun expectedScore(playerRating: Double, opponentRating: Double): Double =
        1.0 / (1.0 + exp((opponentRating - playerRating) / 400.0))

    fun formatRating(rating: Double): String = rating.roundToInt().toString()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun saveRating(prefs: SharedPreferences, rating: Glicko2Rating, pool: RatingPool) {
        val suffix = "_${pool.key}"
        prefs.edit()
            .putFloat(KEY_RATING + suffix, rating.rating.toFloat())
            .putFloat(KEY_RD + suffix, rating.rd.toFloat())
            .putFloat(KEY_VOLATILITY + suffix, rating.volatility.toFloat())
            .apply()
    }

    private fun saveHistory(prefs: SharedPreferences, history: List<RatingPoint>, pool: RatingPool) {
        val suffix = "_${pool.key}"
        val trimmed = history.takeLast(200)
        val serialized = trimmed.joinToString(";") { point ->
            val cleanLabel = point.label.replace(";", ",").replace("|", "/")
            "${point.rating}|${point.rd}|${point.volatility}|${point.gameIndex}|$cleanLabel|${point.timestampMs}"
        }
        prefs.edit().putString(KEY_HISTORY + suffix, serialized).apply()
    }
}

val Glicko2Rating.ratingInt: Int
    get() = rating.roundToInt()

fun List<RatingPoint>.peakRating(): Double =
    maxOfOrNull { it.rating } ?: 1500.0