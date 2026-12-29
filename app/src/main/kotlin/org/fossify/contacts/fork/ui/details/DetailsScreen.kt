package org.fossify.contacts.fork.ui.details

import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Event
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event as EventIcon
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.launch
import org.fossify.commons.helpers.SHOW_ADDRESSES_FIELD
import org.fossify.commons.helpers.SHOW_CONTACT_SOURCE_FIELD
import org.fossify.commons.helpers.SHOW_EMAILS_FIELD
import org.fossify.commons.helpers.SHOW_EVENTS_FIELD
import org.fossify.commons.helpers.SHOW_GROUPS_FIELD
import org.fossify.commons.helpers.SHOW_IMS_FIELD
import org.fossify.commons.helpers.SHOW_NICKNAME_FIELD
import org.fossify.commons.helpers.SHOW_NOTES_FIELD
import org.fossify.commons.helpers.SHOW_ORGANIZATION_FIELD
import org.fossify.commons.helpers.SHOW_PHONE_NUMBERS_FIELD
import org.fossify.commons.helpers.SHOW_RINGTONE_FIELD
import org.fossify.commons.helpers.SHOW_WEBSITES_FIELD
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Email
import org.fossify.commons.models.contacts.Group
import org.fossify.commons.models.contacts.IM
import org.fossify.commons.models.contacts.SocialAction
import org.fossify.contacts.R
import org.fossify.contacts.fork.data.ContactDates
import org.fossify.contacts.fork.ui.common.BigAction
import org.fossify.contacts.fork.ui.common.BigActions
import org.fossify.contacts.fork.ui.common.ContactAvatar
import org.fossify.contacts.fork.ui.common.HeroShape
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.RowTexts
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedGroup
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.face
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.contacts.fork.ui.common.sharedPhoto
import kotlin.math.roundToInt
import org.fossify.commons.R as C

/** What the details screen asks its activity to do. */
interface DetailsActions {
    fun back()
    fun call(number: String?)
    fun message(number: String?)
    fun email(address: String?)
    fun openAddress(address: Address)
    fun openWebsite(url: String)
    fun openSocial(action: SocialAction)
    fun openGroup(group: Group)
    fun edit()
    fun share()
    fun openWith()
    fun delete()
    fun toggleFavorite()
    fun pickRingtone()
    fun ringtoneTitle(): String?
    fun shown(number: String): String
    fun phoneType(number: PhoneNumber): String
    fun emailType(email: Email): String
    fun addressType(address: Address): String
    fun imType(im: IM): String
    fun copy(text: String)
    fun monthDayPattern(): String
}

/** [photoKey] names the photo this page grew out of, when it was opened from a list. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailsScreen(state: DetailsState, actions: DetailsActions, photoKey: String? = null) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var confirmDelete by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<Rect?>(null) }
    val contact = state.contact
    val copiedText = stringResource(C.string.value_copied_to_clipboard)

    val copy: (String) -> Unit = { text ->
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        actions.copy(text)
        // Android 13+ confirms copies itself; only older versions need our snackbar.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            scope.launch { snackbar.showSnackbar(copiedText) }
        }
    }

    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val flight = remember(density, statusBar) { PhotoFlight(density, statusBar, listState) }
    val inBar by remember(flight) { derivedStateOf { flight.progress() >= 1f } }
    val titleAlpha by animateFloatAsState(if (inBar) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "titleAlpha")

    BoxWithConstraints(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    scrollBehavior = scrollBehavior,
                    title = {
                        Text(
                            contact?.let { displayName(it) } ?: "",
                            maxLines = 1,
                            modifier = Modifier
                                .padding(start = PhotoFlight.Small + 8.dp)
                                .alpha(titleAlpha),
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = actions::back) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.fork_back))
                        }
                    },
                    actions = {
                        if (contact != null) {
                            FavoriteButton(starred = state.starred) {
                                haptics.performHapticFeedback(if (state.starred) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                actions.toggleFavorite()
                            }
                            IconButton(onClick = actions::edit) {
                                Icon(Icons.Rounded.Edit, contentDescription = stringResource(C.string.edit))
                            }
                            OverflowMenu(actions = actions, onDelete = { confirmDelete = true })
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            },
        ) { padding ->
            when {
                state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
                contact == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text(stringResource(C.string.unknown_error_occurred))
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = padding.calculateTopPadding(), start = 16.dp, end = 16.dp, bottom = 32.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                ) {
                    item(key = "hero") { Hero(contact, actions) }
                    detailSections(contact, state, actions, copy)
                }
            }
        }

        if (!state.loading && contact != null) {
            FlyingPhoto(contact, flight, maxWidth, photoKey, hidden = viewer != null) { viewer = it }
        }
        viewer?.let { from ->
            if (contact != null) PhotoViewer(displayName(contact), contact.face(), from) { viewer = null }
        }
    }

    if (confirmDelete && contact != null) {
        val linked = state.linked.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.fork_delete_contact_title, displayName(contact))) },
            text = {
                Text(
                    if (linked > 1) {
                        stringResource(R.string.fork_delete_contact_linked_body, linked)
                    } else {
                        stringResource(R.string.fork_delete_contacts_body)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    actions.delete()
                }) { Text(stringResource(C.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

internal fun displayName(contact: Contact): String =
    contact.getNameToDisplay().ifBlank {
        contact.getFullCompany().ifBlank { contact.emails.firstOrNull()?.value ?: contact.phoneNumbers.firstOrNull()?.value ?: "" }
    }

/**
 * Where the big photo is while the page scrolls: it moves up with the page, shrinks on the way,
 * and stops in the top bar next to the name. Only read while laying out, so scrolling doesn't
 * compose the page again.
 */
