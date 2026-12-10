package com.example.dsp

/**
 * A/B/C/D loop regions for the current track.
 *
 * Cycle order is A→B then C→D then back to A forever. Anything outside the defined
 * regions is skipped: audio before A (or before C when only the C/D region is live),
 * the gap between B and C, and everything after D wraps back to A.
 */
data class LoopPoints(
    val a: Long? = null,
    val b: Long? = null,
    val c: Long? = null,
    val d: Long? = null
) {
    val abValid: Boolean
        get() = a != null && b != null && b > a

    val cdValid: Boolean
        get() = c != null && d != null && d > c

    val anyValid: Boolean
        get() = abValid || cdValid

    fun pointFor(phase: LoopPhase): Pair<Long?, Long?> = when (phase) {
        LoopPhase.AB -> if (abValid) a to b else null to null
        LoopPhase.CD -> if (cdValid) c to d else null to null
    }
}

enum class LoopPhase { AB, CD }

data class LoopState(
    val points: LoopPoints = LoopPoints(),
    val cycling: Boolean = false,
    val phase: LoopPhase = LoopPhase.AB
) {
    val isActive: Boolean
        get() = cycling && points.anyValid
}

sealed class LoopAction {
    data class SeekTo(val positionMs: Long, val phase: LoopPhase) : LoopAction()
    data class SwitchPhase(val phase: LoopPhase) : LoopAction()
}

object LoopController {

    /** Minimum gap before we re-seek so a just-performed seek is not fought by the ticker. */
    const val SEEK_GRACE_MS = 250L

    /**
     * Decides what the playback ticker must do at [positionMs] for the given regions.
     * Returns null when playback is already inside the active region.
     */
    fun nextAction(positionMs: Long, points: LoopPoints, phase: LoopPhase): LoopAction? {
        val ab = points.abValid
        val cd = points.cdValid
        if (!ab && !cd) return null

        val a = points.a ?: -1L
        val b = points.b ?: -1L
        val c = points.c ?: -1L
        val d = points.d ?: -1L

        val inAb = ab && positionMs >= a && positionMs < b
        val inCd = cd && positionMs >= c && positionMs < d

        return when (phase) {
            LoopPhase.AB -> when {
                !ab -> if (cd) LoopAction.SeekTo(c, LoopPhase.CD) else null
                inAb -> null
                inCd -> LoopAction.SwitchPhase(LoopPhase.CD)
                positionMs >= b ->
                    // Past B: jump straight to C (skipping the B→C gap), or wrap to A.
                    if (cd) LoopAction.SeekTo(c, LoopPhase.CD) else LoopAction.SeekTo(a, LoopPhase.AB)
                else ->
                    // Before A: skip the intro straight into the loop.
                    LoopAction.SeekTo(a, LoopPhase.AB)
            }

            LoopPhase.CD -> when {
                !cd -> if (ab) LoopAction.SeekTo(a, LoopPhase.AB) else null
                inCd -> null
                inAb -> LoopAction.SwitchPhase(LoopPhase.AB)
                positionMs >= d ->
                    // Past D: wrap to A (skipping the outro + D→A gap), or back to C.
                    if (ab) LoopAction.SeekTo(a, LoopPhase.AB) else LoopAction.SeekTo(c, LoopPhase.CD)
                else ->
                    // Before C: skip straight into the C/D region.
                    LoopAction.SeekTo(c, LoopPhase.CD)
            }
        }
    }
}
