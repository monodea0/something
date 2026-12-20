package com.example.maiakotlin

import kotlin.random.Random

enum class TournamentBracket(
    val title: String,
    val subtitle: String,
    val maiaElos: List<Int>,
    val allowMirrorMatches: Boolean = false
) {
    NoobOpen(
        title = "Noob Open",
        subtitle = "1100–1400 • Entry ladder",
        maiaElos = listOf(1100, 1200, 1300, 1400)
    ),
    ClubCircuit(
        title = "Club Circuit",
        subtitle = "1300–1700 • Mixed field",
        maiaElos = listOf(1300, 1500, 1600, 1700)
    ),
    Masters(
        title = "Masters",
        subtitle = "1700–2100 • Contenders",
        maiaElos = listOf(1700, 1900, 2000, 2100)
    ),
    WorldChampionship(
        title = "World Championship",
        subtitle = "Top Maias + mirror clones",
        maiaElos = listOf(1900, 1900, 2100, 2100, 2300, 2500),
        allowMirrorMatches = true
    )
}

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
    /**
     * Generates a single round-robin schedule using the circle method,
     * giving every Maia entry a unique slot ID so mirror brackets (e.g. two 1900s) work cleanly.
     */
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

        // In mirror brackets, add a showcase mirror match in the final round if none exists.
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
