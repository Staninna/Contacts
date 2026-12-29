package org.fossify.contacts.fork.ui.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.segmentShape
import kotlin.math.abs
import kotlin.math.roundToInt

/** How far across the row a swipe has to go before letting go calls or texts. */
internal const val SWIPE_ARMED_AT = 0.4f
private const val SWIPE_STOPS_AT = 0.55f

/** What letting go at this point does: -1 texts, 1 calls, 0 does nothing. A flick alone never counts. */
internal fun swipeResult(offset: Float, width: Int): Int = when {
    width <= 0 || abs(offset) < width * SWIPE_ARMED_AT -> 0
    offset > 0 -> 1
    else -> -1
}

/**
 * A row that calls when it is pulled to the end and texts when it is pulled back. It takes a real
 * pull: the icon grows on the way, and the phone buzzes at the point where letting go will act.
 */
@Composable
internal fun SwipeRow(
    enabled: Boolean,
    position: SegmentPosition,
    onCall: () -> Unit,
    onText: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var width by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableIntStateOf(0) }
    var settling by remember { mutableStateOf<Job?>(null) }

    val state = rememberDraggableState { delta ->
        val limit = width * SWIPE_STOPS_AT
        offset = (offset + delta).coerceIn(-limit, limit)
        val now = swipeResult(offset, width)
        if (now != armed) {
            haptics.performHapticFeedback(if (now != 0) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick)
            armed = now
        }
    }
    Box(
        modifier
            .onSizeChanged { width = it.width }
            .draggable(
                state = state,
                orientation = Orientation.Horizontal,
                enabled = enabled,
                // From start to end is always the call, also in languages that read from the right.
                reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
                onDragStarted = { settling?.cancel() },
                onDragStopped = {
                    val result = armed
                    armed = 0
                    settling = scope.launch { animate(offset, 0f, animationSpec = spring) { value, _ -> offset = value } }
                    if (result != 0) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    if (result > 0) onCall() else if (result < 0) onText()
                },
            ),
    ) {
        if (offset != 0f) SwipeBackground(offset, width, armed != 0, position, Modifier.matchParentSize())
        Box(Modifier.offset { IntOffset(offset.roundToInt(), 0) }) { content() }
    }
}

@Composable
private fun SwipeBackground(offset: Float, width: Int, armed: Boolean, position: SegmentPosition, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val calls = offset > 0
    val progress = if (width == 0) 0f else (abs(offset) / (width * SWIPE_ARMED_AT)).coerceIn(0f, 1f)
    val soft = if (calls) colors.tertiaryContainer else colors.primaryContainer
    val strong = if (calls) colors.tertiary else colors.primary
    val on = if (calls) colors.onTertiary else colors.onPrimary
    val onSoft = if (calls) colors.onTertiaryContainer else colors.onPrimaryContainer
    val pop by animateFloatAsState(if (armed) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "armed")
    Box(
        modifier
            .background(lerp(soft, strong, pop.coerceIn(0f, 1f)), segmentShape(position))
            .padding(horizontal = 24.dp),
        contentAlignment = if (calls) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Icon(
            if (calls) Icons.Rounded.Call else Icons.AutoMirrored.Rounded.Message,
            contentDescription = null,
            tint = if (armed) on else onSoft,
            modifier = Modifier.graphicsLayer {
                val scale = 0.6f + 0.5f * progress + 0.4f * pop
                scaleX = scale
                scaleY = scale
            },
        )
    }
}
