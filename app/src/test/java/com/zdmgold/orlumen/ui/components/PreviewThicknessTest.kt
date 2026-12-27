package com.zdmgold.orlumen.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewThicknessTest {
    @Test
    fun largePreviewsKeepTheRealThickness() {
        assertEquals(1f, previewThicknessBoost(0.5f), 0f)
        assertEquals(1f, previewThicknessBoost(1f), 0f)
    }

    @Test
    fun smallPreviewsAreThickenedUpToALimit() {
        assertEquals(2f, previewThicknessBoost(0.25f), 0.001f)
        assertEquals(2.5f, previewThicknessBoost(0.1f), 0f)
        assertEquals(1f, previewThicknessBoost(0f), 0f)
    }
}
