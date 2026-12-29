package org.fossify.contacts.fork.ui.group

import android.app.Application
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
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.extensions.config
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.ui.common.PhotoCache
import org.fossify.contacts.fork.ui.home.ContactItem
import org.fossify.contacts.fork.ui.home.toItem

@Immutable
data class GroupState(
    val group: Group,
    val members: List<ContactItem> = emptyList(),
    val selected: Set<Int> = emptySet(),
    val showPhotos: Boolean = true,
    val loading: Boolean = true,
    /** The group doesn't exist any more. */
    val gone: Boolean = false,
)

@OptIn(FlowPreview::class)
class GroupViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ForkContactsRepository(app)
    private val _state = MutableStateFlow(GroupState(Group(null, "")))
    val state: StateFlow<GroupState> = _state.asStateFlow()
    private var everyone = emptyList<ContactItem>()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            repo.changes().debounce(400).collect {
                PhotoCache.clear()
                refresh()
            }
        }
    }

    fun open(group: Group) {
        if (_state.value.group.id == null) _state.update { it.copy(group = group) }
        refresh()
    }

    fun refresh() {
        val id = _state.value.group.id ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val app = getApplication<Application>()
            everyone = repo.loadPeople().map { it.toItem(app) }
            val group = repo.loadGroups().firstOrNull { it.id == id }
            val members = everyone.filter { item -> item.contact.groups.any { it.id == id } }
            val ids = members.mapTo(mutableSetOf()) { it.id }
            _state.update {
                it.copy(
                    group = group ?: it.group,
                    members = members,
                    selected = it.selected.intersect(ids),
                    showPhotos = app.config.showContactThumbnails,
                    loading = false,
                    gone = group == null,
                )
            }
        }
    }

    fun toggle(id: Int) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun clearSelection() = _state.update { it.copy(selected = emptySet()) }

    /** Takes over what was ticked in the picker. */
    fun change(added: Set<Int>, removed: Set<Int>) = change {
        val group = _state.value.group
        repo.addToGroup(everyone.filter { it.id in added }.map { it.copies }, group)
        repo.removeFromGroup(everyone.filter { it.id in removed }.flatMap { it.copies }, group)
        clearSelection()
    }

    fun rename(title: String) = change { repo.renameGroup(_state.value.group, title) }

    fun delete() = change { repo.deleteGroup(_state.value.group) }

    fun setRingtone(ringtone: String) = change { repo.setRingtone(_state.value.members.flatMap { it.copies }, ringtone) }

    private fun change(what: suspend () -> Unit) {
        viewModelScope.launch {
            what()
            refresh()
        }
    }
}
