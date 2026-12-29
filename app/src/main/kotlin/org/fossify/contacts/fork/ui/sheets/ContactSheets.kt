package org.fossify.contacts.fork.ui.sheets

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import org.fossify.commons.extensions.isAValidFilename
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
import org.fossify.commons.helpers.SORT_BY_DATE_CREATED
import org.fossify.commons.helpers.SORT_BY_FIRST_NAME
import org.fossify.commons.helpers.SORT_BY_FULL_NAME
import org.fossify.commons.helpers.SORT_BY_MIDDLE_NAME
import org.fossify.commons.helpers.SORT_BY_SURNAME
import org.fossify.commons.helpers.SORT_DESCENDING
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.R
import org.fossify.contacts.extensions.config
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.data.SaveTargets
import org.fossify.contacts.fork.data.SourceCount
import org.fossify.contacts.fork.ui.common.CheckRow
import org.fossify.contacts.fork.ui.common.ChoiceRows
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.RowTexts
import org.fossify.contacts.fork.ui.common.SectionLabel
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.SheetButtons
import org.fossify.contacts.fork.ui.common.SheetChoice
import org.fossify.contacts.fork.ui.common.SheetTitle
import org.fossify.contacts.fork.ui.common.Sheets
import org.fossify.contacts.fork.ui.common.accountKind
import org.fossify.contacts.fork.ui.common.accountTitle
import org.fossify.contacts.fork.ui.common.choose
import org.fossify.contacts.fork.ui.common.confirm
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.commons.R as C

/** The order of the list. Every tap applies at once, so the list behind the sheet shows what it does. */
fun Sheets.sort(context: Context, onChanged: () -> Unit) = show {
    val config = context.config
    var sorting by remember { mutableIntStateOf(config.sorting) }
    var ownOrder by remember { mutableStateOf(config.isCustomOrderSelected) }
    val offeredOwnOrder = remember { config.isCustomOrderSelected }
    fun apply(new: Int) {
        sorting = new
        config.sorting = new
        onChanged()
    }

    SheetTitle(stringResource(C.string.sort_by))
    val kinds = listOf(
        SORT_BY_FIRST_NAME to C.string.first_name,
        SORT_BY_MIDDLE_NAME to C.string.middle_name,
        SORT_BY_SURNAME to C.string.surname,
        SORT_BY_FULL_NAME to C.string.full_name,
        SORT_BY_DATE_CREATED to R.string.fork_date_added,
    )
    val chosen = kinds.firstOrNull { sorting and it.first != 0 }?.first ?: SORT_BY_DATE_CREATED
    val direction = sorting and SORT_DESCENDING
    ChoiceRows(kinds.map { (kind, title) -> SheetChoice(stringResource(title), selected = kind == chosen) { apply(kind or direction) } })
    Box(Modifier.padding(top = 16.dp)) {
        ConnectedButtons(
            listOf(
                Triple(stringResource(C.string.ascending), Icons.Rounded.ArrowUpward, direction == 0),
                Triple(stringResource(C.string.descending), Icons.Rounded.ArrowDownward, direction != 0),
            ),
        ) { index -> apply(if (index == 0) chosen else chosen or SORT_DESCENDING) }
    }
    if (offeredOwnOrder) {
        Box(Modifier.padding(top = 16.dp)) {
            CheckRow(SegmentPosition.Single, stringResource(R.string.fork_own_order), ownOrder, supporting = stringResource(R.string.fork_own_order_body), onChange = {
                ownOrder = it
                config.isCustomOrderSelected = it
                onChanged()
            })
        }
    }
}

