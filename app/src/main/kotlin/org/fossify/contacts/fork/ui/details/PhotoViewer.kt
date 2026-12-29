package org.fossify.contacts.fork.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import org.fossify.contacts.R
import org.fossify.contacts.fork.ui.common.Face
import org.fossify.contacts.fork.ui.common.PhotoCache
import kotlin.math.roundToInt

private const val MAX_ZOOM = 5f

/**
 * A photo over the whole screen. It grows out of [from], where the page shows it, and goes back
 * there. Pinch or double tap to zoom, tap to close.
 */
@Composable
internal fun PhotoViewer(name: String, face: Face, from: Rect, onClosed: () -> Unit) {
    val context = LocalContext.current
    val uri = face.uriFor(1000.dp)
    val image by produceState(face.bitmap?.asImageBitmap() ?: PhotoCache.peek(uri, 640), face) {
        value = face.bitmap?.asImageBitmap() ?: PhotoCache.load(context, uri, 1080)
    }
    val open = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(Unit) { open.animateTo(1f, spec) }

    fun zoomTo(new: Float, moved: Offset = Offset.Zero) {
        zoom = new.coerceIn(1f, MAX_ZOOM)
        // The photo can't be pushed further than its own edge.
        val room = size * ((zoom - 1f) / 2f)
        pan = Offset((pan.x + moved.x).coerceIn(-room.x, room.x), (pan.y + moved.y).coerceIn(-room.y, room.y))
    }

    fun close() {
        scope.launch {
            zoomTo(1f)
            open.animateTo(0f, spec)
        }.invokeOnCompletion { onClosed() }
    }
    BackHandler { close() }

    val transform = rememberTransformableState { change, move, _ -> zoomTo(zoom * change, move) }
    val closeLabel = stringResource(R.string.fork_close)
    val scrim = MaterialTheme.colorScheme.scrim
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(scrim, alpha = open.value.coerceIn(0f, 1f) * 0.94f) }
            .transformable(transform)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { zoomTo(if (zoom > 1f) 1f else 2.5f) }, onTap = { close() })
            }
            .semantics { onClick(closeLabel) { close(); true } },
    ) {
        image?.let { picture ->
            Image(
                bitmap = picture,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val ratio = picture.width.toFloat() / picture.height
                        val fullWidth = minOf(constraints.maxWidth.toFloat(), constraints.maxHeight * ratio)
                        val fullHeight = fullWidth / ratio
                        size = Offset(fullWidth, fullHeight)
                        val p = open.value
                        val width = lerp(from.width, fullWidth, p).roundToInt().coerceAtLeast(1)
                        val height = lerp(from.height, fullHeight, p).roundToInt().coerceAtLeast(1)
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val x = lerp(from.left, (constraints.maxWidth - fullWidth) / 2f, p)
                            val y = lerp(from.top, (constraints.maxHeight - fullHeight) / 2f, p)
                            placeable.place(x.roundToInt(), y.roundToInt())
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = pan.x
                        translationY = pan.y
                        clip = true
                        // Round as on the page at first, a card once it is open.
                        shape = RoundedCornerShape(lerp(this.size.minDimension / 2f, 28.dp.toPx(), open.value.coerceIn(0f, 1f)))
                    },
            )
        }
    }
}
