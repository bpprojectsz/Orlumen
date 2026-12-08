package com.zdmgold.orlumen.ui.ads

import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.navigation.NavRoutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationStepTest {
    @Test
    fun theFirstScreenIsNotCounted() {
        val step = navigationStep(emptyList(), NavRoutes.HOME)
        assertNull(step.moment)
        assertEquals(listOf(NavRoutes.HOME), step.stack)
    }

    @Test
    fun openingAGalleryCounts() {
        val step = navigationStep(listOf(NavRoutes.HOME), NavRoutes.VISUALIZER_GALLERY)
        assertEquals(AdMoment.OPEN_SCREEN, step.moment)
        assertEquals(listOf(NavRoutes.HOME, NavRoutes.VISUALIZER_GALLERY), step.stack)
    }

    @Test
    fun goingBackFromAGalleryCounts() {
        val step = navigationStep(listOf(NavRoutes.HOME, NavRoutes.AOD_GALLERY), NavRoutes.HOME)
        assertEquals(AdMoment.BACK, step.moment)
        assertEquals(listOf(NavRoutes.HOME), step.stack)
    }

    @Test
    fun leavingAnEditorIsTheEditorMoment() {
        val step = navigationStep(
            listOf(NavRoutes.HOME, NavRoutes.VISUALIZER_GALLERY, NavRoutes.VISUALIZER_EDITOR),
            NavRoutes.VISUALIZER_GALLERY
        )
        assertEquals(AdMoment.BACK_FROM_EDITOR, step.moment)
    }

    @Test
    fun premiumAdChoicesAndLegalCountButNeverShowTheAd() {
        listOf(NavRoutes.PAYWALL, NavRoutes.CONSENT, NavRoutes.LEGAL).forEach {
            assertEquals(AdMoment.COUNT_ONLY, navigationStep(listOf(NavRoutes.HOME), it).moment)
        }
    }

    @Test
    fun setupOnboardingAndHomeAreNotCounted() {
        assertNull(navigationStep(listOf(NavRoutes.HOME), NavRoutes.PERMISSIONS).moment)
        assertNull(navigationStep(listOf(NavRoutes.HOME, NavRoutes.PAYWALL), NavRoutes.HOME).moment)
        assertNull(navigationStep(listOf(NavRoutes.HOME, NavRoutes.CONSENT), NavRoutes.HOME).moment)
        assertNull(navigationStep(listOf(NavRoutes.HOME, NavRoutes.PERMISSIONS), NavRoutes.HOME).moment)
        assertNull(navigationStep(listOf(NavRoutes.ONBOARDING), NavRoutes.HOME).moment)
    }

    @Test
    fun theSameScreenAgainIsIgnored() {
        val step = navigationStep(listOf(NavRoutes.HOME, NavRoutes.SETTINGS), NavRoutes.SETTINGS)
        assertNull(step.moment)
        assertEquals(listOf(NavRoutes.HOME, NavRoutes.SETTINGS), step.stack)
    }
}