/** Buttons that touch, one of which is on. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectedButtons(buttons: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, Boolean>>, onPick: (Int) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        buttons.forEachIndexed { i, (text, icon, on) ->
            ToggleButton(
                checked = on,
                onCheckedChange = { onPick(i) },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    buttons.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                // Room for the longer word with a large text size.
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                Text(text, maxLines = 1)
            }
        }
    }
}

/** Which accounts the list shows. */
fun Sheets.filter(context: Context, onChanged: () -> Unit) = show { sheet ->
    val config = context.config
    val sources = rememberSources()
    var shown by remember(sources) {
        mutableStateOf(sources.orEmpty().map { People.identifier(it.account) }.filterNot { it in config.ignoredContactSources }.toSet())
    }
    SheetTitle(stringResource(R.string.fork_filter_title))
    SourceRows(sources, shown) { shown = it }
    SheetButtons(stringResource(C.string.ok), enabled = sources != null, onCancel = sheet::close, onConfirm = {
        val hidden = sources.orEmpty().map { People.identifier(it.account) }.filterNot { it in shown }.toHashSet()
        val changed = config.ignoredContactSources != hidden
        if (changed) config.ignoredContactSources = hidden
        sheet.close { if (changed) onChanged() }
    })
}

@Composable
private fun rememberSources(): List<SourceCount>? {
    val context = LocalContext.current
    val sources by produceState<List<SourceCount>?>(null) { value = ForkContactsRepository(context.applicationContext).sources() }
    return sources
}

/** A tick box for every place with contacts. [chosen] holds their "name:type". */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SourceRows(sources: List<SourceCount>?, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    if (sources == null) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        return
    }
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        sources.forEachIndexed { i, source ->
            val id = People.identifier(source.account)
            val count = pluralStringResource(R.plurals.fork_contacts_count, source.count, source.count)
            CheckRow(
                position = segmentPosition(i, sources.size),
                title = if (source.account.isPhone || source.account.isPrivate) context.accountTitle(source.account) else source.title,
                supporting = listOfNotNull(count, context.accountKind(source.account)).joinToString(" · "),
                checked = id in chosen,
                onChange = { onChange(if (it) chosen + id else chosen - id) },
            )
        }
    }
}

private val Fields = listOf(
    SHOW_PREFIX_FIELD to R.string.prefix,
    SHOW_FIRST_NAME_FIELD to C.string.first_name,
    SHOW_MIDDLE_NAME_FIELD to C.string.middle_name,
    SHOW_SURNAME_FIELD to C.string.surname,
    SHOW_SUFFIX_FIELD to R.string.suffix,
    SHOW_NICKNAME_FIELD to R.string.nickname,
    SHOW_PHONE_NUMBERS_FIELD to R.string.phone_numbers,
    SHOW_EMAILS_FIELD to R.string.emails,
    SHOW_ADDRESSES_FIELD to R.string.addresses,
    SHOW_STRUCTURED_ADDRESSES_FIELD to R.string.fork_addresses_by_parts,
    SHOW_EVENTS_FIELD to R.string.fork_dates,
    SHOW_WEBSITES_FIELD to R.string.websites,
    SHOW_IMS_FIELD to R.string.instant_messaging,
    SHOW_ORGANIZATION_FIELD to R.string.organization,
    SHOW_NOTES_FIELD to C.string.notes,
    SHOW_GROUPS_FIELD to R.string.groups,
    SHOW_RINGTONE_FIELD to R.string.fork_ringtone,
    SHOW_CONTACT_SOURCE_FIELD to R.string.fork_saved_in,
)

/** Which details a contact shows, on its page and while editing. */
fun Sheets.fields(context: Context, onChanged: () -> Unit) = show { sheet ->
    val config = context.config
    var shown by remember { mutableIntStateOf(config.showContactFields) }
    SheetTitle(stringResource(R.string.fork_choose_fields))
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        Fields.forEachIndexed { i, (flag, title) ->
            CheckRow(segmentPosition(i, Fields.size), stringResource(title), shown and flag != 0, onChange = {
                shown = if (it) shown or flag else shown and flag.inv()
            })
        }
    }
    SheetButtons(stringResource(C.string.ok), onCancel = sheet::close, onConfirm = {
        val changed = config.showContactFields != shown
        config.showContactFields = shown
        sheet.close { if (changed) onChanged() }
    })
}

/** Picks one of [accounts]. */
fun Sheets.account(context: Context, title: String, accounts: List<ContactAccount>, selected: ContactAccount?, onPick: (ContactAccount) -> Unit) = choose(
    title = title,
    choices = accountChoices(context, accounts, selected, onPick),
)

