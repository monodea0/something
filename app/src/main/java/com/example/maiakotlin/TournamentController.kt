package com.example.maiakotlin

data class TournamentPlayer(
    val id: String,
    val name: String,
    val elo: Int,
    val isHuman: Boolean = false
)

data class TournamentPairing(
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
     * Generates a single round-robin schedule using the circle method.
     */
    fun createRoundRobin(
        humanName: String = "You",
        humanElo: Int = 1500,
        maiaElos: List<Int> = listOf(1100, 1300, 1500, 1700, 1900)
    ): List<TournamentPairing> {
        val players = mutableListOf(
            TournamentPlayer("human", humanName, humanElo, isHuman = true)
        )
        maiaElos.forEach { elo ->
            players.add(TournamentPlayer("maia_$elo", "Maia $elo", elo, isHuman = false))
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
                    pairings.add(TournamentPairing(round = r + 1, white = w, black = b))
                }
            }
            val last = rotation.removeAt(n - 1)
            rotation.add(1, last)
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
            .sortedWith(compareByDescending<TournamentStanding> { it.points }.thenByDescending { it.player.elo })
    }
}