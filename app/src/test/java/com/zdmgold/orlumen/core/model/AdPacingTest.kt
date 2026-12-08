package com.zdmgold.orlumen.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdPacingTest {
    private val minute = 60_000L

    @Test
    fun sevenCountedActionsMakeAnAdPending() {
        var state = AdPacingState()
        repeat(6) { state = state.countAction() }
        assertFalse(state.pending)
        assertEquals(6, state.tally)
        state = state.countAction()
        assertTrue(state.pending)
        assertEquals(AD_TALLY_TARGET, state.tally)
    }

    @Test
    fun theTallyStopsWhileAnAdIsPending() {
        val state = AdPacingState(tally = AD_TALLY_TARGET, pending = true).countAction()
        assertEquals(AD_TALLY_TARGET, state.tally)
    }

    @Test
    fun theFirstAdWaitsSevenMinutesFromTheFirstLaunch() {
        val state = AdPacingState(tally = 7, pending = true, firstLaunchMillis = 1_000L)
        assertFalse(state.isDue(1_000L + 7 * minute - 1))
        assertTrue(state.isDue(1_000L + 7 * minute))
    }

    @Test
    fun laterAdsWaitSevenMinutesFromTheLastAd() {
        val state = AdPacingState(tally = 7, pending = true, firstLaunchMillis = 1_000L, lastShownMillis = 50_000L)
        assertFalse(state.isDue(50_000L + 7 * minute - 1))
        assertTrue(state.isDue(50_000L + 7 * minute))
    }

    @Test
    fun aFailedAttemptCoolsDownForSixtySeconds() {
        val state = AdPacingState(
            tally = 7,
            pending = true,
            firstLaunchMillis = 1_000L,
            lastFailedMillis = 10 * minute
        )
        assertFalse(state.isDue(10 * minute + AD_RETRY_GAP_MS - 1))
        assertTrue(state.isDue(10 * minute + AD_RETRY_GAP_MS))
    }

    @Test
    fun nothingIsDueUnlessAnAdIsPending() {
        assertFalse(AdPacingState(tally = 3, firstLaunchMillis = 1_000L).isDue(100 * minute))
    }

    @Test
    fun anUnknownOrFutureStartingPointIsNeverDue() {
        assertFalse(AdPacingState(tally = 7, pending = true).isDue(100 * minute))
        assertFalse(AdPacingState(tally = 7, pending = true, firstLaunchMillis = 200 * minute).isDue(100 * minute))
    }

    @Test
    fun showingAnAdResetsTheTallyAndKeepsTheFirstLaunch() {
        val state = AdPacingState(tally = 7, pending = true, firstLaunchMillis = 5L, lastFailedMillis = 9L).shown(77L)
        assertEquals(AdPacingState(tally = 0, pending = false, lastShownMillis = 77L, firstLaunchMillis = 5L), state)
    }

    @Test
    fun aFailureOnlyRecordsItsTime() {
        val state = AdPacingState(tally = 7, pending = true).failed(42L)
        assertEquals(AdPacingState(tally = 7, pending = true, lastFailedMillis = 42L), state)
    }

    @Test
    fun theFirstLaunchIsRecordedOnlyOnce() {
        val once = AdPacingState().withFirstLaunch(100L)
        assertEquals(100L, once.firstLaunchMillis)
        assertEquals(100L, once.withFirstLaunch(900L).firstLaunchMillis)
    }

    @Test
    fun everyKindOfActionHasItsAgreedRule() {
        listOf(
            AdMoment.TASK_DONE,
            AdMoment.OPEN_SCREEN,
            AdMoment.BACK,
            AdMoment.BACK_FROM_EDITOR,
            AdMoment.START_LIGHTS
        ).forEach { assertEquals(ShowRule.IMMEDIATE, it.rule) }
        assertEquals(ShowRule.AFTER_QUIET_HOLD, AdMoment.MID_EDIT.rule)
        assertEquals(ShowRule.NEVER, AdMoment.COUNT_ONLY.rule)
    }
}
