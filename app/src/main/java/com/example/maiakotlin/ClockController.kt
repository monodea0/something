// Path: app/src/main/java/com/example/maiakotlin/ClockController.kt
package com.example.maiakotlin

import android.os.SystemClock
import java.util.Locale

enum class ClockSide {
    WHITE,
    BLACK;

    val opposite: ClockSide
        get() = if (this == WHITE) BLACK else WHITE
}

data class TimeControlSpec(
    val label: String,
    val baseMillis: Long?,
    val incrementMillis: Long = 0L
) {
    val isUnlimited: Boolean get() = baseMillis == null

    companion object {
        val presets = listOf(
            TimeControlSpec("1+0", 60_000L, 0L),
            TimeControlSpec("3+2", 180_000L, 2_000L),
            TimeControlSpec("5+0", 300_000L, 0L),
            TimeControlSpec("10+0", 600_000L, 0L),
            TimeControlSpec("15+10", 900_000L, 10_000L),
            TimeControlSpec("∞", null, 0L)
        )
    }
}

data class ClockState(
    val spec: TimeControlSpec = TimeControlSpec.presets[2],
    val whiteRemainingMs: Long? = 300_000L,
    val blackRemainingMs: Long? = 300_000L,
    val activeSide: ClockSide = ClockSide.WHITE,
    val isRunning: Boolean = false,
    val flaggedSide: ClockSide? = null,
    private val lastTickRealtimeMs: Long? = null
) {
    fun remainingFor(side: ClockSide): Long? = when (side) {
        ClockSide.WHITE -> whiteRemainingMs
        ClockSide.BLACK -> blackRemainingMs
    }

    fun isActive(side: ClockSide): Boolean = isRunning && flaggedSide == null && activeSide == side

    fun isFlagged(side: ClockSide): Boolean = flaggedSide == side

    fun formattedFor(side: ClockSide): String = formatClockMillis(remainingFor(side))

    fun start(nowMs: Long = SystemClock.elapsedRealtime()): ClockState {
        if (spec.isUnlimited || flaggedSide != null) return this
        return copy(isRunning = true, lastTickRealtimeMs = lastTickRealtimeMs ?: nowMs)
    }

    fun pause(nowMs: Long = SystemClock.elapsedRealtime()): ClockState {
        val ticked = tick(nowMs)
        return ticked.copy(isRunning = false, lastTickRealtimeMs = null)
    }

    fun resumeOnSide(side: ClockSide, nowMs: Long = SystemClock.elapsedRealtime()): ClockState {
        if (spec.isUnlimited || flaggedSide != null) return this
        val ticked = if (isRunning) tick(nowMs) else this
        return ticked.copy(
            activeSide = side,
            isRunning = true,
            lastTickRealtimeMs = nowMs
        )
    }

    fun tick(nowMs: Long = SystemClock.elapsedRealtime()): ClockState {
        if (!isRunning || spec.isUnlimited || flaggedSide != null) return this
        val last = lastTickRealtimeMs ?: return copy(lastTickRealtimeMs = nowMs)
        val elapsed = (nowMs - last).coerceAtLeast(0L)
        if (elapsed == 0L) return this

        return when (activeSide) {
            ClockSide.WHITE -> {
                val next = ((whiteRemainingMs ?: 0L) - elapsed).coerceAtLeast(0L)
                copy(
                    whiteRemainingMs = next,
                    lastTickRealtimeMs = nowMs,
                    flaggedSide = if (next == 0L) ClockSide.WHITE else null,
                    isRunning = next > 0L
                )
            }
            ClockSide.BLACK -> {
                val next = ((blackRemainingMs ?: 0L) - elapsed).coerceAtLeast(0L)
                copy(
                    blackRemainingMs = next,
                    lastTickRealtimeMs = nowMs,
                    flaggedSide = if (next == 0L) ClockSide.BLACK else null,
                    isRunning = next > 0L
                )
            }
        }
    }

    fun onMoveCommitted(movedSide: ClockSide, nowMs: Long = SystemClock.elapsedRealtime()): ClockState {
        if (spec.isUnlimited || flaggedSide != null) return this
        val ticked = if (isRunning && activeSide == movedSide) tick(nowMs) else copy(lastTickRealtimeMs = nowMs)
        if (ticked.flaggedSide != null) return ticked

        val inc = spec.incrementMillis
        val nextWhite = if (movedSide == ClockSide.WHITE) {
            (ticked.whiteRemainingMs ?: 0L) + inc
        } else {
            ticked.whiteRemainingMs
        }
        val nextBlack = if (movedSide == ClockSide.BLACK) {
            (ticked.blackRemainingMs ?: 0L) + inc
        } else {
            ticked.blackRemainingMs
        }
        val nextTurn = movedSide.opposite

        return ticked.copy(
            whiteRemainingMs = nextWhite,
            blackRemainingMs = nextBlack,
            activeSide = nextTurn,
            isRunning = true,
            lastTickRealtimeMs = nowMs
        )
    }

    fun reset(nowMs: Long = SystemClock.elapsedRealtime()): ClockState =
        fromSpec(spec).let { if (isRunning) it.start(nowMs) else it }

    companion object {
        fun fromSpec(spec: TimeControlSpec): ClockState = ClockState(
            spec = spec,
            whiteRemainingMs = spec.baseMillis,
            blackRemainingMs = spec.baseMillis,
            activeSide = ClockSide.WHITE,
            isRunning = false,
            flaggedSide = null,
            lastTickRealtimeMs = null
        )

        fun formatClockMillis(ms: Long?): String {
            if (ms == null) return "∞"
            val clamped = ms.coerceAtLeast(0L)
            val totalSeconds = clamped / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return if (clamped < 10_000L) {
                val tenths = (clamped % 1000L) / 100L
                String.format(Locale.US, "%d:%02d.%d", minutes, seconds, tenths)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }
    }
}
