package org.fossify.contacts.fork.ui.edit

import android.content.res.Resources
import android.provider.ContactsContract.CommonDataKinds.BaseTypes
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.fossify.commons.helpers.SHOW_ADDRESSES_FIELD
import org.fossify.commons.helpers.SHOW_CONTACT_SOURCE_FIELD
import org.fossify.commons.helpers.SHOW_EMAILS_FIELD
import org.fossify.commons.helpers.SHOW_EVENTS_FIELD
import org.fossify.commons.helpers.SHOW_FIRST_NAME_FIELD
import org.fossify.commons.helpers.SHOW_GROUPS_FIELD
import org.fossify.commons.helpers.SHOW_IMS_FIELD
import org.fossify.commons.helpers.SHOW_MIDDLE_NAME_FIELD
import org.fossify.commons.helpers.SHOW_NICKNAME_FIELD
import org.fossify.commons.helpers.SHOW_NOTES_FIELD
import org.fossify.commons.helpers.SHOW_ORGANIZATION_FIELD
import org.fossify.commons.helpers.SHOW_PHONE_NUMBERS_FIELD
import org.fossify.commons.helpers.SHOW_PREFIX_FIELD
import org.fossify.commons.helpers.SHOW_RINGTONE_FIELD
import org.fossify.commons.helpers.SHOW_STRUCTURED_ADDRESSES_FIELD
import org.fossify.commons.helpers.SHOW_SUFFIX_FIELD
import org.fossify.commons.helpers.SHOW_SURNAME_FIELD
import org.fossify.commons.helpers.SHOW_WEBSITES_FIELD
import org.fossify.contacts.R
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactDates
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.DraftAddress
import org.fossify.contacts.fork.data.DraftLine
import org.fossify.contacts.fork.ui.common.ContactAvatar
import org.fossify.contacts.fork.ui.common.Face
import org.fossify.contacts.fork.ui.common.HeroShape
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.RowTexts
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedGroup
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.commons.R as C

/** What the edit screen asks its activity to do. */
interface EditActions {
    fun update(change: (ContactDraft) -> ContactDraft)
    fun focusOn(key: Long?)
    fun leave()
    fun save()
    fun share()
    fun delete()
    fun changePhoto()
    fun pickRingtone()
    fun ringtoneTitle(ringtone: String?): String
    fun chooseGroups()
    fun chooseAccount()
    fun chooseFields()
    fun accountTitle(account: ContactAccount): String
    fun monthDayPattern(): String
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun EditScreen(state: EditState, changed: Boolean, snackbar: SnackbarHostState, actions: EditActions) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val haptics = LocalHapticFeedback.current
    var askSave by rememberSaveable { mutableStateOf(false) }
    val leave = { if (changed) askSave = true else actions.leave() }
    BackHandler(enabled = changed) { askSave = true }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().imePadding()) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(if (state.isNew) R.string.fork_create_contact else R.string.fork_edit_contact), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = leave) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.fork_close)) }
                },
                actions = {
                    if (!state.loading && !state.missing) {
                        val starred = state.draft.starred
                        IconButton(onClick = {
                            haptics.performHapticFeedback(if (starred) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                            actions.update { it.copy(starred = !it.starred) }
                        }) {
                            Icon(
                                if (starred) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = stringResource(if (starred) C.string.remove_from_favorites else C.string.add_to_favorites),
                                tint = if (starred) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        EditMenu(state.isNew, actions)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        floatingActionButton = {
            if (!state.loading && !state.missing) {
                ExtendedFloatingActionButton(
                    onClick = {
                        if (!state.saving) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            actions.save()
                        }
                    },
                    // The text of this button is hidden from screen readers, so the icon carries it.
                    icon = {
                        if (state.saving) {
                            LoadingIndicator(color = MaterialTheme.colorScheme.onPrimaryContainer)
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = stringResource(C.string.save))
                        }
                    },
                    text = { Text(stringResource(C.string.save)) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding(),
                )
            }
        },
    ) { padding ->
        if (state.loading || state.missing) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            return@Scaffold
        }
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .widthIn(max = 640.dp)
                    .padding(start = 16.dp, end = 16.dp, bottom = 112.dp),
            ) {
                PhotoBlock(state.draft.name, state.face, actions::changePhoto)
                NameFields(state, actions)
                Sections(state, actions)
            }
        }
    }

    if (askSave) {
        AlertDialog(
            onDismissRequest = { askSave = false },
            title = { Text(stringResource(R.string.fork_save_changes_title)) },
            text = { Text(stringResource(R.string.fork_save_changes_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askSave = false
                    actions.save()
                }) { Text(stringResource(C.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askSave = false
                    actions.leave()
                }) { Text(stringResource(C.string.discard)) }
            },
        )
    }
}

