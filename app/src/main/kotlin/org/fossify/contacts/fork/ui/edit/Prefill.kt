package org.fossify.contacts.fork.ui.edit

import android.content.ContentValues
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.BaseTypes
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import org.fossify.commons.helpers.KEY_PHONE
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.DraftAddress
import org.fossify.contacts.fork.data.DraftLine
import org.fossify.contacts.helpers.ADD_NEW_CONTACT_NUMBER
import org.fossify.contacts.helpers.KEY_EMAIL
import org.fossify.contacts.helpers.KEY_NAME

/** A draft with another app's details in it, and the line that should get the keyboard. */
data class Prefilled(val draft: ContactDraft, val focus: Long? = null)

private var lastKey = 0L

/** A key for a line that has no stored row yet. Counting down keeps it apart from row ids. */
internal fun newKey() = --lastKey - System.currentTimeMillis()

/** Adds what a dialer, mail app or scanner sent along with "new contact" or "add to contact". */
@Suppress("DEPRECATION")
fun prefill(intent: Intent, isNew: Boolean): (ContactDraft) -> Prefilled = start@{ draft ->
    val extras = intent.extras
    val wanted = isNew && intent.action == Intent.ACTION_INSERT || intent.action == ADD_NEW_CONTACT_NUMBER
    if (extras == null || !wanted) return@start Prefilled(draft)

    var result = draft
    var focus: Long? = null
    fun addPhone(number: String, type: Int = Phone.TYPE_MOBILE, label: String = "") {
        val line = DraftLine(newKey(), null, number, type, label)
        result = result.copy(phones = result.phones + line)
        if (intent.action == ADD_NEW_CONTACT_NUMBER) focus = line.key
    }

    fun addEmail(address: String, type: Int = Email.TYPE_HOME, label: String = "") {
        val line = DraftLine(newKey(), null, address, type, label)
        result = result.copy(emails = result.emails + line)
        if (intent.action == ADD_NEW_CONTACT_NUMBER) focus = line.key
    }

    intent.getStringExtra(KEY_PHONE)?.let { addPhone(it) }
    intent.getStringExtra(KEY_EMAIL)?.let { addEmail(it) }
    extras.get(KEY_NAME)?.let { result = result.copy(firstName = it.toString()) }

    val rows = runCatching { extras.getParcelableArrayList<ContentValues>("data") }.getOrNull().orEmpty().filterIsInstance<ContentValues>()
    rows.forEach { row ->
        fun text(column: String) = row.getAsString(column).orEmpty()
        val value = text(Data.DATA1)
        // A label can't be told from a type that came without one, so a bare custom type becomes the usual one.
        val label = text(Data.DATA3)
        fun type(usual: Int) = row.getAsInteger(Data.DATA2)?.takeIf { it != BaseTypes.TYPE_CUSTOM || label.isNotBlank() } ?: usual
        when (row.getAsString(Data.MIMETYPE)) {
            Phone.CONTENT_ITEM_TYPE, null -> if (value.isNotBlank() && result.phones.none { it.value == value }) addPhone(value, type(Phone.TYPE_MOBILE), label)
            Email.CONTENT_ITEM_TYPE -> if (value.isNotBlank()) addEmail(value, type(Email.TYPE_HOME), label)
            StructuredPostal.CONTENT_ITEM_TYPE -> {
                val address = DraftAddress(
                    newKey(), null, value, type(StructuredPostal.TYPE_HOME), label,
                    street = text(StructuredPostal.STREET), neighborhood = text(StructuredPostal.NEIGHBORHOOD), city = text(StructuredPostal.CITY),
                    postcode = text(StructuredPostal.POSTCODE), pobox = text(StructuredPostal.POBOX), region = text(StructuredPostal.REGION),
                    country = text(StructuredPostal.COUNTRY),
                )
                val filled = address.copy(byParts = address.parts.any { it.isNotBlank() })
                if (!filled.isBlank) result = result.copy(addresses = result.addresses + filled)
            }
            Organization.CONTENT_ITEM_TYPE -> result = result.copy(company = value, jobTitle = text(Organization.TITLE))
            Event.CONTENT_ITEM_TYPE ->
                if (value.isNotBlank()) result = result.copy(dates = result.dates + DraftLine(newKey(), null, value, type(Event.TYPE_BIRTHDAY), label))
            Website.CONTENT_ITEM_TYPE ->
                if (value.isNotBlank()) result = result.copy(websites = result.websites + DraftLine(newKey(), null, value, Website.TYPE_HOMEPAGE))
            Note.CONTENT_ITEM_TYPE -> if (value.isNotBlank()) result = result.copy(notes = value)
        }
    }
    Prefilled(result, focus)
}
