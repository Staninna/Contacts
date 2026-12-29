package org.fossify.contacts.fork.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.fossify.contacts.R
import org.fossify.contacts.fork.data.ContactSearch
import org.fossify.contacts.fork.ui.common.ContactAvatar
import org.fossify.contacts.fork.ui.common.Face
import org.fossify.contacts.fork.ui.common.HeroShape
import org.fossify.contacts.fork.ui.common.SectionLabel
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.contacts.fork.ui.common.sharedPhoto
import org.fossify.contacts.fork.ui.details.daysUntilText
import org.fossify.commons.R as C

internal val ListEdge = 16.dp

/** Room beside the rows for the letters on the right. */
internal val RailWidth = 20.dp

/** A shape per person, so the row of favorites feels hand-arranged but stays the same. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun favoriteShape(key: Int) = remember(key) {
    val shapes = listOf(
        MaterialShapes.Cookie9Sided,
        MaterialShapes.Clover4Leaf,
        MaterialShapes.Sunny,
        MaterialShapes.Cookie6Sided,
        MaterialShapes.Circle,
        MaterialShapes.Pentagon,
        MaterialShapes.SoftBurst,
        MaterialShapes.Cookie4Sided,
    )
    shapes[Math.floorMod(key, shapes.size)]
}.toShape()

@Composable
internal fun ContactsTab(
    state: HomeState,
    listState: LazyListState,
    bottom: Dp,
    actions: HomeActions,
    onToggleSelect: (Int) -> Unit,
) {
    if (state.contacts.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.PersonAdd,
            title = stringResource(C.string.no_contacts_found),
            body = stringResource(R.string.fork_no_contacts_body),
            action = stringResource(R.string.fork_create_contact),
            onAction = actions::createContact,
        )
        return
    }

    val sections = remember(state.contacts, state.byDate) { HomeLayout.sections(state.contacts, state.byDate) }
    // Everything above the first letter is one row each: the birthdays, when there are any, and the favorites.
    val above = if (state.birthdays.isEmpty()) 1 else 2
    val starts = remember(sections, above) { HomeLayout.starts(sections, above) }
    val hasRail = starts.size > 4

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = ListEdge, end = if (hasRail) ListEdge + RailWidth else ListEdge, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(SegmentGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.birthdays.isNotEmpty()) {
                item(key = "birthdays", contentType = "birthdays") { Birthdays(state.birthdays, actions, Modifier.animateItem()) }
            }
            item(key = "favorites", contentType = "favorites") { FavoritesRow(state.favorites, state.selected, actions, onToggleSelect) }

            sections.forEach { section ->
                if (section.letter != null) {
                    stickyHeader(key = "s-${section.letter}", contentType = "letter") { Letter(section.letter) }
                }
                itemsIndexed(section.items, key = { _, it -> it.id }, contentType = { _, _ -> "contact" }) { index, item ->
                    SwipeableContactRow(
                        item = item,
                        position = segmentPosition(index, section.items.size),
                        selected = item.id in state.selected,
                        selecting = state.selecting,
                        showPhoto = state.showThumbnails,
                        actions = actions,
                        onToggleSelect = onToggleSelect,
                        modifier = Modifier
                            .animateItem()
                            // Without letters nothing else keeps the rows off the favorites.
                            .padding(top = if (section.letter == null && index == 0) 20.dp else 0.dp),
                    )
                }
            }
        }

        if (hasRail) {
            AlphabetRail(
                letters = starts.keys.toList(),
                current = { starts.values.indexOfLast { it <= listState.firstVisibleItemIndex }.coerceAtLeast(0) },
                onLetter = { letter -> starts[letter]?.let { listState.requestScrollToItem(it) } },
                bottom = bottom,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/** The letter above its people. It stays at the top while they scroll by, so it needs a background. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Letter(letter: String) {
    Text(
        letter,
        style = MaterialTheme.typography.headlineMediumEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Birthdays(birthdays: List<Birthday>, actions: HomeActions, modifier: Modifier = Modifier) {
    if (birthdays.size == 1) {
        BirthdayCard(birthdays.first(), actions, modifier.padding(top = 8.dp).fillMaxWidth())
        return
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.padding(top = 8.dp)) {
        items(birthdays, key = { it.item.id }) { BirthdayCard(it, actions, Modifier.width(272.dp)) }
    }
}

@Composable
private fun BirthdayCard(birthday: Birthday, actions: HomeActions, modifier: Modifier = Modifier) {
    val item = birthday.item
    val key = "bd-${item.id}"
    val age = birthday.turning?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.fork_turns, it, it) }
    Surface(
        shape = HeroShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        onClick = { actions.openContact(item, key) },
        modifier = modifier.semantics { this.role = Role.Button },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            ContactAvatar(item.name, item.face, 56.dp, behind = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.sharedPhoto(key))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(daysUntilText(birthday.inDays), age).joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Icon(Icons.Rounded.Cake, contentDescription = stringResource(C.string.birthday))
        }
    }
}

@Composable
internal fun SelectedBadge(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible,
        modifier = modifier,
        enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()) + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.padding(3.dp).size(16.dp))
        }
    }
}

/** A contact row: pull to the end to call, back to text. Tap opens, holding selects. */
@Composable
private fun SwipeableContactRow(
    item: ContactItem,
    position: SegmentPosition,
    selected: Boolean,
    selecting: Boolean,
    showPhoto: Boolean,
    actions: HomeActions,
    onToggleSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    highlight: String = "",
    secondLine: String = item.subtitle,
) {
    val haptics = LocalHapticFeedback.current
    val callLabel = stringResource(C.string.call)
    val textLabel = stringResource(R.string.fork_text)
    val photoKey = "row-${item.id}"
    SwipeRow(
        enabled = item.hasPhone && !selecting,
        position = position,
        onCall = { actions.call(item) },
        onText = { actions.message(item) },
        modifier = modifier,
    ) {
        ContactRow(
            item = item,
            position = position,
            selected = selected,
            showPhoto = showPhoto,
            highlight = highlight,
            secondLine = secondLine,
            photoKey = photoKey,
            moreActions = if (!item.hasPhone) {
                emptyList()
            } else {
                listOf(
                    CustomAccessibilityAction(callLabel) { actions.call(item); true },
                    CustomAccessibilityAction(textLabel) { actions.message(item); true },
                )
            },
            onClick = { if (selecting) onToggleSelect(item.id) else actions.openContact(item, photoKey) },
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleSelect(item.id)
            },
        )
    }
}

