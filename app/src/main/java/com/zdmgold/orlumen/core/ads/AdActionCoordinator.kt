package com.zdmgold.orlumen.core.ads

import com.zdmgold.orlumen.core.model.AD_QUIET_HOLD_MS
import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.core.model.AdPacingState
import com.zdmgold.orlumen.core.model.ShowRule
import com.zdmgold.orlumen.core.model.countAction
import com.zdmgold.orlumen.core.model.failed
import com.zdmgold.orlumen.core.model.isDue
import com.zdmgold.orlumen.core.model.shown
import com.zdmgold.orlumen.core.model.withFirstLaunch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where the ad rule keeps its state between launches. */
interface AdPacingStore {
    suspend fun load(): AdPacingState

    suspend fun save(state: AdPacingState)
}

/** What the rule needs from the ads SDK and the screen. */
interface AdShower {
    /** True while a screen of the app is in front of the user. */
    fun isForeground(): Boolean

    /** Starts showing an ad. Returns false when there was nothing to show. [onResult] says whether it appeared. */
    fun show(onResult: (Boolean) -> Unit): Boolean

    fun requestLoad()
}

/**
 * Applies the ad rule. Every user action is reported once. It counts toward one tally; at 7 an ad becomes pending, and
 * the ad appears on the next action that is allowed to show it, once the 7 minute gap has passed.
 */
class AdActionCoordinator(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val store: AdPacingStore,
    private val shower: AdShower,
    private val adsAllowed: () -> Boolean
) {
    private val mutex = Mutex()
    private var state = AdPacingState()
    private var loaded = false
    private var holdJob: Job? = null
    private var showing = false

    suspend fun start() {
        mutex.withLock {
            ensureLoaded()
            state = state.withFirstLaunch(clock())
            store.save(state)
        }
    }

    fun report(moment: AdMoment, allowShow: Boolean = true) {
        scope.launch { handle(moment, allowShow) }
    }

    private suspend fun ensureLoaded() {
        if (!loaded) {
            state = store.load()
            loaded = true
        }
    }

    private suspend fun handle(moment: AdMoment, allowShow: Boolean) {
        mutex.withLock {
            // Any new action restarts the quiet period.
            holdJob?.cancel()
            holdJob = null
            if (!adsAllowed()) return@withLock
            ensureLoaded()
            state = state.withFirstLaunch(clock()).countAction()
            store.save(state)
            val canShow = allowShow && moment.rule != ShowRule.NEVER && state.isDue(clock())
            if (!canShow) return@withLock
            when (moment.rule) {
                ShowRule.IMMEDIATE -> attempt()
                ShowRule.AFTER_QUIET_HOLD -> holdJob = scope.launch {
                    delay(AD_QUIET_HOLD_MS)
                    mutex.withLock { attempt() }
                }
                ShowRule.NEVER -> Unit
            }
        }
    }

    private suspend fun attempt() {
        val now = clock()
        if (!canAttempt(now)) return
        showing = true
        val started = shower.show { shown -> scope.launch { mutex.withLock { finish(shown) } } }
        if (!started) {
            showing = false
            state = state.failed(now)
            store.save(state)
            shower.requestLoad()
        }
    }

    private fun canAttempt(now: Long): Boolean =
        !showing && adsAllowed() && state.isDue(now) && shower.isForeground()

    private suspend fun finish(shown: Boolean) {
        showing = false
        val now = clock()
        if (shown) {
            state = state.shown(now)
        } else {
            state = state.failed(now)
            shower.requestLoad()
        }
        store.save(state)
    }
}
