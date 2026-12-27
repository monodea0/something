package com.example.maiakotlin

import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

enum class TournamentBracket(
    val title: String,
    val subtitle: String,
    val maiaElos: List<Int>,
    val allowMirrorMatches: Boolean = false,
    val isUnlocked: (Int) -> Boolean = { _ -> true }
) {
    ClubCircuit(
        title = "Club Circuit",
        subtitle = "1100–1400 • Entry ladder",
        maiaElos = listOf(1100, 1200, 1300, 1400)
    ),
    Intermediate(
        title = "Intermediate",
        subtitle = "1300–1700 • Mixed field",
        maiaElos = listOf(1300, 1500, 1600, 1700),
        isUnlocked = { tElo -> tElo >= 1300 }
    ),
    Masters(
        title = "Masters",
        subtitle = "1700–2100 • Contenders",
        maiaElos = listOf(1700, 1900, 2000, 2100),
        isUnlocked = { tElo -> tElo >= 1700 }
    ),
    WorldChampionship(
        title = "World Championship",
        subtitle = "Top Maias + mirror clones",
        maiaElos = listOf(1900, 1900, 2100, 2100, 2300, 2500),
        allowMirrorMatches = true,
        isUnlocked = { tElo -> tElo >= 1900 }
    )
}

data class HikaruPlayer(
    val id: String = "hikaru",
    val name: String = "Hikaru",
    val elo: Int = 2600
)

data class TournamentPlayer(
    val id: String,
    val name: String,
    val elo: Int,
    val isHuman: Boolean = false
)

data class TournamentPairing(
    val id: String,
    val round: Int,
    val white: TournamentPlayer,
    val black: TournamentPlayer,
    val result: String? = null // "1-0", "0-1", "1/2-1/2"
)

data class TournamentStanding(
    val player: TournamentPlayer,
    val points: Double,
    val played: Int
)

object TournamentController {

    const val TOURNAMENT_DURATION_MS = 3L * 24L * 60L * 60L * 1000L

    fun shouldSpawnHikaru(completedTournaments: Int, cadence: Int = 3): Boolean {
        val safeCadence = cadence.coerceAtLeast(1)
        return completedTournaments > 0 && completedTournaments % safeCadence == 0
    }

    fun remainingMillis(startTimeMs: Long?, nowMs: Long = System.currentTimeMillis()): Long {
        if (startTimeMs == null || startTimeMs <= 0L) return TOURNAMENT_DURATION_MS
        return (TOURNAMENT_DURATION_MS - (nowMs - startTimeMs)).coerceAtLeast(0L)
    }

    fun formatRemainingDuration(remainingMs: Long): String {
        val totalHours = remainingMs / (60L * 60L * 1000L)
        val days = totalHours / 24L
        val hours = totalHours % 24L
        return if (days > 0L) "${days}d ${hours}h left" else "${hours}h left"
    }

    fun createHikaruPairing(
        round: Int,
        humanId: String = "human",
        humanName: String = "You",
        humanElo: Int = 1500,
        hikaruColor: Boolean = true
    ): TournamentPairing {
        val hikaruSpec = HikaruPlayer()
        val hikaru = TournamentPlayer(hikaruSpec.id, hikaruSpec.name, hikaruSpec.elo, isHuman = false)
        val human = TournamentPlayer(humanId, humanName, humanElo, isHuman = true)
        val (w, b) = if (hikaruColor) hikaru to human else human to hikaru
        return TournamentPairing(
            id = "hikaru_r${round}_${w.id}_${b.id}",
            round = round,
            white = w,
            black = b
        )
    }

    fun injectHikaruPairing(
        pairings: List<TournamentPairing>,
        humanName: String = "You",
        humanElo: Int = 1500,
        hikaruColor: Boolean = Random.nextBoolean()
    ): List<TournamentPairing> {
        if (pairings.any { it.white.id == "hikaru" || it.black.id == "hikaru" }) {
            return pairings
        }
        val finalRound = (pairings.maxOfOrNull { it.round } ?: 1) + 1
        val hikaruMatch = createHikaruPairing(
            round = finalRound,
            humanName = humanName,
            humanElo = humanElo,
            hikaruColor = hikaruColor
        )
        return pairings + hikaruMatch
    }

    fun bracketNeedsHikaru(bracket: TournamentBracket): Boolean {
        return bracket == TournamentBracket.ClubCircuit || bracket == TournamentBracket.Intermediate
    }

