package org.fossify.contacts.fork.ui.home

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.commons.helpers.SORT_BY_FIRST_NAME
import org.fossify.commons.helpers.SORT_BY_FULL_NAME
import org.fossify.commons.helpers.SORT_BY_MIDDLE_NAME
import org.fossify.commons.helpers.SORT_BY_SURNAME
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.extensions.config
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactSearch
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.Person
import org.fossify.contacts.fork.ui.common.Face
import org.fossify.contacts.fork.ui.common.PhotoCache
import org.fossify.contacts.fork.ui.common.face
import org.fossify.contacts.fork.ui.common.shownNumber

/** One row of the contact list, with everything the row needs precomputed. */
@Immutable
data class ContactItem(
    val id: Int,
    val name: String,
    val subtitle: String,
    val section: String,
    val face: Face,
    val starred: Boolean,
    val hasPhone: Boolean,
    /** The details of every entry this row stands for. */
    val contact: Contact,
    /** Those entries themselves: what deleting or starring this row acts on. */
    val copies: List<Contact> = listOf(contact),
)

@Immutable
data class GroupItem(val group: Group, val title: String, val count: Int, val members: List<ContactItem>)

@Immutable
data class SearchResult(val item: ContactItem, val matchedPhone: String?)

@Immutable
data class HomeState(
    val loading: Boolean = true,
    val hasPermission: Boolean = true,
    val contacts: List<ContactItem> = emptyList(),
    val favorites: List<ContactItem> = emptyList(),
    val groups: List<GroupItem> = emptyList(),
    val birthdays: List<Birthday> = emptyList(),
    /** The list follows the date people were added, so letters would say nothing. */
    val byDate: Boolean = false,
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val selected: Set<Int> = emptySet(),
    val showThumbnails: Boolean = true,
) {
    val selecting get() = selected.isNotEmpty()
    val searching get() = query.isNotBlank()

    /** The rows on the screen right now: during a search only the people it found. */
    val listed get() = if (searching) results.map { it.item } else contacts
    val selectedItems get() = contacts.filter { it.id in selected }

    fun withAllSelected() = copy(selected = listed.mapTo(mutableSetOf()) { it.id })
}