@Composable
private fun EditMenu(isNew: Boolean, actions: EditActions) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun item(icon: ImageVector, text: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.fork_more_options)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            item(Icons.Rounded.Tune, stringResource(R.string.fork_choose_fields), actions::chooseFields)
            if (!isNew) {
                item(Icons.Rounded.Share, stringResource(C.string.share), actions::share)
                item(Icons.Rounded.Delete, stringResource(C.string.delete), actions::delete)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PhotoBlock(name: String, face: Face, onChange: () -> Unit) {
    val label = stringResource(if (face.exists) R.string.change_photo else R.string.fork_add_photo)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeroShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(vertical = 20.dp),
    ) {
        val shape = MaterialShapes.Cookie12Sided.toShape()
        ContactAvatar(
            name = name,
            face = face,
            size = 128.dp,
            shape = shape,
            behind = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .clip(shape)
                .clickable(onClickLabel = label, onClick = onChange),
        )
        FilledTonalButton(onClick = onChange, modifier = Modifier.padding(top = 12.dp)) {
            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(label)
        }
    }
}

private class NameField(val flag: Int, val label: Int, val get: (ContactDraft) -> String, val set: ContactDraft.(String) -> ContactDraft)

private val NameFieldList = listOf(
    NameField(SHOW_PREFIX_FIELD, R.string.prefix, { it.prefix }, { copy(prefix = it) }),
    NameField(SHOW_FIRST_NAME_FIELD, C.string.first_name, { it.firstName }, { copy(firstName = it) }),
    NameField(SHOW_MIDDLE_NAME_FIELD, C.string.middle_name, { it.middleName }, { copy(middleName = it) }),
    NameField(SHOW_SURNAME_FIELD, C.string.surname, { it.surname }, { copy(surname = it) }),
    NameField(SHOW_SUFFIX_FIELD, R.string.suffix, { it.suffix }, { copy(suffix = it) }),
    NameField(SHOW_NICKNAME_FIELD, R.string.nickname, { it.nickname }, { copy(nickname = it) }),
)

/** The name parts you chose to see, plus any that hold something. The rest springs open on request. */
@Composable
private fun NameFields(state: EditState, actions: EditActions) {
    var all by rememberSaveable { mutableStateOf(false) }
    // Which parts were filled when the screen opened: a part must not vanish while its text is being cleared.
    val filled = remember { NameFieldList.filter { it.get(state.draft).isNotEmpty() } }
    val chosen = NameFieldList.filter { state.visibleFields and it.flag != 0 || it in filled }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    SegmentedGroup(title = stringResource(C.string.name)) {
        val shown = if (all) NameFieldList else chosen
        val rows = shown.size + if (all || chosen.size == NameFieldList.size) 0 else 1
        Column {
            NameFieldList.forEach { field ->
                AnimatedVisibility(
                    visible = field in shown,
                    enter = expandVertically(spatial) + fadeIn(effects),
                    exit = shrinkVertically(spatial) + fadeOut(effects),
                ) {
                    val index = shown.indexOf(field).coerceAtLeast(0)
                    FieldRow(
                        label = stringResource(field.label),
                        value = field.get(state.draft),
                        onChange = { text -> actions.update { field.set(it, text) } },
                        position = segmentPosition(index, rows.coerceAtLeast(1)),
                        icon = if (index == 0) Icons.Rounded.Person else null,
                        capitalization = KeyboardCapitalization.Words,
                        modifier = Modifier.padding(bottom = SegmentGap),
                    )
                }
            }
            if (rows > shown.size) {
                AddRow(stringResource(R.string.fork_more_name_fields), if (shown.isEmpty()) SegmentPosition.Single else SegmentPosition.Last) { all = true }
            }
        }
    }
}