    fun createRoundRobin(
        humanName: String = "You",
        humanElo: Int = 1500,
        bracket: TournamentBracket = TournamentBracket.ClubCircuit,
        maiaElos: List<Int> = bracket.maiaElos,
        shuffleSeats: Boolean = false
    ): List<TournamentPairing> {
        val players = mutableListOf(
            TournamentPlayer("human", humanName, humanElo, isHuman = true)
        )

        val counts = mutableMapOf<Int, Int>()
        maiaElos.forEach { elo ->
            val idx = (counts[elo] ?: 0) + 1
            counts[elo] = idx
            val label = if (maiaElos.count { it == elo } > 1) {
                "Maia $elo #$idx"
            } else {
                "Maia $elo"
            }
            players.add(TournamentPlayer("maia_${elo}_$idx", label, elo, isHuman = false))
        }

        if (shuffleSeats && players.size > 2) {
            val human = players.first()
            val rest = players.drop(1).shuffled(Random(System.nanoTime()))
            players.clear()
            players.add(human)
            players.addAll(rest)
        }

        if (players.size % 2 != 0) {
            players.add(TournamentPlayer("bye", "BYE", 0, isHuman = false))
        }

        val n = players.size
        val rounds = n - 1
        val half = n / 2
        val rotation = players.toMutableList()
        val pairings = mutableListOf<TournamentPairing>()

        for (r in 0 until rounds) {
            for (i in 0 until half) {
                val p1 = rotation[i]
                val p2 = rotation[n - 1 - i]
                if (p1.id != "bye" && p2.id != "bye") {
                    val (w, b) = if (r % 2 == 0) p1 to p2 else p2 to p1
                    val roundNum = r + 1
                    pairings.add(
                        TournamentPairing(
                            id = "r${roundNum}_${w.id}_${b.id}_$i",
                            round = roundNum,
                            white = w,
                            black = b
                        )
                    )
                }
            }
            val last = rotation.removeAt(n - 1)
            rotation.add(1, last)
        }

        if (bracket.allowMirrorMatches && pairings.none { it.white.elo == it.black.elo && !it.white.isHuman && !it.black.isHuman }) {
            val clones = players.filter { !it.isHuman && it.id != "bye" }
                .groupBy { it.elo }
                .values
                .firstOrNull { it.size >= 2 }
            if (clones != null) {
                val lastRound = (pairings.maxOfOrNull { it.round } ?: 1) + 1
                pairings.add(
                    TournamentPairing(
                        id = "mirror_${lastRound}_${clones[0].id}_${clones[1].id}",
                        round = lastRound,
                        white = clones[0],
                        black = clones[1]
                    )
                )
            }
        }

        return pairings
    }

    fun simulateAiMatches(
        pairings: List<TournamentPairing>,
        overwriteExisting: Boolean = false,
        rng: Random = Random(System.nanoTime())
    ): List<TournamentPairing> {
        return pairings.map { pairing ->
            val isHumanMatch = pairing.white.isHuman || pairing.black.isHuman
            if (isHumanMatch || (!overwriteExisting && pairing.result != null)) {
                pairing
            } else {
                pairing.copy(result = rollMatchResult(pairing.white.elo, pairing.black.elo, rng))
            }
        }
    }

    private fun rollMatchResult(whiteElo: Int, blackElo: Int, rng: Random): String {
        val expectedWhite = 1.0 / (1.0 + 10.0.pow((blackElo - whiteElo) / 400.0))
        val drawChance = (0.24 - (abs(whiteElo - blackElo) / 2500.0)).coerceIn(0.06, 0.26)
        val roll = rng.nextDouble()

        return when {
            roll < drawChance -> "1/2-1/2"
            roll < drawChance + (1.0 - drawChance) * expectedWhite -> "1-0"
            else -> "0-1"
        }
    }

    fun computeStandings(pairings: List<TournamentPairing>): List<TournamentStanding> {
        val points = mutableMapOf<String, Double>()
        val played = mutableMapOf<String, Int>()
        val players = mutableMapOf<String, TournamentPlayer>()

        pairings.forEach { p ->
            players[p.white.id] = p.white
            players[p.black.id] = p.black
            points.putIfAbsent(p.white.id, 0.0)
            points.putIfAbsent(p.black.id, 0.0)
            played.putIfAbsent(p.white.id, 0)
            played.putIfAbsent(p.black.id, 0)

            when (p.result) {
                "1-0" -> {
                    points[p.white.id] = (points[p.white.id] ?: 0.0) + 1.0
                    played[p.white.id] = (played[p.white.id] ?: 0) + 1
                    played[p.black.id] = (played[p.black.id] ?: 0) + 1
                }
                "0-1" -> {
                    points[p.black.id] = (points[p.black.id] ?: 0.0) + 1.0
                    played[p.white.id] = (played[p.white.id] ?: 0) + 1
                    played[p.black.id] = (played[p.black.id] ?: 0) + 1
                }
                "1/2-1/2" -> {
                    points[p.white.id] = (points[p.white.id] ?: 0.0) + 0.5
                    points[p.black.id] = (points[p.black.id] ?: 0.0) + 0.5
                    played[p.white.id] = (played[p.white.id] ?: 0) + 1
                    played[p.black.id] = (played[p.black.id] ?: 0) + 1
                }
            }
        }

        return players.values
            .map { player ->
                TournamentStanding(
                    player = player,
                    points = points[player.id] ?: 0.0,
                    played = played[player.id] ?: 0
                )
            }
            .sortedWith(
                compareByDescending<TournamentStanding> { it.points }
                    .thenByDescending { it.player.elo }
            )
    }
}
