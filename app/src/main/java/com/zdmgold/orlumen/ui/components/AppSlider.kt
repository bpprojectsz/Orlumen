package com.zdmgold.orlumen.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.zdmgold.orlumen.core.model.AdMoment
import com.zdmgold.orlumen.core.theme.OrlumenTheme
import com.zdmgold.orlumen.ui.ads.LocalAdReporter

@Composable
fun AppSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    valueLabel: String? = null
) {
    val colors = OrlumenTheme.colors
    val ads = LocalAdReporter.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = OrlumenTheme.typography.caption, color = colors.textSecondary)
            if (valueLabel != null) {
                Text(text = valueLabel, style = OrlumenTheme.typography.monospace, color = colors.textPrimary)
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = { ads.report(AdMoment.MID_EDIT) },
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.border
            )
        )
    }
}