@Composable
private fun Sections(state: EditState, actions: EditActions) {
    val draft = state.draft
    val resources = LocalResources.current
    // A section you chose not to see still shows when it holds something, and stays while you clear it.
    val opened = remember { state.draft }
    fun on(flag: Int, content: (ContactDraft) -> Any) = state.visibleFields and flag != 0 || listOf(content(draft), content(opened)).any {
        if (it is Collection<*>) it.isNotEmpty() else it.toString().isNotEmpty()
    }
    // A new line opens with the keyboard in it.
    fun add(change: ContactDraft.(Long) -> ContactDraft) {
        val key = newKey()
        actions.update { it.change(key) }
        actions.focusOn(key)
    }

    if (on(SHOW_PHONE_NUMBERS_FIELD) { it.phones }) {
        LineSection(
            title = stringResource(R.string.phone_numbers), field = stringResource(R.string.fork_phone), add = stringResource(R.string.fork_add_phone),
            icon = Icons.Rounded.Call, lines = draft.phones, state = state, actions = actions,
            edit = { f -> actions.update { it.copy(phones = f(it.phones)) } }, onAdd = { add { copy(phones = phones + DraftLine(it, null, "", Phone.TYPE_MOBILE)) } }, keyboard = KeyboardType.Phone,
        ) { line, change ->
            val kinds = remember { phoneKinds(resources) }
            KindChip(kinds, line.type, line.label, kindText(kinds, line, BaseTypes.TYPE_CUSTOM) { Phone.getTypeLabel(resources, line.type, line.label).toString() }, BaseTypes.TYPE_CUSTOM) { type, label ->
                change(line.copy(type = type, label = label))
            }
            if (draft.phones.size > 1 || line.primary) {
                FilterChip(
                    selected = line.primary,
                    onClick = { actions.update { d -> d.copy(phones = d.phones.map { it.copy(primary = it.key == line.key && !line.primary) }) } },
                    label = { Text(stringResource(R.string.fork_default_number)) },
                    leadingIcon = if (line.primary) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                )
            }
        }
    }

    if (on(SHOW_EMAILS_FIELD) { it.emails }) {
        LineSection(
            title = stringResource(R.string.emails), field = stringResource(C.string.email), add = stringResource(R.string.fork_add_email),
            icon = Icons.Rounded.Mail, lines = draft.emails, state = state, actions = actions,
            edit = { f -> actions.update { it.copy(emails = f(it.emails)) } }, onAdd = { add { copy(emails = emails + DraftLine(it, null, "", Email.TYPE_HOME)) } }, keyboard = KeyboardType.Email,
        ) { line, change ->
            val kinds = remember { emailKinds(resources) }
            KindChip(kinds, line.type, line.label, kindText(kinds, line, BaseTypes.TYPE_CUSTOM) { Email.getTypeLabel(resources, line.type, line.label).toString() }, BaseTypes.TYPE_CUSTOM) { type, label ->
                change(line.copy(type = type, label = label))
            }
        }
    }

    if (on(SHOW_ADDRESSES_FIELD) { it.addresses }) {
        val byParts = state.visibleFields and SHOW_STRUCTURED_ADDRESSES_FIELD != 0
        SegmentedGroup(title = stringResource(R.string.addresses)) {
            SpringyRows(
                items = draft.addresses,
                keyOf = { it.key },
                last = { position ->
                    AddRow(stringResource(R.string.fork_add_address), position) {
                        add { copy(addresses = addresses + DraftAddress(it, null, "", StructuredPostal.TYPE_HOME, byParts = byParts)) }
                    }
                },
            ) { address, position -> AddressRows(address, position, state.focus == address.key, actions) }
        }
    }

    if (on(SHOW_EVENTS_FIELD) { it.dates }) DateSection(draft, actions, resources)

    if (on(SHOW_WEBSITES_FIELD) { it.websites }) {
        LineSection(
            title = stringResource(R.string.websites), field = stringResource(R.string.fork_website), add = stringResource(R.string.fork_add_website),
            icon = Icons.Rounded.Language, lines = draft.websites, state = state, actions = actions,
            edit = { f -> actions.update { it.copy(websites = f(it.websites)) } }, onAdd = { add { copy(websites = websites + DraftLine(it, null, "", Website.TYPE_HOMEPAGE)) } }, keyboard = KeyboardType.Uri,
        )
    }

    if (on(SHOW_IMS_FIELD) { it.chats }) {
        LineSection(
            title = stringResource(R.string.instant_messaging), field = stringResource(R.string.fork_chat_name), add = stringResource(R.string.fork_add_chat),
            icon = Icons.Rounded.Forum, lines = draft.chats, state = state, actions = actions,
            edit = { f -> actions.update { it.copy(chats = f(it.chats)) } }, onAdd = { add { copy(chats = chats + DraftLine(it, null, "", Im.PROTOCOL_JABBER)) } },
        ) { line, change ->
            val kinds = remember { chatKinds(resources) }
            KindChip(kinds, line.type, line.label, kindText(kinds, line, Im.PROTOCOL_CUSTOM) { Im.getProtocolLabel(resources, line.type, line.label).toString() }, Im.PROTOCOL_CUSTOM) { type, label ->
                change(line.copy(type = type, label = label))
            }
        }
    }

    if (on(SHOW_ORGANIZATION_FIELD) { it.company + it.jobTitle }) {
        SegmentedGroup(title = stringResource(R.string.organization)) {
            FieldRow(
                stringResource(R.string.company), draft.company, { text -> actions.update { it.copy(company = text) } }, SegmentPosition.First,
                icon = Icons.Rounded.Work, capitalization = KeyboardCapitalization.Words,
            )
            FieldRow(
                stringResource(R.string.job_position), draft.jobTitle, { text -> actions.update { it.copy(jobTitle = text) } }, SegmentPosition.Last,
                icon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Sentences,
            )
        }
    }

    if (on(SHOW_NOTES_FIELD) { it.notes }) {
        SegmentedGroup(title = stringResource(C.string.notes)) {
            FieldRow(
                stringResource(C.string.notes), draft.notes, { text -> actions.update { it.copy(notes = text) } }, SegmentPosition.Single,
                icon = Icons.Rounded.StickyNote2, capitalization = KeyboardCapitalization.Sentences, singleLine = false,
            )
        }
    }

    if (on(SHOW_GROUPS_FIELD) { it.groups }) {
        SegmentedGroup(title = stringResource(R.string.groups)) {
            SegmentedRow(position = SegmentPosition.Single, onClick = actions::chooseGroups) {
                LeadingIcon(Icons.Rounded.Groups)
                if (draft.groups.isEmpty()) {
                    RowTexts(stringResource(R.string.add_to_group), null)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        draft.groups.forEach { group -> AssistChip(onClick = actions::chooseGroups, label = { Text(group.title) }) }
                    }
                }
            }
        }
    }

    val ringtone = on(SHOW_RINGTONE_FIELD) { it.ringtone.orEmpty() }
    val source = on(SHOW_CONTACT_SOURCE_FIELD) { "" } || state.isNew
    if (ringtone || source) {
        SegmentedGroup(title = stringResource(R.string.fork_more)) {
            val count = listOf(ringtone, source).count { it }
            if (ringtone) {
                SegmentedRow(position = segmentPosition(0, count), onClick = actions::pickRingtone) {
                    LeadingIcon(Icons.Rounded.MusicNote)
                    RowTexts(actions.ringtoneTitle(draft.ringtone), stringResource(R.string.fork_ringtone))
                }
            }
            if (source) {
                SegmentedRow(position = segmentPosition(count - 1, count), onClick = actions::chooseAccount) {
                    LeadingIcon(Icons.Rounded.AccountCircle)
                    RowTexts(actions.accountTitle(draft.account), stringResource(R.string.fork_saved_in))
                }
            }
        }
    }
}

