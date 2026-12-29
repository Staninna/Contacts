package org.fossify.contacts.fork.ui.home

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The letters on the right edge. Drag along them to jump through the list: each new letter ticks,
 * and a bubble shows the letter under your finger. For a screen reader it is a slider.
 *
 * [current] is where the list is now, as an index in [letters].
 */
@Composable
internal fun AlphabetRail(letters: List<String>, current: () -> Int, onLetter: (String) -> Unit, bottom: Dp, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.fork_jump_to_letter)
    var active by remember { mutableStateOf<String?>(null) }
    var activeY by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier.fillMaxHeight().padding(top = 8.dp, bottom = bottom)) {
        val height = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val style = MaterialTheme.typography.labelSmall
        // With the phone on its side there is no room for all of them, so some are left out.
        val step = with(LocalDensity.current) { ceil(letters.size * style.lineHeight.toPx() / height).toInt().coerceAtLeast(1) }

        fun pick(y: Float) {
            val letter = letters[(y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)]
            activeY = y.coerceIn(0f, height)
            if (letter != active) {
                active = letter
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                onLetter(letter)
            }
        }

        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxHeight()
                .width(28.dp)
                .clearAndSetSemantics {
                    val now = current().coerceIn(0, letters.lastIndex)
                    contentDescription = label
                    stateDescription = letters[now]
                    progressBarRangeInfo = ProgressBarRangeInfo(now.toFloat(), 0f..letters.lastIndex.toFloat(), (letters.size - 2).coerceAtLeast(0))
                    setProgress { target ->
                        onLetter(letters[target.roundToInt().coerceIn(0, letters.lastIndex)])
                        true
                    }
                }
                .pointerInput(letters, height) {
                    detectTapGestures(
                        onPress = { offset ->
                            pick(offset.y)
                            tryAwaitRelease()
                            active = null
                        },
                    )
                }
                .pointerInput(letters, height) {
                    detectVerticalDragGestures(
                        onDragStart = { pick(it.y) },
                        onDragEnd = { active = null },
                        onDragCancel = { active = null },
                    ) { change, _ -> pick(change.position.y) }
                },
        ) {
            letters.forEachIndexed { i, letter ->
                if (i % step == 0) {
                    Text(
                        letter,
                        style = style,
                        color = if (letter == active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (letter == active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
        val letter = active
        if (letter != null) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp, topEnd = 28.dp, bottomEnd = 6.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset { IntOffset(x = -72.dp.roundToPx(), y = (activeY - 28.dp.toPx()).roundToInt()) }
                    .size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Text(letter, style = MaterialTheme.typography.headlineMedium) }
            }
        }
    }
}
