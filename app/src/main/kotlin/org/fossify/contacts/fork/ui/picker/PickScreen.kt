package org.fossify.contacts.fork.ui.picker

import android.app.Application
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.extensions.config
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.ui.common.LeadingIcon
import org.fossify.contacts.fork.ui.common.RowTexts
import org.fossify.contacts.fork.ui.common.SectionLabel
import org.fossify.contacts.fork.ui.common.SegmentGap
import org.fossify.contacts.fork.ui.common.SegmentPosition
import org.fossify.contacts.fork.ui.common.SegmentedRow
import org.fossify.contacts.fork.ui.common.segmentPosition
import org.fossify.contacts.fork.ui.home.AlphabetRail
import org.fossify.contacts.fork.ui.home.ContactItem
import org.fossify.contacts.fork.ui.home.ContactRow
import org.fossify.contacts.fork.ui.home.EmptyState
import org.fossify.contacts.fork.ui.home.HomeLayout
import org.fossify.contacts.fork.ui.home.Letter
import org.fossify.contacts.fork.ui.home.ListEdge
import org.fossify.contacts.fork.ui.home.RailWidth
import org.fossify.contacts.fork.ui.home.SearchField
import org.fossify.contacts.fork.ui.home.SearchResult
import org.fossify.contacts.fork.ui.home.searchPeople
import org.fossify.contacts.fork.ui.home.toItem
import org.fossify.commons.R as C

/** What the picker is for. */
enum class PickKind {
    /** Another app wants a contact, a phone number or an email address. */
    Contact, PhoneNumber, EmailAddress,

    /** Another app has a number or address, to save with someone who is there already or with someone new. */
    SaveWith,

    /** The app itself wants several people, for the favorites or a group. */
    Several;

    /** Whether [contact] has what is asked for. Other apps can't read numbers of private contacts by their address. */
    fun offers(contact: Contact) = when (this) {
        PhoneNumber -> !contact.isPrivate() && contact.phoneNumbers.isNotEmpty()
        EmailAddress -> !contact.isPrivate() && contact.emails.isNotEmpty()
        else -> true
    }

    val mimeType
        get() = when (this) {
            PhoneNumber -> Phone.CONTENT_ITEM_TYPE
            EmailAddress -> Email.CONTENT_ITEM_TYPE
            else -> null
        }
}

@Immutable
data class PickState(
    val kind: PickKind,
    val title: String,
    val loading: Boolean = true,
    val people: List<ContactItem> = emptyList(),
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val selected: Set<Int> = emptySet(),
    val showPhotos: Boolean = true,
)

class PickViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(PickState(PickKind.Contact, ""))
    val state: StateFlow<PickState> = _state.asStateFlow()
    private var initial = emptySet<Int>()

    /** [selected] are the people who are in already. Without a permission only private contacts are found. */
    fun open(kind: PickKind, title: String, selected: Set<Int>) {
        initial = selected
        val ticked = saved.get<IntArray>(TICKED)?.toSet() ?: selected
        _state.update { it.copy(kind = kind, title = title, selected = ticked) }
        viewModelScope.launch {
            val app = getApplication<Application>()
            val people = ForkContactsRepository(app).loadPeople().map { it.toItem(app) }.filter { item -> item.copies.any(kind::offers) }
            _state.update { it.copy(loading = false, people = people, results = searchPeople(it.query, people), showPhotos = app.config.showContactThumbnails) }
        }
    }

    fun search(query: String) = _state.update { it.copy(query = query, results = searchPeople(query, it.people)) }

    fun toggle(id: Int) {
        _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }
        saved[TICKED] = _state.value.selected.toIntArray()
    }

    val added get() = _state.value.selected - initial
    val removed get() = initial - _state.value.selected

    private companion object {
        const val TICKED = "ticked"
    }
}

/** What the picker asks its activity to do. */
interface PickActions {
    fun back()
    fun pick(item: ContactItem)
    fun createContact()
    fun done()
}