@OptIn(FlowPreview::class)
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ForkContactsRepository(app)
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var observing = false

    /** Loads (or reloads) everything. Safe to call often: a running load is replaced. */
    fun refresh() {
        if (!repo.hasReadPermission()) {
            _state.update { it.copy(loading = false, hasPermission = false) }
            return
        }
        startObserving()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val config = app.config
            val items = repo.loadPeople().map { it.toItem(app) }
            val groups = repo.loadGroups()
            val byId = items.associateBy { it.id }
            val groupItems = groups.map { group ->
                val members = items.filter { item -> item.contact.groups.any { it.id == group.id } }
                GroupItem(group, group.title, members.size, members)
            }.sortedBy { it.title.lowercase() }
            val favorites = items.filter { it.starred }
            _state.update { s ->
                s.copy(
                    loading = false,
                    hasPermission = true,
                    contacts = items,
                    favorites = if (config.isCustomOrderSelected) FavoritesOrder.sort(favorites, FavoritesOrder.parse(config.favoritesContactsOrder)) else favorites,
                    groups = groupItems,
                    birthdays = Birthdays.upcoming(items),
                    byDate = config.sorting and (SORT_BY_FIRST_NAME or SORT_BY_MIDDLE_NAME or SORT_BY_SURNAME or SORT_BY_FULL_NAME) == 0,
                    selected = s.selected.filterTo(mutableSetOf()) { it in byId },
                    showThumbnails = config.showContactThumbnails,
                    results = searchPeople(s.query, items),
                )
            }
        }
    }

    private fun startObserving() {
        if (observing) return
        observing = true
        viewModelScope.launch {
            repo.changes().debounce(400).collect {
                PhotoCache.clear()
                refresh()
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query, results = searchPeople(query, it.contacts)) }
    }

    fun toggleSelection(id: Int) {
        _state.update { s ->
            val next = if (id in s.selected) s.selected - id else s.selected + id
            s.copy(selected = next)
        }
    }

    fun selectAll() {
        _state.update { it.withAllSelected() }
    }

    fun clearSelection() {
        _state.update { it.copy(selected = emptySet()) }
    }

    fun setFavorite(items: List<ContactItem>, favorite: Boolean) = change {
        repo.setFavorite(items.flatMap { it.copies }, favorite)
        clearSelection()
    }

    /** Takes over what was ticked in the picker. */
    fun changeFavorites(added: Set<Int>, removed: Set<Int>) = change {
        val people = _state.value.contacts
        repo.setFavorite(people.filter { it.id in added }.flatMap { it.copies }, true)
        repo.setFavorite(people.filter { it.id in removed }.flatMap { it.copies }, false)
    }

    /** Keeps the order the favorites were dragged into. From then on it wins over the order of the list. */
    fun orderFavorites(favorites: List<ContactItem>) {
        val config = getApplication<Application>().config
        config.favoritesContactsOrder = FavoritesOrder.format(favorites)
        config.isCustomOrderSelected = true
        _state.update { it.copy(favorites = favorites) }
    }

    fun delete(items: List<ContactItem>) = change {
        repo.delete(items.flatMap { it.copies })
        clearSelection()
    }

    fun addToGroup(items: List<ContactItem>, group: Group, onDone: () -> Unit) = change {
        repo.addToGroup(items.map { it.copies }, group)
        clearSelection()
        onDone()
    }

    fun createGroup(title: String, account: ContactAccount, onDone: (Group?) -> Unit) = change { onDone(repo.createGroup(title, account)) }

    fun renameGroup(group: Group, title: String) = change { repo.renameGroup(group, title) }

    fun deleteGroup(group: Group) = change { repo.deleteGroup(group) }

    private fun change(what: suspend () -> Unit) {
        viewModelScope.launch {
            what()
            refresh()
        }
    }
}

/** Finds people by name, number, email, company or nickname, the best matches first. */
internal fun searchPeople(query: String, items: List<ContactItem>): List<SearchResult> {
    if (query.isBlank()) return emptyList()
    val byId = items.associateBy { it.id }
    val candidates = items.map { item ->
        val c = item.contact
        ContactSearch.Candidate(
            key = item.id,
            name = item.name,
            extra = listOfNotNull(
                c.nickname,
                c.organization.company,
                c.organization.jobPosition,
            ) + c.emails.map { it.value },
            phoneNumbers = c.phoneNumbers.map { it.value },
        )
    }
    return ContactSearch.search(query, candidates).mapNotNull { m ->
        byId[m.key]?.let { SearchResult(it, m.matchedPhone) }
    }
}

internal fun Person.toItem(context: Context): ContactItem =
    merged.toItem(context.config.showPhoneNumbers, context::shownNumber).copy(copies = copies)

internal fun Contact.toItem(showPhoneNumbers: Boolean, shown: (String) -> String = { it }): ContactItem {
    val display = getNameToDisplay().ifBlank { emails.firstOrNull()?.value ?: phoneNumbers.firstOrNull()?.value ?: "" }
    val primaryPhone = (phoneNumbers.firstOrNull { it.isPrimary } ?: phoneNumbers.firstOrNull())?.value
    val company = listOf(organization.jobPosition, organization.company).filter { it.isNotBlank() }.joinToString(" · ")
    val subtitle = when {
        showPhoneNumbers && primaryPhone != null -> shown(primaryPhone)
        company.isNotEmpty() && company != display -> company
        else -> ""
    }
    return ContactItem(
        id = id,
        name = display,
        subtitle = subtitle,
        section = ContactSearch.sectionOf(getBubbleText().ifBlank { display }),
        face = face(),
        starred = starred == 1,
        hasPhone = phoneNumbers.isNotEmpty(),
        contact = this,
    )
}
