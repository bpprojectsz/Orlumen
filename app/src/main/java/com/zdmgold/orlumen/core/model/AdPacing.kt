package com.zdmgold.orlumen.core.model

private const val MILLIS_PER_SECOND = 1_000L
private const val MILLIS_PER_MINUTE = 60_000L

/** Counted actions needed before an ad becomes pending. */
const val AD_TALLY_TARGET = 7

/** Minimum time between ads. For the first ad it is measured from the first launch of the app. */
const val AD_MIN_GAP_MS = 7 * MILLIS_PER_MINUTE

/** After an attempt that showed nothing, the next attempt waits at least this long. */
const val AD_RETRY_GAP_MS = MILLIS_PER_MINUTE

/** For mid-edit actions the ad waits until this long passes with no further action. */
const val AD_QUIET_HOLD_MS = 3 * MILLIS_PER_SECOND

/** Everything the ad rule remembers. It is saved, so it survives restarts. */
data class AdPacingState(
    val tally: Int = 0,
    val pending: Boolean = false,
    val lastShownMillis: Long = 0L,
    val firstLaunchMillis: Long = 0L,
    val lastFailedMillis: Long = 0L
)

fun AdPacingState.withFirstLaunch(nowMillis: Long): AdPacingState =
    if (firstLaunchMillis == 0L) copy(firstLaunchMillis = nowMillis) else this

/** One more counted action. While an ad is pending the tally stays where it is. */
fun AdPacingState.countAction(): AdPacingState = when {
    pending -> this
    tally + 1 >= AD_TALLY_TARGET -> copy(tally = AD_TALLY_TARGET, pending = true)
    else -> copy(tally = tally + 1)
}

/** True when an ad is pending, the 7 minute gap has passed, and no recent attempt is still cooling down. */
fun AdPacingState.isDue(nowMillis: Long): Boolean {
    if (!pending) return false
    val reference = if (lastShownMillis > 0L) lastShownMillis else firstLaunchMillis
    val gapPassed = reference in 1..nowMillis && nowMillis - reference >= AD_MIN_GAP_MS
    val sinceFailure = nowMillis - lastFailedMillis
    val retryPassed = lastFailedMillis == 0L || (lastFailedMillis <= nowMillis && sinceFailure >= AD_RETRY_GAP_MS)
    return gapPassed && retryPassed
}

/** The tally resets only when an ad has really been shown. */
fun AdPacingState.shown(nowMillis: Long): AdPacingState =
    copy(tally = 0, pending = false, lastShownMillis = nowMillis, lastFailedMillis = 0L)

fun AdPacingState.failed(nowMillis: Long): AdPacingState = copy(lastFailedMillis = nowMillis)

/** Where an action may show the ad once one is due. */
enum class ShowRule { IMMEDIATE, AFTER_QUIET_HOLD, NEVER }

/** The kinds of user action the ad rule knows about. Every kind counts once toward the tally. */
enum class AdMoment(val rule: ShowRule) {
    /** A task is finished (Save, Apply, Load, Delete, Use palette, Stop lights, finishing the intro). */
    TASK_DONE(ShowRule.IMMEDIATE),

    /** Another screen was opened. */
    OPEN_SCREEN(ShowRule.IMMEDIATE),

    /** The user went back from a screen. */
    BACK(ShowRule.IMMEDIATE),

    /** The user left an editor. The caller allows the ad only when nothing is unsaved. */
    BACK_FROM_EDITOR(ShowRule.IMMEDIATE),

    /** A Start button. The caller allows the ad only when the lights start without a permission prompt. */
    START_LIGHTS(ShowRule.IMMEDIATE),

    /** A mid-edit or settings-style action. The ad waits for a quiet hold. */
    MID_EDIT(ShowRule.AFTER_QUIET_HOLD),

    /** Counts toward the tally but can never be the action that shows the ad. */
    COUNT_ONLY(ShowRule.NEVER)
}
