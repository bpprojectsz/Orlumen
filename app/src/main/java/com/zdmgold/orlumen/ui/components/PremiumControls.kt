package com.zdmgold.orlumen.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zdmgold.orlumen.core.theme.OrlumenTheme

private const val SHRINK_STEP = 0.5f

/** A round, gradient-ringed button for the header. */
@Composable
fun RingChip(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = OrlumenTheme.colors
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(colors.accent.copy(alpha = 0.12f))
            .border(1.4.dp, Brush.linearGradient(listOf(colors.accent, colors.accentSecondary)), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) { content() }
}

/** The main call-to-action: a full-width pill filled with the brand gradient. */
@Composable
fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = OrlumenTheme.colors
    val guard = remember { DragGuard() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(colors.accent, colors.accentSecondary)))
            .onGloballyPositioned { guard.coordinates = it }
            .pointerInput(guard) { guard.watch(this) }
            .clickable(role = Role.Button) { if (!guard.dragged) onClick() },
        contentAlignment = Alignment.Center
    ) {
        ShrinkText(
            text = text,
            color = colors.onAccent,
            modifier = Modifier.padding(horizontal = 12.dp),
            startSp = 14f,
            minSp = 9f,
            maxLines = 1
        )
    }
}

/**
 * Notes whether the finger travelled during a touch, measured on screen, so that a swipe which starts on a button and
 * scrolls the page is not taken for a tap.
 */
private class DragGuard {
    var coordinates: LayoutCoordinates? = null
    var dragged = false

    suspend fun watch(scope: PointerInputScope) = scope.awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = onScreen(down.position)
        var pressed = true
        while (pressed) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if ((onScreen(change.position) - start).getDistance() > viewConfiguration.touchSlop) dragged = true
            pressed = change.pressed
        }
        // The click has been handled once the final pass arrives, so the next one starts clean.
        awaitPointerEvent(PointerEventPass.Final)
        dragged = false
    }

    private fun onScreen(local: Offset): Offset = coordinates?.takeIf { it.isAttached }?.localToWindow(local) ?: local
}

/** Text that wraps to [maxLines] and shrinks toward [minSp] before it would be cut off or break a word. */
@Composable
fun ShrinkText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    startSp: Float = 14f,
    minSp: Float = 12f,
    maxLines: Int = 2,
    minLines: Int = 1,
    fontFamily: FontFamily = BrandFontFamily,
    fontWeight: FontWeight = FontWeight.Bold,
    textAlign: TextAlign? = null
) {
    var size by remember(text) { mutableFloatStateOf(startSp) }
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = size.sp,
        maxLines = maxLines,
        minLines = minLines,
        textAlign = textAlign,
        onTextLayout = {
            if ((it.hasVisualOverflow || it.breaksAWord()) && size > minSp) {
                size = (size - SHRINK_STEP).coerceAtLeast(minSp)
            }
        }
    )
}

private fun TextLayoutResult.breaksAWord(): Boolean {
    val text = layoutInput.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetter() && text[end].isLetter()
    }
}
