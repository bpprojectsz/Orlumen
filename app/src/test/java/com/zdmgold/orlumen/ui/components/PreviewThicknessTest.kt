package com.zdmgold.orlumen.ui.components

import com.zdmgold.orlumen.core.model.VisualizerConfig
import com.zdmgold.orlumen.designs.visualizer.COMET_KEY_TRAIL
import com.zdmgold.orlumen.designs.visualizer.COMET_MAX_TRAIL
import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewThicknessTest {
    @Test
    fun thumbnailsAreThickenedWithinLimits() {
        assertEquals(3f, previewThicknessBoost(0.1f), 0f)
        assertEquals(2f, previewThicknessBoost(0.3f), 0.001f)
        assertEquals(1.3f, previewThicknessBoost(1f), 0f)
        assertEquals(1f, previewThicknessBoost(0f), 0f)
    }

    @Test
    fun thickLightsStopAtTheMaximumAndCometTrailsGrow() {
        val config = VisualizerConfig.defaults().copy(designId = "comet", thickness = 12f)
        val shown = thumbnailConfig(config, 0.2f)
        assertEquals(VisualizerConfig.MAX_THICKNESS, shown.thickness, 0f)
        assertEquals(COMET_MAX_TRAIL, shown.extras.getValue(COMET_KEY_TRAIL), 0f)
    }
}
