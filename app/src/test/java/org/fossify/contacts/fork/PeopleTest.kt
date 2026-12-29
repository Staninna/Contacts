package org.fossify.contacts.fork

import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.ui.home.HomeState
import org.fossify.contacts.fork.ui.home.SearchResult
import org.fossify.contacts.fork.ui.home.toItem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PeopleTest {
    private fun contact(id: Int, first: String, last: String = "", phone: String? = null, starred: Int = 0, source: String = "") = Contact(
        id = id,
        contactId = id,
        firstName = first,
        surname = last,
        phoneNumbers = if (phone == null) arrayListOf() else arrayListOf(PhoneNumber(phone, 2, "", phone)),
        starred = starred,
        source = source,
    )

    private val phone = ContactAccount.PHONE
    private val nextcloud = ContactAccount("anna@example.org", "bitfire.at.davdroid.address_book")
    private val sameNameOtherType = ContactAccount("anna@example.org", "com.example.messenger")

    @Test fun `select all during a search takes only the people it found`() {
        val people = listOf(contact(1, "Anna"), contact(2, "Ben"), contact(3, "Hanna")).map { it.toItem(false) }
        val home = HomeState(contacts = people)
        assertEquals(setOf(1, 2, 3), home.withAllSelected().selected)

        val searching = home.copy(query = "an", results = listOf(people[0], people[2]).map { SearchResult(it, null) })
        assertEquals(setOf(1, 3), searching.withAllSelected().selected)
        assertEquals(listOf(1, 3), searching.withAllSelected().selectedItems.map { it.id })
    }

    @Test fun `a person carries every copy that is shown as them`() {
        val contacts = listOf(
            contact(1, "Anna", "Smith", phone = "+31612345678"),
            contact(2, "Ben"),
            contact(3, "anna", "smith", phone = "0612345678", starred = 1),
        )
        val people = People.group(contacts, mergeDuplicates = true)
        assertEquals(2, people.size)
        val anna = people.first().toItem(RuntimeEnvironment.getApplication())
        assertEquals(setOf(1, 3), anna.copies.map { it.id }.toSet())
        assertEquals("one number, written two ways", 1, anna.contact.phoneNumbers.size)
        assertEquals(true, anna.starred)
    }

    @Test fun `without merging every entry is its own person`() {
        val people = People.group(listOf(contact(1, "Anna"), contact(2, "Anna")), mergeDuplicates = false)
        assertEquals(listOf(listOf(1), listOf(2)), people.map { p -> p.copies.map { it.id } })
    }

    @Test fun `entries without a name are never taken for the same person`() {
        val people = People.group(listOf(contact(1, ""), contact(2, "")), mergeDuplicates = true)
        assertEquals(2, people.size)
        assertEquals(listOf(1), People.copiesOf(contact(1, ""), listOf(contact(1, ""), contact(2, "")), true).map { it.id })
    }

    @Test fun `a copy in a hidden account is not part of the person`() {
        val accounts = mapOf(1 to phone, 2 to nextcloud, 3 to sameNameOtherType)
        val contacts = listOf(contact(1, "Anna"), contact(2, "Anna"), contact(3, "Anna"))
        val hidden = setOf(People.identifier(sameNameOtherType))

        val visible = People.visible(contacts, { accounts.getValue(it.id) }, hidden)
        assertEquals("the account with the same name but another type stays", listOf(1, 2), visible.map { it.id })
        assertEquals(listOf(1, 2), People.copiesOf(contacts[0], visible, mergeDuplicates = true).map { it.id })
    }

    @Test fun `hiding phone storage or private storage works by the stored filter keys`() {
        assertEquals(":", People.identifier(ContactAccount.PHONE))
        assertEquals("smt_private", People.identifier(ContactAccount.PRIVATE))
    }
}