@Composable
internal fun ContactRow(
    item: ContactItem,
    position: SegmentPosition,
    selected: Boolean,
    showPhoto: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    highlight: String = "",
    secondLine: String = item.subtitle,
    photoKey: String? = null,
    role: Role = Role.Button,
    moreActions: List<CustomAccessibilityAction> = emptyList(),
) {
    SegmentedRow(
        position = position,
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = if (onLongClick != null) stringResource(R.string.fork_select) else null,
        role = role,
        moreActions = moreActions,
        minHeight = 68.dp,
        modifier = modifier,
    ) {
        if (showPhoto || selected) {
            Box {
                ContactAvatar(
                    name = item.name,
                    face = if (showPhoto) item.face else Face(),
                    size = 44.dp,
                    behind = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Unspecified,
                    modifier = Modifier.sharedPhoto(photoKey),
                )
                SelectedBadge(visible = selected, modifier = Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = highlighted(item.name, highlight),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.starred) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = stringResource(C.string.favorites),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(start = 6.dp).size(16.dp),
                    )
                }
            }
            if (secondLine.isNotEmpty()) {
                Text(
                    text = highlighted(secondLine, highlight),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Bolds and tints the parts of [text] that match the words of [query], ignoring accents. */
@Composable
private fun highlighted(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val color = MaterialTheme.colorScheme.primary
    return remember(text, query, color) {
        val folded = ContactSearch.normalize(text)
        val ranges = mutableListOf<IntRange>()
        ContactSearch.normalize(query).split(' ').filter { it.isNotEmpty() }.forEach { word ->
            var start = folded.indexOf(word)
            while (start >= 0) {
                ranges += start until start + word.length
                start = folded.indexOf(word, start + word.length)
            }
        }
        // Folding keeps one char per base letter only when text is precomposed; bail out otherwise.
        if (folded.length != text.length) return@remember AnnotatedString(text)
        buildAnnotatedString {
            append(text)
            ranges.forEach { addStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold), it.first, it.last + 1) }
        }
    }
}

@Composable
internal fun SearchResults(
    state: HomeState,
    actions: HomeActions,
    onToggleSelect: (Int) -> Unit,
) {
    if (state.results.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.SearchOff,
            title = stringResource(R.string.fork_no_results_title),
            body = stringResource(R.string.fork_no_results_body, state.query.trim()),
            action = stringResource(R.string.fork_create_contact),
            onAction = actions::createContact,
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = ListEdge, end = ListEdge, top = 8.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        item(key = "count", contentType = "label") {
            SectionLabel(
                pluralStringResource(R.plurals.fork_results_count, state.results.size, state.results.size),
                Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
            )
        }
        itemsIndexed(state.results, key = { _, r -> r.item.id }, contentType = { _, _ -> "contact" }) { index, result ->
            SwipeableContactRow(
                item = result.item,
                position = segmentPosition(index, state.results.size),
                selected = result.item.id in state.selected,
                selecting = state.selecting,
                showPhoto = state.showThumbnails,
                actions = actions,
                onToggleSelect = onToggleSelect,
                highlight = state.query,
                secondLine = result.matchedPhone ?: result.item.subtitle,
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
internal fun GroupsTab(groups: List<GroupItem>, listState: LazyListState, bottom: Dp, actions: HomeActions) {
    if (groups.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.Groups,
            title = stringResource(R.string.no_groups),
            body = stringResource(R.string.fork_no_groups_body),
            action = stringResource(R.string.create_group),
            onAction = actions::createGroup,
        )
        return
    }
    val haptics = LocalHapticFeedback.current
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = ListEdge, end = ListEdge, top = 8.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(groups, key = { _, g -> g.group.id ?: g.title.hashCode().toLong() }) { index, group ->
            SegmentedRow(
                position = segmentPosition(index, groups.size),
                onClick = { actions.openGroup(group) },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    actions.groupOptions(group)
                },
                onLongClickLabel = stringResource(R.string.fork_more_options),
                minHeight = 76.dp,
                modifier = Modifier.animateItem(),
            ) {
                // As wide as three faces, so every name starts at the same place.
                Box(Modifier.width(78.dp), contentAlignment = Alignment.Center) {
                    GroupFaces(group.members, 48.dp, MaterialTheme.colorScheme.surfaceContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        pluralStringResource(R.plurals.fork_group_members, group.count, group.count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The first few people of a group, each partly over the one before, or an icon when nobody is in it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun GroupFaces(members: List<ContactItem>, size: Dp, behind: Color, max: Int = 3) {
    val faces = members.take(max)
    if (faces.isEmpty()) {
        Surface(
            shape = MaterialShapes.Cookie6Sided.toShape(),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(size / 2)) }
        }
        return
    }
    val step = if (max > 3) size * 0.62f else size * 0.3f
    Box(Modifier.width(size + step * (faces.size - 1))) {
        faces.forEachIndexed { i, face ->
            Surface(shape = CircleShape, color = behind, modifier = Modifier.offset(x = step * i).size(size)) {
                Box(Modifier.padding(2.dp)) { ContactAvatar(face.name, face.face, size - 4.dp, behind = behind) }
            }
        }
    }
}

/** A friendly empty state: an icon on a soft Expressive shape, a title, a line, and maybe a button. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            // Large text on a phone held sideways doesn't fit otherwise.
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = MaterialShapes.Cookie9Sided.toShape(),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(112.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp)) }
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (action != null && onAction != null) {
            FilledTonalButton(onClick = onAction, modifier = Modifier.padding(top = 24.dp)) { Text(action) }
        }
    }
}
