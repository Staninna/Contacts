package org.fossify.contacts.fork.ui.home

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import org.fossify.contacts.R
import org.fossify.contacts.fork.ui.common.ContactAvatar
import org.fossify.contacts.fork.ui.common.SectionLabel
import org.fossify.contacts.fork.ui.common.sharedPhoto

/** Which face is under the finger, how far it is from its place, and the order so far. */
@Stable
private class FavoritesDrag(val list: LazyListState, favorites: List<ContactItem>) {
    var order by mutableStateOf(favorites)
    var dragged by mutableStateOf<Int?>(null)
    var shift by mutableFloatStateOf(0f)
    var moved = false

    /** Trades places with the face the dragged one is over by now. */
    fun settle() {
        val visible = list.layoutInfo.visibleItemsInfo
        val me = visible.firstOrNull { it.key == dragged } ?: return
        val from = order.indexOfFirst { it.id == dragged }
        // The list hasn't been laid out again since the last trade, so its places are old.
        if (me.index != from) return
        val middle = me.offset + me.size / 2 + shift
        val other = visible.firstOrNull { it.key != dragged && it.index < order.size && middle >= it.offset && middle <= it.offset + it.size } ?: return
        if (from == list.firstVisibleItemIndex || other.index == list.firstVisibleItemIndex) {
            // The list holds on to its first face, and would scroll along with it.
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        order = moved(order, from, other.index)
        shift += me.offset - other.offset
        moved = true
    }

    /** How far the dragged face sticks out of the row, which decides how fast the row scrolls. */
    fun overhang(): Float {
        val info = list.layoutInfo
        val me = info.visibleItemsInfo.firstOrNull { it.key == dragged } ?: return 0f
        val start = me.offset + shift
        return when {
            start < info.viewportStartOffset -> start - info.viewportStartOffset
            start + me.size > info.viewportEndOffset -> start + me.size - info.viewportEndOffset
            else -> 0f
        }
    }
}

internal fun <T> moved(list: List<T>, from: Int, to: Int): List<T> = list.toMutableList().apply { add(to, removeAt(from)) }

/**
 * The favorites above the list. Holding a face selects it, and moving the finger from there drags
 * it to another place. The last tile adds people.
 */
@Composable
internal fun FavoritesRow(favorites: List<ContactItem>, selected: Set<Int>, actions: HomeActions, onToggleSelect: (Int) -> Unit) {
    val list = rememberLazyListState()
    val drag = remember { FavoritesDrag(list, favorites) }
    LaunchedEffect(favorites, drag.dragged) { if (drag.dragged == null) drag.order = favorites }
    LaunchedEffect(drag.dragged) {
        while (drag.dragged != null) {
            withFrameNanos {}
            val over = drag.overhang()
            if (over != 0f) {
                drag.shift += list.scrollBy(over * 0.15f)
                drag.settle()
            }
        }
    }
    Column {
        SectionLabel(stringResource(org.fossify.commons.R.string.favorites), Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp))
        LazyRow(
            state = list,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(drag.order, key = { _, it -> it.id }, contentType = { _, _ -> "face" }) { index, item ->
                val isDragged = drag.dragged == item.id
                val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                FavoriteTile(
                    item = item,
                    selected = item.id in selected,
                    selecting = selected.isNotEmpty(),
                    drag = drag,
                    position = index,
                    actions = actions,
                    onToggleSelect = onToggleSelect,
                    modifier = if (isDragged) {
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { translationX = if (rtl) -drag.shift else drag.shift }
                    } else {
                        Modifier.animateItem()
                    },
                )
            }
            // A row keeps the tile it starts with in sight, so with one key the first favorites would land out of view.
            val alone = drag.order.isEmpty()
            item(key = if (alone) "first" else "add", contentType = "add") { AddTile(alone, actions::pickFavorites) }
        }
    }
}

@Composable
private fun FavoriteTile(
    item: ContactItem,
    selected: Boolean,
    selecting: Boolean,
    drag: FavoritesDrag,
    position: Int,
    actions: HomeActions,
    onToggleSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val lifted = drag.dragged == item.id
    val scale by animateFloatAsState(if (lifted) 1.1f else if (selected) 0.86f else 1f, spring, label = "favScale")
    val isSelected by rememberUpdatedState(selected)
    val key = "fav-${item.id}"
    val selectLabel = stringResource(R.string.fork_select)
    val earlier = stringResource(R.string.fork_move_earlier)
    val later = stringResource(R.string.fork_move_later)

    fun moveBy(steps: Int): Boolean {
        val to = position + steps
        if (to !in drag.order.indices) return false
        drag.order = moved(drag.order, position, to)
        actions.orderFavorites(drag.order)
        return true
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button) { if (selecting) onToggleSelect(item.id) else actions.openContact(item, key) }
            .semantics {
                this.selected = selected
                onLongClick(selectLabel) { onToggleSelect(item.id); true }
                customActions = listOf(CustomAccessibilityAction(earlier) { moveBy(-1) }, CustomAccessibilityAction(later) { moveBy(1) })
            }
            .pointerInput(item.id, rtl) {
                var selectedByHold = false
                fun drop() {
                    if (drag.moved) {
                        actions.orderFavorites(drag.order)
                        // Holding was for the move, so it doesn't leave the face selected.
                        if (selectedByHold && isSelected) onToggleSelect(item.id)
                    }
                    scope.launch {
                        animate(drag.shift, 0f, animationSpec = spring) { value, _ -> drag.shift = value }
                        drag.dragged = null
                    }
                }
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedByHold = !isSelected
                        onToggleSelect(item.id)
                        drag.moved = false
                        drag.shift = 0f
                        drag.dragged = item.id
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        drag.shift += if (rtl) -amount.x else amount.x
                        val before = drag.order
                        drag.settle()
                        if (drag.order !== before) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    },
                    onDragEnd = ::drop,
                    onDragCancel = ::drop,
                )
            }
            .padding(vertical = 6.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            ContactAvatar(
                name = item.name,
                face = item.face,
                size = 72.dp,
                shape = favoriteShape(item.id),
                modifier = Modifier
                    .sharedPhoto(key)
                    .scale(scale),
            )
            SelectedBadge(visible = selected, modifier = Modifier.align(Alignment.BottomEnd))
        }
        TileName(item.name)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddTile(alone: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 80.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.fork_add_favorites), onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Surface(
            shape = MaterialShapes.Cookie9Sided.toShape(),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, contentDescription = null) }
        }
        TileName(stringResource(if (alone) R.string.fork_add_favorites else R.string.fork_add))
    }
}

@Composable
private fun TileName(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 6.dp),
    )
}
