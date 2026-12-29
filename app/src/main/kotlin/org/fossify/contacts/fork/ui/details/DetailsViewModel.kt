package org.fossify.contacts.fork.ui.details

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.getSocialActions
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.SocialAction
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.ui.common.PhotoCache
import org.fossify.contacts.fork.ui.common.accountTitle
import java.io.Serializable

@Immutable
data class DetailsState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val contact: Contact? = null,
    /** The contact itself plus any duplicates merged into this view. */
    val linked: List<Contact> = emptyList(),
    val sources: List<String> = emptyList(),
    val social: List<SocialAction> = emptyList(),
    val starred: Boolean = false,
    val visibleFields: Int = 0,
)

/** Where the screen's contact comes from: an id from inside the app, or a resolver for outside links. */
sealed interface ContactRef {
    data class ById(val id: Int, val isPrivate: Boolean) : ContactRef
    data class Resolved(val resolve: () -> Contact?) : ContactRef
}

/** The contact page that is open over the list, and the photo in the list it grew out of. */
data class OpenPage(val id: Int, val isPrivate: Boolean, val photoKey: String) : Serializable

@OptIn(FlowPreview::class)
class DetailsViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val repo = ForkContactsRepository(app)
    private val _state = MutableStateFlow(DetailsState())
    val state: StateFlow<DetailsState> = _state.asStateFlow()
    private var ref: ContactRef? = null
    private var loadJob: Job? = null
    private var observing = false

    /** Kept through a stop of the app, so coming back shows the same page. */
    val page: StateFlow<OpenPage?> = saved.getStateFlow(PAGE, null)

    init {
        page.value?.let { load(ContactRef.ById(it.id, it.isPrivate)) }
    }

    /** Opens the page on someone the list already loaded, so it is complete from its first frame. */
    fun open(contact: Contact, copies: List<Contact>, photoKey: String) {
        _state.value = DetailsState(
            loading = false,
            contact = contact,
            linked = copies,
            starred = copies.any { it.starred == 1 },
            visibleFields = getApplication<Application>().baseConfig.showContactFields,
        )
        saved[PAGE] = OpenPage(contact.id, contact.isPrivate(), photoKey)
        load(ContactRef.ById(contact.id, contact.isPrivate()))
    }

    fun close() {
        saved[PAGE] = null
        loadJob?.cancel()
        ref = null
    }

    fun load(ref: ContactRef) {
        this.ref = ref
        reload()
        if (!observing) {
            observing = true
            viewModelScope.launch {
                repo.changes().debounce(400).collect {
                    PhotoCache.clear()
                    reload()
                }
            }
        }
    }

    fun reload() {
        val current = ref ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val app = getApplication<Application>()
            val base = withContext(Dispatchers.IO) {
                when (current) {
                    is ContactRef.ById -> ContactsHelper(app).getContactWithId(current.id, current.isPrivate)
                    is ContactRef.Resolved -> current.resolve()
                }
            }
            if (base == null) {
                _state.update { it.copy(loading = false, missing = true) }
                return@launch
            }
            // Pin later reloads (after an edit) to the id, even when we came in by lookup key.
            if (current is ContactRef.Resolved) this@DetailsViewModel.ref = ContactRef.ById(base.id, base.isPrivate())

            val linked = repo.copiesOf(base)
            val merged = People.merge(base, linked.drop(1))
            val sources = withContext(Dispatchers.IO) { sourceNames(linked) }
            val social = withContext(Dispatchers.IO) {
                linked.flatMap { c -> runCatching { app.getSocialActions(c.id) }.getOrDefault(arrayListOf()) }
                    .distinctBy { it.packageName + it.label }
            }
            _state.value = DetailsState(
                loading = false,
                contact = merged,
                linked = linked,
                sources = sources,
                social = social,
                starred = linked.any { c -> c.starred == 1 },
                visibleFields = app.baseConfig.showContactFields,
            )
        }
    }

    fun toggleFavorite() {
        val s = _state.value
        val next = !s.starred
        _state.update { it.copy(starred = next) }
        viewModelScope.launch { repo.setFavorite(s.linked, next) }
    }

    /** Deletes the entries this page shows, which leaves out copies in hidden accounts. */
    suspend fun delete(): Boolean = repo.delete(_state.value.linked)

    private fun sourceNames(contacts: List<Contact>): List<String> {
        val app = getApplication<Application>()
        val accounts = repo.accounts()
        return contacts.map { c ->
            app.accountTitle(if (c.isPrivate()) ContactAccount.PRIVATE else accounts[c.id] ?: ContactAccount(c.source, ""))
        }.distinct()
    }

    private companion object {
        const val PAGE = "fork_open_page"
    }
}