/** Numbers, emails, chat names or websites: a field each, and a row that adds the next. */
@Composable
private fun LineSection(
    title: String,
    field: String,
    add: String,
    icon: ImageVector,
    lines: List<DraftLine>,
    state: EditState,
    actions: EditActions,
    edit: ((List<DraftLine>) -> List<DraftLine>) -> Unit,
    onAdd: () -> Unit,
    keyboard: KeyboardType = KeyboardType.Text,
    below: (@Composable (DraftLine, change: (DraftLine) -> Unit) -> Unit)? = null,
) {
    fun change(line: DraftLine) = edit { all -> all.map { if (it.key == line.key) line else it } }
    SegmentedGroup(title = title) {
        SpringyRows(items = lines, keyOf = { it.key }, last = { AddRow(add, it, onAdd) }) { line, position ->
            FieldRow(
                label = field,
                value = line.value,
                onChange = { change(line.copy(value = it)) },
                position = position,
                icon = icon,
                keyboard = keyboard,
                wantsFocus = state.focus == line.key,
                onFocused = { actions.focusOn(null) },
                trailing = { RemoveButton(line.value.ifBlank { field }) { edit { all -> all.filterNot { it.key == line.key } } } },
                below = below?.let { { it(line, ::change) } },
            )
        }
    }
}