private class PhotoFlight(private val density: Density, private val statusBar: Dp, val list: LazyListState) {
    private fun Dp.px() = with(density) { toPx() }

    /** From the photo's middle on the page to its middle in the bar. */
    private val distance = (BarHeight + HeroPadding + Large / 2).px() - (BarHeight / 2).px()

    private fun scrolled() = if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE

    fun progress() = (scrolled() / distance).coerceIn(0f, 1f)

    fun size() = lerp(Large.px(), Small.px(), progress()).roundToInt()

    fun position(width: Dp): IntOffset {
        val p = progress()
        val middleX = lerp(width.px() / 2, (BarStart + Small / 2).px(), p * p)
        val middleY = (statusBar + BarHeight / 2).px() + distance * (1f - p)
        return IntOffset((middleX - size() / 2f).roundToInt(), (middleY - size() / 2f).roundToInt())
    }

    companion object {
        val Large = 152.dp
        val Small = 36.dp
        val HeroPadding = 24.dp
        private val BarHeight = 64.dp
        private val BarStart = 56.dp
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FlyingPhoto(contact: Contact, flight: PhotoFlight, width: Dp, photoKey: String?, hidden: Boolean, onOpen: (Rect) -> Unit) {
    val face = contact.face()
    val shape = MaterialShapes.Cookie12Sided.toShape()
    val bounds = remember { arrayOf(Rect.Zero) }
    ContactAvatar(
        name = displayName(contact),
        face = face,
        size = PhotoFlight.Large,
        shape = shape,
        behind = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .offset { flight.position(width) }
            .layout { measurable, _ ->
                val size = flight.size()
                val placeable = measurable.measure(Constraints.fixed(size, size))
                layout(size, size) { placeable.place(0, 0) }
            }
            .sharedPhoto(photoKey)
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .onGloballyPositioned { bounds[0] = it.boundsInRoot() }
            // It lies on top of the page, so a swipe that starts on it has to be passed on.
            .scrollable(flight.list, Orientation.Vertical, reverseDirection = true)
            .clip(shape)
            .clickable(enabled = face.exists, onClickLabel = stringResource(R.string.fork_open_photo)) { onOpen(bounds[0]) },
    )
}

@Composable
private fun FavoriteButton(starred: Boolean, onClick: () -> Unit) {
    val pop = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    IconButton(onClick = onClick) {
        AnimatedContent(
            targetState = starred,
            transitionSpec = { (scaleIn(pop, initialScale = 0.4f) + fadeIn()) togetherWith fadeOut() },
            label = "star",
        ) { on ->
            Icon(
                if (on) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = stringResource(if (on) C.string.remove_from_favorites else C.string.add_to_favorites),
                tint = if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OverflowMenu(actions: DetailsActions, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.fork_more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            DropdownMenuItem(
                text = { Text(stringResource(C.string.share)) },
                leadingIcon = { Icon(Icons.Rounded.Share, null) },
                onClick = { open = false; actions.share() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(C.string.open_with)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                onClick = { open = false; actions.openWith() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(C.string.delete)) },
                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

/** The block at the top: room for the photo that [FlyingPhoto] draws, the name, and the buttons you use most. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(contact: Contact, actions: DetailsActions) {
    val name = displayName(contact)
    val subtitle = listOf(contact.organization.jobPosition, contact.organization.company)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .takeIf { it != name }
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeroShape)
            .background(colors.primaryContainer)
            .padding(top = PhotoFlight.HeroPadding, bottom = 16.dp, start = 16.dp, end = 16.dp),
    ) {
        Spacer(Modifier.size(PhotoFlight.Large))
        Text(
            text = name,
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = colors.onPrimaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp),
        )
        if (!subtitle.isNullOrEmpty()) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onPrimaryContainer,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        val buttons = buildList {
            if (contact.phoneNumbers.isNotEmpty()) {
                add(BigAction(Icons.Rounded.Call, stringResource(C.string.call), primary = true) { actions.call(null) })
                add(BigAction(Icons.AutoMirrored.Rounded.Message, stringResource(R.string.fork_text)) { actions.message(null) })
            }
            if (contact.emails.isNotEmpty()) add(BigAction(Icons.Rounded.Mail, stringResource(C.string.email)) { actions.email(null) })
        }
        if (buttons.isNotEmpty()) BigActions(buttons, Modifier.padding(top = 20.dp))
    }
}

private fun LazyListScope.detailSections(
    contact: Contact,
    state: DetailsState,
    actions: DetailsActions,
    copy: (String) -> Unit,
) {
    val show = state.visibleFields
    fun on(flag: Int) = show and flag != 0

    if (on(SHOW_PHONE_NUMBERS_FIELD) || on(SHOW_EMAILS_FIELD) || on(SHOW_ADDRESSES_FIELD) || on(SHOW_IMS_FIELD) || on(SHOW_WEBSITES_FIELD)) {
        val rows = buildList<DetailRow> {
            if (on(SHOW_PHONE_NUMBERS_FIELD)) contact.phoneNumbers.forEach { n ->
                add(
                    DetailRow(
                        icon = Icons.Rounded.Call,
                        value = actions.shown(n.value),
                        label = { actions.phoneType(n) + if (n.isPrimary) " · ★" else "" },
                        onClick = { actions.call(n.value) },
                        trailing = TrailingAction(Icons.AutoMirrored.Rounded.Message, R.string.fork_text) { actions.message(n.value) },
                    ),
                )
            }
            if (on(SHOW_EMAILS_FIELD)) contact.emails.forEach { e ->
                add(DetailRow(Icons.Rounded.Mail, e.value, { actions.emailType(e) }, onClick = { actions.email(e.value) }))
            }
            if (on(SHOW_ADDRESSES_FIELD)) contact.addresses.forEach { a ->
                add(DetailRow(Icons.Rounded.Place, a.value.trim(), { actions.addressType(a) }, onClick = { actions.openAddress(a) }))
            }
            if (on(SHOW_IMS_FIELD)) contact.IMs.forEach { im ->
                add(DetailRow(Icons.Rounded.Forum, im.value, { actions.imType(im) }))
            }
            if (on(SHOW_WEBSITES_FIELD)) contact.websites.forEach { w ->
                add(DetailRow(Icons.Rounded.Language, w, { null }, onClick = { actions.openWebsite(w) }))
            }
        }
        group("contact", R.string.fork_contact_info, rows, copy)
    }

    if (state.social.isNotEmpty()) {
        val rows = state.social.map { action ->
            DetailRow(Icons.Rounded.Apps, action.label, { null }, onClick = { actions.openSocial(action) }, copyable = false)
        }
        group("social", R.string.fork_connected_apps, rows, copy)
    }

    val about = buildList<DetailRow> {
        if (on(SHOW_NICKNAME_FIELD) && contact.nickname.isNotBlank()) {
            add(DetailRow(Icons.Rounded.Badge, contact.nickname, { null }, labelRes = R.string.nickname))
        }
        if (on(SHOW_ORGANIZATION_FIELD) && contact.organization.isNotEmpty()) {
            val org = contact.organization
            add(DetailRow(Icons.Rounded.Work, org.company.ifBlank { org.jobPosition }, { org.jobPosition.takeIf { org.company.isNotBlank() && it.isNotBlank() } }))
        }
        if (on(SHOW_EVENTS_FIELD)) contact.events.forEach { e ->
            val info = ContactDates.parse(e.value, monthDayPattern = actions.monthDayPattern())
            add(
                DetailRow(
                    icon = when (e.type) {
                        Event.TYPE_BIRTHDAY -> Icons.Rounded.Cake
                        Event.TYPE_ANNIVERSARY -> Icons.Rounded.Celebration
                        else -> Icons.Rounded.EventIcon
                    },
                    value = info?.formatted ?: e.value,
                    label = { null },
                    event = EventLine(e.type, info),
                ),
            )
        }
        if (on(SHOW_NOTES_FIELD) && contact.notes.isNotBlank()) {
            add(DetailRow(Icons.Rounded.StickyNote2, contact.notes.trim(), { null }, labelRes = C.string.notes, multiline = true))
        }
        if (on(SHOW_RINGTONE_FIELD)) {
            actions.ringtoneTitle()?.let { title ->
                add(DetailRow(Icons.Rounded.MusicNote, title, { null }, labelRes = R.string.fork_ringtone, onClick = actions::pickRingtone, copyable = false))
            }
        }
    }
    if (about.isNotEmpty()) group("about", R.string.fork_about_contact, about, copy)

    if (on(SHOW_GROUPS_FIELD) && contact.groups.isNotEmpty()) {
        item(key = "groups") {
            SegmentedGroup(title = stringResource(R.string.groups)) {
                SegmentedRow(position = segmentPosition(0, 1), minHeight = 56.dp) {
                    LeadingIcon(Icons.Rounded.Groups)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        contact.groups.forEach { g ->
                            AssistChip(
                                onClick = { actions.openGroup(g) },
                                label = { Text(g.title) },
                                shape = RoundedCornerShape(12.dp),
                                colors = AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                                border = null,
                            )
                        }
                    }
                }
            }
        }
    }

    if (on(SHOW_CONTACT_SOURCE_FIELD) && state.sources.isNotEmpty()) {
        item(key = "sources") {
            SegmentedGroup(title = stringResource(R.string.fork_saved_in)) {
                state.sources.forEachIndexed { i, source ->
                    SegmentedRow(position = segmentPosition(i, state.sources.size), minHeight = 56.dp) {
                        LeadingIcon(Icons.Rounded.AccountCircle)
                        RowTexts(source, null)
                    }
                }
            }
        }
    }
}

private class TrailingAction(val icon: ImageVector, val labelRes: Int, val onClick: () -> Unit)

private class EventLine(val type: Int, val info: ContactDates.Info?)

private class DetailRow(
    val icon: ImageVector,
    val value: String,
    val label: () -> String?,
    val onClick: (() -> Unit)? = null,
    val trailing: TrailingAction? = null,
    val labelRes: Int? = null,
    val copyable: Boolean = true,
    val multiline: Boolean = false,
    val event: EventLine? = null,
)

private fun LazyListScope.group(key: String, titleRes: Int, rows: List<DetailRow>, copy: (String) -> Unit) {
    if (rows.isEmpty()) return
    item(key = key) {
        SegmentedGroup(title = stringResource(titleRes)) {
            rows.forEachIndexed { index, row ->
                DetailRowView(row, segmentPosition(index, rows.size), copy)
            }
        }
    }
}

@Composable
private fun DetailRowView(row: DetailRow, position: SegmentPosition, copy: (String) -> Unit) {
    val supporting = row.event?.let { eventSupporting(it) } ?: row.labelRes?.let { stringResource(it) } ?: row.label()
    SegmentedRow(
        position = position,
        onClick = row.onClick,
        onLongClick = if (row.copyable) ({ copy(row.value) }) else null,
        onLongClickLabel = if (row.copyable) stringResource(R.string.fork_copy) else null,
        minHeight = 68.dp,
    ) {
        LeadingIcon(row.icon)
        RowTexts(row.value, supporting, maxLines = if (row.multiline) Int.MAX_VALUE else 4)
        row.trailing?.let { t ->
            FilledTonalIconButton(
                onClick = t.onClick,
                shapes = IconButtonDefaults.shapes(),
            ) {
                Icon(t.icon, contentDescription = stringResource(t.labelRes))
            }
        }
    }
}

@Composable
private fun eventSupporting(line: EventLine): String {
    val kind = stringResource(
        when (line.type) {
            Event.TYPE_BIRTHDAY -> C.string.birthday
            Event.TYPE_ANNIVERSARY -> C.string.anniversary
            else -> C.string.other
        },
    )
    val info = line.info ?: return kind
    val age = info.turning?.let {
        if (line.type == Event.TYPE_BIRTHDAY) {
            pluralStringResource(R.plurals.fork_turns, it, it)
        } else {
            pluralStringResource(R.plurals.fork_years, it, it)
        }
    }
    return listOfNotNull(kind, daysUntilText(info.daysUntil), age).joinToString(" · ")
}

/** "Today", "Tomorrow" or "In 5 days". */
@Composable
internal fun daysUntilText(days: Int) = when (days) {
    0 -> stringResource(R.string.fork_today)
    1 -> stringResource(R.string.fork_tomorrow)
    else -> pluralStringResource(R.plurals.fork_in_days, days, days)
}
