// Path: app/src/main/java/com/example/maiakotlin/Glicko2.kt
package com.example.maiakotlin

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

data class Glicko2Rating(
    val rating: Double = 1500.0,
    val rd: Double = 350.0,
    val volatility: Double = 0.06
)

data class Glicko2Match(
    val opponentRating: Double,
    val opponentRd: Double,
    val score: Double
)

object Glicko2 {
    private const val SCALE = 173.7178
    private const val EPSILON = 1e-6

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
            rating = 1500.0 + SCALE * muPrime,
            rd = (SCALE * phiPrime).coerceIn(30.0, 350.0),
            volatility = sigmaPrime
        )
    }
}