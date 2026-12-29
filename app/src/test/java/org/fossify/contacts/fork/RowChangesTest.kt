package org.fossify.contacts.fork

import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Data
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.DraftAddress
import org.fossify.contacts.fork.data.DraftLine
import org.fossify.contacts.fork.data.RowChange
import org.fossify.contacts.fork.data.RowChanges
import org.fossify.contacts.fork.data.StoredRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RowChangesTest {
    private val rows = listOf(
        StoredRow(1, StructuredName.CONTENT_ITEM_TYPE, mapOf(StructuredName.GIVEN_NAME to "Anna")),
        StoredRow(2, Phone.CONTENT_ITEM_TYPE, mapOf(Phone.NUMBER to "+31 6 1234 5678")),
        StoredRow(3, Phone.CONTENT_ITEM_TYPE, mapOf(Phone.NUMBER to "020 555 0101")),
        StoredRow(4, StructuredPostal.CONTENT_ITEM_TYPE, mapOf(StructuredPostal.STREET to "Prinsengracht 263")),
        StoredRow(5, Organization.CONTENT_ITEM_TYPE, mapOf(Organization.COMPANY to "Acme", Organization.DEPARTMENT to "Design")),
        StoredRow(6, "vnd.android.cursor.item/vnd.example.unknown", mapOf(Data.DATA1 to "secret")),
    )
    private val draft = ContactDraft(
        firstName = "Anna",
        phones = listOf(DraftLine(2, 2, "+31 6 1234 5678", 2, primary = true), DraftLine(3, 3, "020 555 0101", 0, "Boat")),
        addresses = listOf(DraftAddress(4, 4, "Prinsengracht 263\n1016 GV Amsterdam", 1, street = "Prinsengracht 263", postcode = "1016 GV", city = "Amsterdam")),
        company = "Acme",
        groups = listOf(Group(7, "Family")),
    )

    private fun changes(new: ContactDraft) = RowChanges.between(draft, new, rows)

    @Test fun `nothing edited means nothing written`() {
        assertEquals(emptyList<RowChange>(), changes(draft))
        assertFalse(draft.differsFrom(draft))
    }

    @Test fun `an empty new line is not a change`() {
        val new = draft.copy(phones = draft.phones + DraftLine(99, null, " ", 2))
        assertFalse(new.differsFrom(draft))
        assertEquals(emptyList<RowChange>(), changes(new))
    }

    @Test fun `changing a number writes that number and nothing else`() {
        val new = draft.copy(phones = listOf(draft.phones[0].copy(value = "+31 6 8765 4321 "), draft.phones[1]))
        assertTrue(new.differsFrom(draft))
        assertEquals(listOf(RowChange.Update(2, mapOf(Phone.NUMBER to "+31 6 8765 4321"))), changes(new))
    }

    @Test fun `a label goes with its type, and a removed line goes alone`() {
        val new = draft.copy(phones = listOf(draft.phones[1].copy(label = "Yacht")))
        assertEquals(
            listOf(RowChange.Delete(2), RowChange.Update(3, mapOf(Phone.TYPE to 0, Phone.LABEL to "Yacht"))),
            changes(new),
        )
    }

    @Test fun `editing a part of an address leaves the other parts out of it`() {
        val new = draft.copy(addresses = listOf(draft.addresses[0].copy(city = "Haarlem")))
        assertEquals(listOf(RowChange.Update(4, mapOf(StructuredPostal.CITY to "Haarlem"))), changes(new))
    }

    @Test fun `a company that goes leaves the department`() {
        assertEquals(listOf(RowChange.Update(5, mapOf(Organization.COMPANY to null))), changes(draft.copy(company = "")))
    }

    @Test fun `groups are added by row and removed by person`() {
        val new = draft.copy(groups = listOf(Group(8, "Climbing")))
        assertEquals(1, changes(new).size)
        assertEquals(listOf(7L), RowChanges.removedGroups(draft, new))
    }
}