private fun accountChoices(context: Context, accounts: List<ContactAccount>, selected: ContactAccount?, onPick: (ContactAccount) -> Unit) = accounts.map { account ->
    SheetChoice(context.accountTitle(account), context.accountKind(account), selected = account == selected) { onPick(account) }
}

/** A name and a place for a new group. */
fun Sheets.newGroup(context: Context, onCreate: (title: String, account: ContactAccount) -> Unit) = show { sheet ->
    val targets = remember { SaveTargets(context) }
    val accounts = remember { targets.available() + ContactAccount.PRIVATE }
    var account by remember { mutableStateOf(targets.default()) }
    var title by remember { mutableStateOf("") }
    fun create() = sheet.close { onCreate(title.trim(), account) }
    SheetTitle(stringResource(R.string.fork_new_group))
    GroupNameField("", onChange = { title = it }, onDone = ::create)
    SectionLabel(stringResource(R.string.fork_saved_in), Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    ChoiceRows(accountChoices(context, accounts, account) { account = it })
    SheetButtons(stringResource(R.string.fork_create), enabled = title.isNotBlank(), onCancel = sheet::close, onConfirm = ::create)
}

/** Opens with the keyboard, and the keyboard's check mark does what the button of the sheet does. */
@Composable
private fun GroupNameField(name: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(name, TextRange(name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it.text)
        },
        label = { Text(stringResource(C.string.name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (text.text.isNotBlank()) onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
    )
}

/** Another name for a group. */
fun Sheets.renameGroup(group: Group, onRename: (String) -> Unit) = show { sheet ->
    var title by remember { mutableStateOf(group.title) }
    fun rename() = sheet.close { if (title.trim() != group.title) onRename(title.trim()) }
    SheetTitle(stringResource(R.string.fork_rename_group))
    GroupNameField(group.title, onChange = { title = it }, onDone = ::rename)
    SheetButtons(stringResource(C.string.rename), enabled = title.isNotBlank(), onCancel = sheet::close, onConfirm = ::rename)
}

/** Asks before deleting a group, and says what happens to the people in it. */
fun Sheets.deleteGroup(context: Context, group: Group, onDelete: () -> Unit) = confirm(
    title = context.getString(R.string.fork_delete_contact_title, group.title),
    body = context.getString(R.string.fork_delete_group_body),
    action = context.getString(C.string.delete),
    onConfirm = onDelete,
)

/** Ticks the groups someone is in. */
fun Sheets.groups(groups: List<Group>, selected: Set<Long?>, onNew: () -> Unit, onDone: (List<Group>) -> Unit) = show { sheet ->
    var chosen by remember { mutableStateOf(selected) }
    SheetTitle(stringResource(R.string.groups))
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        groups.forEachIndexed { i, group ->
            CheckRow(segmentPosition(i, groups.size + 1), group.title, group.id in chosen, onChange = {
                chosen = if (it) chosen + group.id else chosen - group.id
            })
        }
        NewGroupRow(groups.isEmpty()) {
            // What was ticked so far is kept, the new group is added to it.
            onDone(groups.filter { it.id in chosen })
            sheet.close(onNew)
        }
    }
    SheetButtons(stringResource(C.string.ok), onCancel = sheet::close, onConfirm = { sheet.close { onDone(groups.filter { it.id in chosen }) } })
}

/** Picks the group that the selected people go in. */
fun Sheets.addToGroup(groups: List<Group>, onNew: () -> Unit, onPick: (Group) -> Unit) = show { sheet ->
    SheetTitle(stringResource(R.string.add_to_group))
    Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
        groups.forEachIndexed { i, group ->
            SegmentedRow(
                position = segmentPosition(i, groups.size + 1),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { sheet.close { onPick(group) } },
            ) { RowTexts(group.title, null) }
        }
        NewGroupRow(groups.isEmpty()) { sheet.close(onNew) }
    }
}

@Composable
private fun NewGroupRow(alone: Boolean, onClick: () -> Unit) {
    SegmentedRow(
        position = if (alone) SegmentPosition.Single else SegmentPosition.Last,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onClick,
    ) {
        LeadingIcon(Icons.Rounded.GroupAdd)
        RowTexts(stringResource(R.string.fork_new_group), null)
    }
}

/** Where the people of a file go. */
fun Sheets.importContacts(context: Context, onImport: (ContactAccount) -> Unit) = show { sheet ->
    val targets = remember { SaveTargets(context) }
    var account by remember { mutableStateOf(targets.default()) }
    SheetTitle(stringResource(R.string.import_contacts))
    SectionLabel(stringResource(R.string.fork_save_them_in), Modifier.padding(start = 8.dp, bottom = 8.dp))
    ChoiceRows(accountChoices(context, remember { targets.available() }, account) { account = it })
    SheetButtons(stringResource(R.string.fork_import), onCancel = sheet::close, onConfirm = { sheet.close { onImport(account) } })
}

/** A name for the file and whose contacts go in it. The system asks where to put it. */
fun Sheets.exportContacts(context: Context, suggestedName: String, onExport: (filename: String, hidden: Set<String>) -> Unit) = show { sheet ->
    val sources = rememberSources()
    var name by remember { mutableStateOf(suggestedName) }
    var chosen by remember(sources) {
        val hidden = context.config.ignoredContactSources
        mutableStateOf(sources.orEmpty().map { People.identifier(it.account) }.filterNot { it in hidden }.toSet())
    }
    SheetTitle(stringResource(R.string.export_contacts))
    FileNameField(name) { name = it }
    SectionLabel(stringResource(R.string.fork_export_which), Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    SourceRows(sources, chosen) { chosen = it }
    SheetButtons(stringResource(R.string.fork_export), enabled = name.isFileName() && chosen.isNotEmpty(),onCancel = sheet::close, onConfirm = {
        val hidden = sources.orEmpty().map { People.identifier(it.account) }.filterNot { it in chosen }.toSet()
        sheet.close { onExport("$name.vcf", hidden) }
    })
}

/** What an automatic backup holds and where it goes. [sources] are account names, as upstream stores them. */
data class BackupChoice(val folder: String, val filename: String, val sources: Set<String>)

/** [pickFolder] opens the folder picker and answers with a path. */
fun Sheets.backup(
    current: BackupChoice,
    folderTitle: (String) -> String,
    pickFolder: (current: String, onPicked: (String) -> Unit) -> Unit,
    onSave: (BackupChoice) -> Unit,
) = show { sheet ->
    val sources = rememberSources()
    var folder by remember { mutableStateOf(current.folder) }
    var name by remember { mutableStateOf(current.filename) }
    var chosen by remember(sources) {
        val stored = current.sources
        mutableStateOf(sources.orEmpty().filter { stored.isEmpty() || it.account.name in stored }.map { People.identifier(it.account) }.toSet())
    }
    SheetTitle(stringResource(C.string.manage_automatic_backups))
    FileNameField(name, stringResource(R.string.fork_backup_name_help)) { name = it }
    Box(Modifier.padding(top = 16.dp)) {
        SegmentedRow(
            position = SegmentPosition.Single,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            onClick = { pickFolder(folder) { folder = it } },
        ) {
            LeadingIcon(Icons.Rounded.Folder)
            RowTexts(folderTitle(folder), stringResource(C.string.folder))
        }
    }
    SectionLabel(stringResource(R.string.fork_export_which), Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    SourceRows(sources, chosen) { chosen = it }
    SheetButtons(stringResource(C.string.save), enabled = name.isFileName() && chosen.isNotEmpty(),onCancel = sheet::close, onConfirm = {
        val names = sources.orEmpty().map { it.account }.filter { People.identifier(it) in chosen }.map { it.name }.toSet()
        sheet.close { onSave(BackupChoice(folder, name, names)) }
    })
}

private fun String.isFileName() = isNotBlank() && isAValidFilename()

@Composable
private fun FileNameField(name: String, help: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = name,
        onValueChange = onChange,
        label = { Text(stringResource(C.string.filename)) },
        suffix = { Text(".vcf") },
        supportingText = help?.let { { Text(it) } },
        isError = !name.isFileName(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}