/** One list with a search field, for every place where someone has to be picked. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PickScreen(state: PickState, actions: PickActions, onSearch: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val several = state.kind == PickKind.Several
    BackHandler(enabled = state.query.isNotEmpty()) {
        onSearch("")
        focus.clearFocus()
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            SearchField(
                query = state.query,
                onQueryChange = onSearch,
                leading = {
                    IconButton(onClick = actions::back) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.fork_back))
                    }
                },
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
        floatingActionButton = {
            if (several && !state.loading) {
                val done = stringResource(R.string.fork_done)
                ExtendedFloatingActionButton(
                    onClick = actions::done,
                    // The text of this button is hidden from screen readers, so the icon carries it.
                    icon = { Icon(Icons.Rounded.Check, contentDescription = done) },
                    text = { Text(done) },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .imePadding(),
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
        ) {
            when {
                state.loading -> LoadingIndicator(Modifier.align(Alignment.Center))
                state.people.isEmpty() && state.kind != PickKind.SaveWith -> EmptyState(
                    icon = Icons.Rounded.PersonSearch,
                    title = stringResource(C.string.no_contacts_found),
                    body = when (state.kind) {
                        PickKind.PhoneNumber -> stringResource(R.string.no_contacts_with_phone_numbers)
                        PickKind.EmailAddress -> stringResource(R.string.no_contacts_with_emails)
                        else -> stringResource(R.string.fork_no_contacts_body)
                    },
                )
                else -> People(state, actions, several)
            }
        }
    }
}

@Composable
private fun People(state: PickState, actions: PickActions, several: Boolean) {
    val list = rememberLazyListState()
    val searching = state.query.isNotBlank()
    val sections = remember(state.people, state.results, searching) {
        HomeLayout.sections(if (searching) state.results.map { it.item } else state.people, byDate = searching)
    }
    val matches = remember(state.results) { state.results.associate { it.item.id to it.matchedPhone } }
    val above = if (state.kind == PickKind.SaveWith) 2 else 1
    val starts = remember(sections, above) { HomeLayout.starts(sections, above) }
    val hasRail = starts.size > 4
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + if (several) 96.dp else 24.dp

    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = ListEdge, end = if (hasRail) ListEdge + RailWidth else ListEdge, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.kind == PickKind.SaveWith) {
            item(key = "new") {
                SegmentedRow(SegmentPosition.Single, onClick = actions::createContact, modifier = Modifier.padding(top = 8.dp)) {
                    LeadingIcon(Icons.Rounded.PersonAdd)
                    RowTexts(stringResource(R.string.fork_create_contact), null)
                }
            }
        }
        item(key = "title") { SectionLabel(state.title, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp)) }
        sections.forEach { section ->
            if (section.letter != null) stickyHeader(key = "s-${section.letter}", contentType = "letter") { Letter(section.letter) }
            itemsIndexed(section.items, key = { _, it -> it.id }, contentType = { _, _ -> "contact" }) { index, item ->
                ContactRow(
                    item = item,
                    position = segmentPosition(index, section.items.size),
                    selected = several && item.id in state.selected,
                    showPhoto = state.showPhotos,
                    onClick = { actions.pick(item) },
                    onLongClick = null,
                    highlight = state.query,
                    secondLine = matches[item.id] ?: item.subtitle,
                    role = if (several) Role.Checkbox else Role.Button,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (searching && sections.isEmpty()) {
            item(key = "none") {
                Text(
                    stringResource(R.string.fork_no_results_body, state.query.trim()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
    if (hasRail) {
        Box(Modifier.fillMaxSize()) {
            AlphabetRail(
                letters = starts.keys.toList(),
                current = { starts.values.indexOfLast { it <= list.firstVisibleItemIndex }.coerceAtLeast(0) },
                onLetter = { letter -> starts[letter]?.let { list.requestScrollToItem(it) } },
                bottom = bottom,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}
