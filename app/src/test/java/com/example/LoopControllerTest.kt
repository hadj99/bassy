package com.example

import com.example.dsp.LoopAction
import com.example.dsp.LoopController
import com.example.dsp.LoopPhase
import com.example.dsp.LoopPoints
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoopControllerTest {

    private val abOnly = LoopPoints(a = 1_000L, b = 5_000L)
    private val bothRegions = LoopPoints(a = 1_000L, b = 5_000L, c = 10_000L, d = 15_000L)

    @Test
    fun insideActiveRegion_doesNothing() {
        assertNull(LoopController.nextAction(2_500L, bothRegions, LoopPhase.AB))
        assertNull(LoopController.nextAction(12_000L, bothRegions, LoopPhase.CD))
        assertNull(LoopController.nextAction(3_000L, abOnly, LoopPhase.AB))
    }

    @Test
    fun pastB_jumpsToC_skippingGap() {
        val action = LoopController.nextAction(5_200L, bothRegions, LoopPhase.AB)
        assertEquals(LoopAction.SeekTo(10_000L, LoopPhase.CD), action)
    }

    @Test
    fun pastD_wrapsToA_skippingOutro() {
        val action = LoopController.nextAction(16_400L, bothRegions, LoopPhase.CD)
        assertEquals(LoopAction.SeekTo(1_000L, LoopPhase.AB), action)
    }

    @Test
    fun beforeA_skipsIntroIntoLoop() {
        val action = LoopController.nextAction(200L, bothRegions, LoopPhase.AB)
        assertEquals(LoopAction.SeekTo(1_000L, LoopPhase.AB), action)
    }

    @Test
    fun abOnly_wrapsBackToA() {
        val action = LoopController.nextAction(6_000L, abOnly, LoopPhase.AB)
        assertEquals(LoopAction.SeekTo(1_000L, LoopPhase.AB), action)
    }

    @Test
    fun cdOnly_loopsCtoD() {
        val cdOnly = LoopPoints(c = 2_000L, d = 4_000L)
        val pastEnd = LoopController.nextAction(4_500L, cdOnly, LoopPhase.CD)
        assertEquals(LoopAction.SeekTo(2_000L, LoopPhase.CD), pastEnd)

        val beforeStart = LoopController.nextAction(500L, cdOnly, LoopPhase.CD)
        assertEquals(LoopAction.SeekTo(2_000L, LoopPhase.CD), beforeStart)
    }

    @Test
    fun landingInsideOtherRegion_switchesPhase() {
        val action = LoopController.nextAction(12_000L, bothRegions, LoopPhase.AB)
        assertEquals(LoopAction.SwitchPhase(LoopPhase.CD), action)

        val back = LoopController.nextAction(3_000L, bothRegions, LoopPhase.CD)
        assertEquals(LoopAction.SwitchPhase(LoopPhase.AB), back)
    }

    @Test
    fun invalidPoints_produceNoAction() {
        assertNull(LoopController.nextAction(9_000L, LoopPoints(), LoopPhase.AB))
        // b <= a is not a valid region
        assertNull(LoopController.nextAction(9_000L, LoopPoints(a = 5_000L, b = 5_000L), LoopPhase.AB))
    }

    @Test
    fun fullCycle_abCdAbForever() {
        // Simulate the ticker walking A→B→C→D→A across repeated passes.
        val points = bothRegions
        var phase = LoopPhase.AB
        var pos = 1_000L
        val visited = ArrayList<LoopPhase>()

        repeat(6) {
            // play to the end of the current region
            pos = when (phase) {
                LoopPhase.AB -> 5_000L
                LoopPhase.CD -> 15_000L
            }
            when (val action = LoopController.nextAction(pos, points, phase)) {
                is LoopAction.SeekTo -> {
                    pos = action.positionMs
                    phase = action.phase
                }
                is LoopAction.SwitchPhase -> phase = action.phase
                null -> Unit
            }
            visited.add(phase)
        }

        assertTrue(visited.isNotEmpty())
        // The phase must alternate AB → CD → AB → CD…
        for (i in 1 until visited.size) {
            assertTrue(visited[i] != visited[i - 1])
        }
        assertEquals(LoopPhase.AB, visited.last())
        assertEquals(points, bothRegions)
    }
}
