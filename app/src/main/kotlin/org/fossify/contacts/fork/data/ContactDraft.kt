package org.fossify.contacts.fork.data

import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.models.contacts.Group
import java.io.Serializable

/**
 * An account as the address book names it. Both parts empty is the phone's own storage, which
 * every app can read. [PRIVATE] is Fossify's storage inside this app.
 */
data class ContactAccount(val name: String, val type: String) : Serializable {
    val isPhone get() = name.isEmpty() && type.isEmpty()
    val isPrivate get() = type == SMT_PRIVATE

    companion object {
        val PHONE = ContactAccount("", "")
        val PRIVATE = ContactAccount(SMT_PRIVATE, SMT_PRIVATE)
    }
}

/**
 * One line of a contact that can occur more than once: a number, an email, a chat name, a date or
 * a website. [rowId] is the stored row it came from, null for a line that is new on the screen.
 * For a chat name [type] is the protocol.
 */
data class DraftLine(
    val key: Long,
    val rowId: Long?,
    val value: String,
    val type: Int,
    val label: String = "",
    val primary: Boolean = false,
) : Serializable

/** An address. [byParts] says whether the screen edits the parts or the address as one text. */
data class DraftAddress(
    val key: Long,
    val rowId: Long?,
    val formatted: String,
    val type: Int,
    val label: String = "",
    val street: String = "",
    val neighborhood: String = "",
    val city: String = "",
    val postcode: String = "",
    val pobox: String = "",
    val region: String = "",
    val country: String = "",
    val byParts: Boolean = true,
) : Serializable {
    val parts get() = listOf(street, neighborhood, city, postcode, pobox, region, country)
    val isBlank get() = if (byParts) parts.all { it.isBlank() } else formatted.isBlank()

    /** True when the address is more than one text, so editing it as one text would lose something. */
    val hasPartsBeyondStreet get() = parts.drop(1).any { it.isNotBlank() }
}

sealed interface DraftPhoto : Serializable {
    data object Unchanged : DraftPhoto
    data object Removed : DraftPhoto
    data class Picked(val uri: String) : DraftPhoto
}

/** Everything the edit screen can change. What is not in here is never written. */
data class ContactDraft(
    val prefix: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val surname: String = "",
    val suffix: String = "",
    val nickname: String = "",
    val phones: List<DraftLine> = emptyList(),
    val emails: List<DraftLine> = emptyList(),
    val addresses: List<DraftAddress> = emptyList(),
    val chats: List<DraftLine> = emptyList(),
    val dates: List<DraftLine> = emptyList(),
    val websites: List<DraftLine> = emptyList(),
    val company: String = "",
    val jobTitle: String = "",
    val notes: String = "",
    val groups: List<Group> = emptyList(),
    val starred: Boolean = false,
    val ringtone: String? = null,
    val photo: DraftPhoto = DraftPhoto.Unchanged,
    val account: ContactAccount = ContactAccount.PHONE,
) : Serializable {
    val name get() = listOf(prefix, firstName, middleName, surname, suffix).filter { it.isNotBlank() }.joinToString(" ") { it.trim() }

    private val texts get() = listOf(prefix, firstName, middleName, surname, suffix, nickname, company, jobTitle, notes)
    private val lines get() = phones + emails + chats + dates + websites

    /** Nothing in it that is worth a contact of its own. */
    val isEmpty
        get() = texts.all { it.isBlank() } && lines.all { it.value.isBlank() } && addresses.all { it.isBlank } && photo !is DraftPhoto.Picked

    /** The draft without what only the screen knows: keys, and new lines nobody typed in. */
    private fun comparable(): ContactDraft {
        fun List<DraftLine>.clean() = filterNot { it.rowId == null && it.value.isBlank() }.map { it.copy(key = 0) }
        return copy(
            phones = phones.clean(),
            emails = emails.clean(),
            chats = chats.clean(),
            dates = dates.clean(),
            websites = websites.clean(),
            addresses = addresses.filterNot { it.rowId == null && it.isBlank }.map { it.copy(key = 0) },
            groups = groups.map { Group(it.id, "") }.sortedBy { it.id },
        )
    }

    fun differsFrom(other: ContactDraft) = comparable() != other.comparable()
}