@Composable
private fun RemoveButton(what: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.fork_remove_line, what), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private class AddressPart(val label: Int, val get: (DraftAddress) -> String, val set: DraftAddress.(String) -> DraftAddress)

private val AddressParts = listOf(
    AddressPart(R.string.street, { it.street }, { copy(street = it) }),
    AddressPart(R.string.neighborhood, { it.neighborhood }, { copy(neighborhood = it) }),
    AddressPart(R.string.postcode, { it.postcode }, { copy(postcode = it) }),
    AddressPart(R.string.city, { it.city }, { copy(city = it) }),
    AddressPart(R.string.region, { it.region }, { copy(region = it) }),
    AddressPart(R.string.country, { it.country }, { copy(country = it) }),
    AddressPart(R.string.pobox, { it.pobox }, { copy(pobox = it) }),
)

@Composable
private fun AddressRows(address: DraftAddress, position: SegmentPosition, wantsFocus: Boolean, actions: EditActions) {
    val resources = LocalResources.current
    val kinds = remember { addressKinds(resources) }
    val inside = if (position == SegmentPosition.First || position == SegmentPosition.Single) SegmentPosition.First else SegmentPosition.Middle
    fun change(new: DraftAddress) = actions.update { d -> d.copy(addresses = d.addresses.map { if (it.key == new.key) new else it }) }
    val kind: @Composable () -> Unit = {
        val line = DraftLine(address.key, null, "", address.type, address.label)
        KindChip(
            kinds, address.type, address.label,
            kindText(kinds, line, BaseTypes.TYPE_CUSTOM) { StructuredPostal.getTypeLabel(resources, address.type, address.label).toString() }, BaseTypes.TYPE_CUSTOM,
        ) { type, label -> change(address.copy(type = type, label = label)) }
    }
    val remove: @Composable () -> Unit = {
        val what = address.street.ifBlank { address.formatted }.ifBlank { stringResource(R.string.address) }
        RemoveButton(what) { actions.update { d -> d.copy(addresses = d.addresses.filterNot { it.key == address.key }) } }
    }
    if (!address.byParts) {
        FieldRow(
            stringResource(R.string.address), address.formatted, { change(address.copy(formatted = it)) }, inside, icon = Icons.Rounded.Place,
            capitalization = KeyboardCapitalization.Words, singleLine = false, wantsFocus = wantsFocus, onFocused = { actions.focusOn(null) },
            trailing = remove, below = kind,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        AddressParts.forEachIndexed { i, part ->
            FieldRow(
                stringResource(part.label), part.get(address), { change(part.set(address, it)) },
                if (i == 0) inside else SegmentPosition.Middle,
                icon = if (i == 0) Icons.Rounded.Place else null,
                capitalization = KeyboardCapitalization.Words,
                wantsFocus = wantsFocus && i == 0,
                onFocused = { actions.focusOn(null) },
                trailing = if (i == 0) remove else null,
                below = if (i == AddressParts.lastIndex) kind else null,
            )
        }
    }
}

@Composable
private fun DateSection(draft: ContactDraft, actions: EditActions, resources: Resources) {
    var picking by remember { mutableStateOf<DraftLine?>(null) }
    val kinds = remember { dateKinds(resources) }
    fun change(line: DraftLine) = actions.update { d -> d.copy(dates = d.dates.map { if (it.key == line.key) line else it }) }
    SegmentedGroup(title = stringResource(R.string.fork_dates)) {
        SpringyRows(
            items = draft.dates,
            keyOf = { it.key },
            last = { position ->
                AddRow(stringResource(R.string.fork_add_date), position) {
                    // The first date is most often a birthday.
                    val type = if (draft.dates.none { it.type == Event.TYPE_BIRTHDAY }) Event.TYPE_BIRTHDAY else Event.TYPE_ANNIVERSARY
                    picking = DraftLine(newKey(), null, "", type)
                }
            },
        ) { line, position ->
            SegmentedRow(position = position, onClick = { picking = line }) {
                LeadingIcon(Icons.Rounded.Cake)
                Column(Modifier.weight(1f)) {
                    Text(
                        ContactDates.parse(line.value, monthDayPattern = actions.monthDayPattern())?.formatted ?: line.value,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    KindChip(kinds, line.type, line.label, kindText(kinds, line, BaseTypes.TYPE_CUSTOM) { stringResourceOther(resources) }, null) { type, label ->
                        change(line.copy(type = type, label = label))
                    }
                }
                RemoveButton(kindText(kinds, line, BaseTypes.TYPE_CUSTOM) { stringResourceOther(resources) }) {
                    actions.update { d -> d.copy(dates = d.dates.filterNot { it.key == line.key }) }
                }
            }
        }
    }
    picking?.let { line ->
        DateDialog(line.value, onDismiss = { picking = null }) { value ->
            picking = null
            actions.update { d ->
                val new = line.copy(value = value)
                d.copy(dates = if (d.dates.any { it.key == line.key }) d.dates.map { if (it.key == line.key) new else it } else d.dates + new)
            }
        }
    }
}

private fun stringResourceOther(resources: Resources) = resources.getString(C.string.other)

/** The name of a kind. One this screen doesn't offer, like an assistant's number, still shows as what it is. */
private inline fun kindText(kinds: List<Pair<Int, String>>, line: DraftLine, customType: Int, other: () -> String) = when {
    line.type == customType && line.label.isNotBlank() -> line.label
    else -> kinds.firstOrNull { it.first == line.type }?.second ?: other()
}

private fun kindsOf(resources: Resources, vararg kinds: Pair<Int, Int>) = kinds.map { (type, title) -> type to resources.getString(title) }

private fun phoneKinds(resources: Resources) = kindsOf(
    resources,
    Phone.TYPE_MOBILE to C.string.mobile, Phone.TYPE_HOME to C.string.home, Phone.TYPE_WORK to C.string.work, Phone.TYPE_MAIN to C.string.main_number,
    Phone.TYPE_FAX_WORK to C.string.work_fax, Phone.TYPE_FAX_HOME to C.string.home_fax, Phone.TYPE_PAGER to C.string.pager, Phone.TYPE_OTHER to C.string.other,
)

private fun emailKinds(resources: Resources) = kindsOf(
    resources,
    Email.TYPE_HOME to C.string.home, Email.TYPE_WORK to C.string.work, Email.TYPE_MOBILE to C.string.mobile, Email.TYPE_OTHER to C.string.other,
)

private fun addressKinds(resources: Resources) =
    kindsOf(resources, StructuredPostal.TYPE_HOME to C.string.home, StructuredPostal.TYPE_WORK to C.string.work, StructuredPostal.TYPE_OTHER to C.string.other)

private fun dateKinds(resources: Resources) =
    kindsOf(resources, Event.TYPE_BIRTHDAY to C.string.birthday, Event.TYPE_ANNIVERSARY to C.string.anniversary, Event.TYPE_OTHER to C.string.other)

private fun chatKinds(resources: Resources) = kindsOf(
    resources,
    Im.PROTOCOL_JABBER to R.string.jabber, Im.PROTOCOL_SKYPE to R.string.skype, Im.PROTOCOL_GOOGLE_TALK to R.string.hangouts, Im.PROTOCOL_QQ to R.string.qq,
    Im.PROTOCOL_AIM to R.string.aim, Im.PROTOCOL_MSN to R.string.windows_live, Im.PROTOCOL_YAHOO to R.string.yahoo, Im.PROTOCOL_ICQ to R.string.icq,
)
