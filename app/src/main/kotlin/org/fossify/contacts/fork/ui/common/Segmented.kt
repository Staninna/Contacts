package org.fossify.contacts.fork.ui.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Where a row sits in a segmented group: decides which corners are round. */
enum class SegmentPosition { Single, First, Middle, Last }

fun segmentPosition(index: Int, count: Int) = when {
    count == 1 -> SegmentPosition.Single
    index == 0 -> SegmentPosition.First
    index == count - 1 -> SegmentPosition.Last
    else -> SegmentPosition.Middle
}

val SegmentOuterRadius = 24.dp
val SegmentInnerRadius = 4.dp
val SegmentPressedRadius = 16.dp
val SegmentGap = 2.dp

/** The one big block at the top of a page: a person's or a group's faces, name and buttons. */
val HeroShape = RoundedCornerShape(28.dp)

fun segmentShape(position: SegmentPosition, outer: Dp = SegmentOuterRadius, inner: Dp = SegmentInnerRadius) = when (position) {
    SegmentPosition.Single -> RoundedCornerShape(outer)
    SegmentPosition.First -> RoundedCornerShape(topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner)
    SegmentPosition.Middle -> RoundedCornerShape(inner)
    SegmentPosition.Last -> RoundedCornerShape(topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer)
}

/** The shape of a row that springs to 16 dp on every corner while [active]. */
@Composable
fun animatedSegmentShape(position: SegmentPosition, active: Boolean): RoundedCornerShape {
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Dp>()
    val inner by animateDpAsState(if (active) SegmentPressedRadius else SegmentInnerRadius, spec, label = "segmentInner")
    val outer by animateDpAsState(if (active) SegmentPressedRadius else SegmentOuterRadius, spec, label = "segmentOuter")
    // A spring can shoot past its target, and a corner can't be smaller than nothing.
    return segmentShape(position, outer.coerceAtLeast(0.dp), inner.coerceAtLeast(0.dp))
}

/**
 * One row of an Expressive segmented list: rows of a group sit 2dp apart, the group is
 * round on the outside and nearly square inside. Pressing a row gives all its corners the
 * same roundness, the feedback the system settings use.
 *
 * [selected] is null for rows that can't be selected, so screen readers only call out a
 * selection where there is one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SegmentedRow(
    position: SegmentPosition,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    role: Role? = Role.Button,
    /** What else a screen reader can offer for this row, such as what a swipe does. */
    moreActions: List<CustomAccessibilityAction> = emptyList(),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    minHeight: Dp = 64.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val isSelected = selected == true
    val color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else containerColor
    val clickModifier = if (onClick != null || onLongClick != null) {
        Modifier
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                onClickLabel = onClickLabel,
                onLongClickLabel = onLongClickLabel,
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick,
            )
            .semantics {
                if (role != null) this.role = role
                if (selected != null) this.selected = selected
                if (moreActions.isNotEmpty()) customActions = moreActions
            }
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = animatedSegmentShape(position, active = pressed || isSelected),
        color = color,
    ) {
        Row(
            modifier = clickModifier
                .heightIn(min = minHeight)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

/** A labelled group of segmented rows. */
@Composable
fun SegmentedGroup(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            SectionLabel(title, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
            content()
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Two lines of text that fill a row: a value and, below it, what it is. */
@Composable
fun RowScope.RowTexts(headline: String, supporting: String?, modifier: Modifier = Modifier, maxLines: Int = 2) {
    Column(modifier = modifier.weight(1f)) {
        Text(
            text = headline,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (!supporting.isNullOrEmpty()) {
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** An icon in a tinted circle, as the leading element of a detail row. */
@Composable
fun LeadingIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(40.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null) }
    }
}
