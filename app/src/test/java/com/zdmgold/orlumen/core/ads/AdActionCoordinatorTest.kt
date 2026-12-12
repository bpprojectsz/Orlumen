package com.zdmgold.orlumen.core.ads

import com.zdmgold.orlumen.core.model.AD_MIN_GAP_MS
import com.zdmgold.orlumen.core.model.AD_QUIET_HOLD_MS
import com.zdmgold.orlumen.core.model.AD_RETRY_GAP_MS
import com.zdmgold.orlumen.core.model.AD_TALLY_TARGET
import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.core.model.AdPacingState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdActionCoordinatorTest {
    private val base = 1_000_000_000L
    private val minute = 60_000L

    private class Store(var state: AdPacingState = AdPacingState()) : AdPacingStore {
        override suspend fun load(): AdPacingState = state

        override suspend fun save(state: AdPacingState) {
            this.state = state
        }
    }

    private class Shower : AdShower {
        var foreground = true
        var ready = true
        var shows = 0
        var loads = 0

        override fun isForeground(): Boolean = foreground

        override fun show(onResult: (Boolean) -> Unit): Boolean {
            if (!ready) return false
            shows++
            onResult(true)
            return true
        }

        override fun requestLoad() {
            loads++
        }
    }

    private class Rig(val coordinator: AdActionCoordinator, val store: Store, val shower: Shower)

    private fun TestScope.rig(state: AdPacingState = AdPacingState(), allowed: () -> Boolean = { true }): Rig {
        val store = Store(state)
        val shower = Shower()
        val coordinator = newCoordinator(store, shower, allowed)
        return Rig(coordinator, store, shower)
    }

    private fun TestScope.newCoordinator(store: Store, shower: Shower, allowed: () -> Boolean = { true }) =
        AdActionCoordinator(backgroundScope, { base + testScheduler.currentTime }, store, shower, allowed)

    private fun TestScope.act(rig: Rig, moment: AdMoment, allowShow: Boolean = true) {
        rig.coordinator.report(moment, allowShow)
        testScheduler.runCurrent()
    }

    private fun TestScope.pass(millis: Long) {
        testScheduler.advanceTimeBy(millis)
        testScheduler.runCurrent()
    }

    /** An ad that is pending and whose gap has long passed. */
    private val due
        get() = AdPacingState(tally = AD_TALLY_TARGET, pending = true, firstLaunchMillis = base - 8 * minute)

    @Test
    fun nothingShowsBeforeSevenMinutesFromTheFirstLaunch() = runTest {
        val r = rig()
        r.coordinator.start()
        repeat(10) { act(r, AdMoment.TASK_DONE) }
        assertEquals(0, r.shower.shows)
        assertTrue(r.store.state.pending)
        assertEquals(AD_TALLY_TARGET, r.store.state.tally)
        pass(AD_MIN_GAP_MS - 1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.shower.shows)
        pass(1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
        assertEquals(AdPacingState(0, false, base + AD_MIN_GAP_MS, base, 0L), r.store.state)
    }

    @Test
    fun theSeventhActionShowsTheAdWhenOneIsAlreadyDue() = runTest {
        val r = rig(AdPacingState(firstLaunchMillis = base - 8 * minute))
        r.coordinator.start()
        repeat(6) { act(r, AdMoment.TASK_DONE) }
        assertEquals(0, r.shower.shows)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun theTallyStopsWhilePendingAndResetsOnlyWhenAnAdShows() = runTest {
        val r = rig()
        r.coordinator.start()
        repeat(20) { act(r, AdMoment.TASK_DONE) }
        assertEquals(AD_TALLY_TARGET, r.store.state.tally)
        pass(AD_MIN_GAP_MS)
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.store.state.tally)
        assertFalse(r.store.state.pending)
    }

    @Test
    fun theNextAdNeedsAnotherSevenMinutes() = runTest {
        val r = rig(due)
        r.coordinator.start()
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
        pass(minute)
        repeat(8) { act(r, AdMoment.TASK_DONE) }
        assertEquals(1, r.shower.shows)
        pass(AD_MIN_GAP_MS - minute - 1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
        pass(1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(2, r.shower.shows)
    }

    @Test
    fun aFailedAttemptRetriesNoSoonerThanSixtySeconds() = runTest {
        val r = rig(due)
        r.coordinator.start()
        r.shower.ready = false
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.shower.shows)
        assertEquals(1, r.shower.loads)
        r.shower.ready = true
        pass(AD_RETRY_GAP_MS - 1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.shower.shows)
        pass(1)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun aMidEditActionShowsTheAdOnlyAfterThreeQuietSeconds() = runTest {
        val r = rig(due)
        r.coordinator.start()
        act(r, AdMoment.MID_EDIT)
        pass(AD_QUIET_HOLD_MS - 1)
        assertEquals(0, r.shower.shows)
        act(r, AdMoment.MID_EDIT)
        pass(AD_QUIET_HOLD_MS - 1)
        assertEquals(0, r.shower.shows)
        pass(1)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun anyNewActionCancelsTheHold() = runTest {
        val r = rig(due)
        r.coordinator.start()
        act(r, AdMoment.MID_EDIT)
        pass(1_000)
        act(r, AdMoment.COUNT_ONLY)
        pass(10_000)
        assertEquals(0, r.shower.shows)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun countOnlyActionsCountButNeverShowTheAd() = runTest {
        val r = rig()
        r.coordinator.start()
        repeat(7) { act(r, AdMoment.COUNT_ONLY) }
        assertTrue(r.store.state.pending)
        pass(AD_MIN_GAP_MS)
        act(r, AdMoment.COUNT_ONLY)
        assertEquals(0, r.shower.shows)
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun aConditionThatIsNotMetCountsButDoesNotShow() = runTest {
        val r = rig(AdPacingState(tally = 6, firstLaunchMillis = base - 8 * minute))
        r.coordinator.start()
        act(r, AdMoment.BACK_FROM_EDITOR, allowShow = false)
        assertEquals(0, r.shower.shows)
        assertTrue(r.store.state.pending)
        act(r, AdMoment.BACK_FROM_EDITOR, allowShow = true)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun nothingIsCountedOrShownWhenAdsAreNotAllowed() = runTest {
        val r = rig(due, allowed = { false })
        r.coordinator.start()
        repeat(10) { act(r, AdMoment.TASK_DONE) }
        assertEquals(0, r.shower.shows)
        assertEquals(due, r.store.state)
    }

    @Test
    fun theStateIsSavedAndPickedUpAgainAfterARestart() = runTest {
        val r = rig()
        r.coordinator.start()
        repeat(3) { act(r, AdMoment.TASK_DONE) }
        assertEquals(3, r.store.state.tally)
        val second = newCoordinator(r.store, r.shower)
        second.start()
        second.report(AdMoment.TASK_DONE)
        testScheduler.runCurrent()
        assertEquals(4, r.store.state.tally)
        repeat(3) {
            second.report(AdMoment.TASK_DONE)
            testScheduler.runCurrent()
        }
        assertTrue(r.store.state.pending)
        pass(AD_MIN_GAP_MS)
        val third = newCoordinator(r.store, r.shower)
        third.start()
        third.report(AdMoment.TASK_DONE)
        testScheduler.runCurrent()
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun aScreenThatIsNotInFrontNeitherShowsTheAdNorPenalisesIt() = runTest {
        val r = rig(due)
        r.coordinator.start()
        r.shower.foreground = false
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.shower.shows)
        assertEquals(0L, r.store.state.lastFailedMillis)
        r.shower.foreground = true
        act(r, AdMoment.TASK_DONE)
        assertEquals(1, r.shower.shows)
    }

    @Test
    fun aClockThatMovedBackwardsNeverShowsAnAd() = runTest {
        val r = rig(AdPacingState(tally = 7, pending = true, firstLaunchMillis = base + 10 * minute))
        r.coordinator.start()
        act(r, AdMoment.TASK_DONE)
        assertEquals(0, r.shower.shows)
    }

    @Test
    fun theFirstLaunchIsRecordedOnceEvenAcrossRestarts() = runTest {
        val r = rig()
        r.coordinator.start()
        assertEquals(base, r.store.state.firstLaunchMillis)
        pass(5 * minute)
        val second = newCoordinator(r.store, r.shower)
        second.start()
        assertEquals(base, r.store.state.firstLaunchMillis)
    }
}
