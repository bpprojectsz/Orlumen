package com.zdmgold.orlumen.ui.ads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavController
import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.navigation.NavRoutes
import com.zdmgold.orlumen.platform.monetization.AdActionTracker

/** What screens call to tell the ad rule that the user did something. Does nothing without a tracker. */
class AdReporter(private val tracker: AdActionTracker?) {
    fun report(moment: AdMoment, allowShow: Boolean = true) {
        tracker?.report(moment, allowShow)
    }

    fun setEditorUnsaved(unsaved: Boolean) {
        tracker?.setEditorUnsaved(unsaved)
    }

    fun editorHasUnsavedChanges(): Boolean = tracker?.editorHasUnsavedChanges() == true
}

val LocalAdReporter = staticCompositionLocalOf { AdReporter(null) }

internal data class NavigationStep(val stack: List<String>, val moment: AdMoment?)

private val OPENS_COUNTED = setOf(
    NavRoutes.VISUALIZER_GALLERY,
    NavRoutes.AOD_GALLERY,
    NavRoutes.PALETTES,
    NavRoutes.SETTINGS,
    NavRoutes.DIAGNOSTICS,
    NavRoutes.ABOUT,
    NavRoutes.VISUALIZER_EDITOR,
    NavRoutes.AOD_EDITOR,
    NavRoutes.APP_PICKER,
    NavRoutes.ONBOARDING_REPLAY,
    NavRoutes.LICENSES
)
private val OPENS_COUNT_ONLY = setOf(NavRoutes.PAYWALL, NavRoutes.CONSENT, NavRoutes.LEGAL)
private val BACKS_COUNTED = setOf(
    NavRoutes.VISUALIZER_GALLERY,
    NavRoutes.AOD_GALLERY,
    NavRoutes.PALETTES,
    NavRoutes.SETTINGS,
    NavRoutes.DIAGNOSTICS,
    NavRoutes.ABOUT,
    NavRoutes.APP_PICKER,
    NavRoutes.LEGAL,
    NavRoutes.LICENSES
)
private val BACKS_FROM_EDITORS = setOf(NavRoutes.VISUALIZER_EDITOR, NavRoutes.AOD_EDITOR)

private fun openMoment(route: String): AdMoment? = when (route) {
    in OPENS_COUNTED -> AdMoment.OPEN_SCREEN
    in OPENS_COUNT_ONLY -> AdMoment.COUNT_ONLY
    else -> null
}

private fun backMoment(left: String): AdMoment? = when (left) {
    in BACKS_COUNTED -> AdMoment.BACK
    in BACKS_FROM_EDITORS -> AdMoment.BACK_FROM_EDITOR
    else -> null
}

/**
 * Works out what a change of screen means. [stack] holds the screens opened so far. Arriving at the screen below the
 * top means the user went back; any other new screen is an open. Setup, onboarding and Home are never counted.
 */
internal fun navigationStep(stack: List<String>, route: String): NavigationStep = when {
    stack.isEmpty() -> NavigationStep(listOf(route), null)
    stack.last() == route -> NavigationStep(stack, null)
    stack.size >= 2 && stack[stack.size - 2] == route ->
        NavigationStep(stack.dropLast(1), backMoment(stack.last()))
    else -> NavigationStep(stack + route, openMoment(route))
}

/** Reports every screen open and every Back to the ad rule. */
@Composable
fun NavigationAdReporter(navController: NavController) {
    val reporter = LocalAdReporter.current
    DisposableEffect(navController, reporter) {
        var stack: List<String> = emptyList()
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val route = destination.route
            if (route != null) {
                val step = navigationStep(stack, route)
                stack = step.stack
                step.moment?.let { moment ->
                    val allow = moment != AdMoment.BACK_FROM_EDITOR || !reporter.editorHasUnsavedChanges()
                    reporter.report(moment, allow)
                }
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
}
