package org.fossify.contacts.fork.data

import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.models.contacts.Contact
import java.util.Locale

/**
 * Someone in the list: one row on the screen, but often several entries in the address book, one
 * per account. [copies] are the entries this row stands for, the shown one first. Entries in an
 * account the filter hides are never among them, so nothing done to a person can reach those.
 */
data class Person(val copies: List<Contact>) {
    val main get() = copies.first()
    val starred get() = copies.any { it.starred == 1 }

    /** The details of all copies in one contact, without repeats. */
    val merged by lazy(LazyThreadSafetyMode.PUBLICATION) { People.merge(main, copies.drop(1)) }
}

object People {

    /** Entries the account filter leaves visible. [hidden] holds "name:type", as Fossify's filter stores it. */
    fun visible(contacts: List<Contact>, accountOf: (Contact) -> ContactAccount, hidden: Set<String>): List<Contact> =
        contacts.filter { identifier(accountOf(it)) !in hidden }

    fun identifier(account: ContactAccount) = if (account.isPrivate) SMT_PRIVATE else "${account.name}:${account.type}"

    /**
     * Groups entries with the same name into one person when [mergeDuplicates] is on. Entries
     * without any name stay apart: there is nothing that says they are the same person.
     */
    fun group(contacts: List<Contact>, mergeDuplicates: Boolean): List<Person> {
        if (!mergeDuplicates) return contacts.map { Person(listOf(it)) }
        return contacts.groupBy { nameKey(it) ?: it.id }.values.map { copies ->
            // The fullest entry stands for the person, as upstream does. Ties keep the order of the list.
            Person(copies.sortedByDescending { it.getStringToCompare().length })
        }
    }

    fun copiesOf(contact: Contact, contacts: List<Contact>, mergeDuplicates: Boolean): List<Contact> {
        val key = nameKey(contact)
        if (!mergeDuplicates || key == null) return listOf(contact)
        return listOf(contact) + contacts.filter { it.id != contact.id && nameKey(it) == key }
    }

    private fun nameKey(contact: Contact): String? =
        contact.getNameToDisplay().lowercase(Locale.getDefault()).takeIf { it.isNotBlank() }

    /** One contact with the details of its copies folded in, without repeats. */
    fun merge(base: Contact, others: List<Contact>): Contact {
        if (others.isEmpty()) return base
        val all = listOf(base) + others
        return base.copy(
            phoneNumbers = ArrayList(all.flatMap { it.phoneNumbers }.distinctBy { ContactSearch.digitsOf(it.normalizedNumber.ifEmpty { it.value }).takeLast(9).ifEmpty { it.value } }),
            emails = ArrayList(all.flatMap { it.emails }.distinctBy { it.value.trim().lowercase() }),
            addresses = ArrayList(all.flatMap { it.addresses }.distinctBy { it.value.trim().lowercase() }),
            events = ArrayList(all.flatMap { it.events }.distinctBy { it.type to it.value }),
            websites = ArrayList(all.flatMap { it.websites }.distinctBy { it.trim().lowercase() }),
            IMs = ArrayList(all.flatMap { it.IMs }.distinctBy { it.value.trim().lowercase() }),
            groups = ArrayList(all.flatMap { it.groups }.distinctBy { it.id }),
            photoUri = all.firstOrNull { it.photoUri.isNotEmpty() }?.photoUri ?: "",
            thumbnailUri = all.firstOrNull { it.thumbnailUri.isNotEmpty() }?.thumbnailUri ?: "",
            photo = all.firstNotNullOfOrNull { it.photo },
            notes = all.map { it.notes }.filter { it.isNotBlank() }.distinct().joinToString("\n\n"),
            nickname = base.nickname.ifEmpty { others.firstOrNull { it.nickname.isNotEmpty() }?.nickname ?: "" },
            organization = if (base.organization.isNotEmpty()) {
                base.organization
            } else {
                others.firstOrNull { it.organization.isNotEmpty() }?.organization ?: base.organization
            },
            starred = if (all.any { it.starred == 1 }) 1 else 0,
        )
    }
}
