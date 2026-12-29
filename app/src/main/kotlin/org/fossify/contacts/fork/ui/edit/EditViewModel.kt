package org.fossify.contacts.fork.ui.edit

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.helpers.SHOW_STRUCTURED_ADDRESSES_FIELD
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.fork.data.CannotHoldException
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.ContactEditor
import org.fossify.contacts.fork.data.DraftPhoto
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.SaveTargets
import org.fossify.contacts.fork.data.SavedContact
import org.fossify.contacts.fork.ui.common.Face
import org.fossify.contacts.fork.ui.common.face

@Immutable
data class EditState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val isNew: Boolean = true,
    val draft: ContactDraft = ContactDraft(),
    /** The contact as stored, null for a new one. */
    val contact: Contact? = null,
    val visibleFields: Int = 0,
    val saving: Boolean = false,
    /** The line another app or the screen just added, which gets the keyboard. */
    val focus: Long? = null,
) {
    val face
        get() = when (val photo = draft.photo) {
            is DraftPhoto.Picked -> Face(full = photo.uri)
            DraftPhoto.Removed -> Face()
            DraftPhoto.Unchanged -> contact?.face() ?: Face()
        }
}

sealed interface SaveResult {
    data class Saved(val contact: SavedContact) : SaveResult
    data object Empty : SaveResult
    data object CannotHold : SaveResult
    data class Failed(val error: Exception) : SaveResult
}

class EditViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val repo = ForkContactsRepository(app)
    private val editor = ContactEditor(app)
    private val targets = SaveTargets(app)
    private var original: ContactEditor.Original? = null
    private var started = false

    var state by mutableStateOf(EditState())
        private set

    val changed get() = original?.let { state.draft.differsFrom(it.draft) } ?: false

    /**
     * Opens a contact, or a new one when [find] is null. [prefill] adds what another app sent
     * along. Android may stop this app while the camera is open, so a draft kept from before
     * wins over the stored contact.
     */
    fun open(find: (suspend (ForkContactsRepository) -> Contact?)?, prefill: (ContactDraft) -> Prefilled) {
        if (started) return
        started = true
        viewModelScope.launch {
            val config = getApplication<Application>().baseConfig
            val contact = find?.invoke(repo)
            val loaded = when {
                find == null -> editor.blank(withContext(Dispatchers.IO) { targets.default() })
                contact == null -> null
                else -> editor.load(contact, byParts = config.showContactFields and SHOW_STRUCTURED_ADDRESSES_FIELD != 0)
            }
            if (loaded == null) {
                state = state.copy(loading = false, missing = true)
                return@launch
            }
            original = loaded
            val kept = saved.get<ContactDraft>(DRAFT)
            val filled = if (kept == null) prefill(loaded.draft) else Prefilled(kept)
            state = EditState(
                loading = false,
                isNew = loaded.isNew,
                draft = filled.draft,
                contact = contact,
                visibleFields = config.showContactFields,
                focus = filled.focus,
            )
        }
    }

    fun update(change: (ContactDraft) -> ContactDraft) {
        val draft = change(state.draft)
        state = state.copy(draft = draft)
        saved[DRAFT] = draft
    }

    fun focusOn(key: Long?) {
        state = state.copy(focus = key)
    }

    fun fieldsChanged() {
        state = state.copy(visibleFields = getApplication<Application>().baseConfig.showContactFields)
    }

    suspend fun groups(): List<Group> = repo.loadGroups().sortedBy { it.title.lowercase() }

    suspend fun createGroup(title: String, account: ContactAccount): Group? = repo.createGroup(title, account)

    /** The places this contact can go, with its present one among them whatever that is. */
    suspend fun accounts(): List<ContactAccount> = withContext(Dispatchers.IO) {
        (targets.available() + listOfNotNull(original?.draft?.account) + ContactAccount.PRIVATE).distinct()
    }

    suspend fun save(): SaveResult {
        val from = original ?: return SaveResult.Empty
        val draft = state.draft
        if (from.isNew && draft.isEmpty) return SaveResult.Empty
        state = state.copy(saving = true)
        val contact = state.contact
        val result = try {
            val copies = if (contact == null) emptyList() else repo.copiesOf(contact).drop(1)
            SaveResult.Saved(editor.save(from, draft, copies))
        } catch (e: CannotHoldException) {
            SaveResult.CannotHold
        } catch (e: Exception) {
            SaveResult.Failed(e)
        }
        // After a save the screen closes, so it stays as it is and a second tap does nothing.
        if (result !is SaveResult.Saved) state = state.copy(saving = false)
        return result
    }

    /** The entries that deleting this contact takes along. */
    suspend fun copies(): List<Contact> = state.contact?.let { repo.copiesOf(it) }.orEmpty()

    suspend fun delete(copies: List<Contact>): Boolean = repo.delete(copies)

    private companion object {
        const val DRAFT = "draft"
    }
}
