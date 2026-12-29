package org.fossify.contacts.fork.ui.common

import android.accounts.AccountManager
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.fossify.commons.extensions.formatPhoneNumber
import org.fossify.commons.extensions.getPhoneNumberTypeText
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.launchSendSMSIntent
import org.fossify.commons.extensions.sendEmailIntent
import org.fossify.commons.extensions.sendSMSToContacts
import org.fossify.commons.extensions.toast
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.extensions.config
import org.fossify.contacts.extensions.startCallIntent
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.commons.R as C

/** A number the way the settings ask to show it. What gets dialed is always the stored one. */
fun Context.shownNumber(number: String): String = if (config.formatPhoneNumbers) number.formatPhoneNumber() else number

/** Calls someone: their default or only number, or the one they pick. */
fun SimpleActivity.callFrom(sheets: Sheets, contact: Contact) {
    val number = numberOf(contact)
    if (number != null) {
        callNumber(sheets, contact.getNameToDisplay(), number)
    } else {
        // Picking a number is a choice already, so it isn't asked about once more.
        pickNumber(sheets, contact) { startCallIntent(it) }
    }
}

/** Calls one number, after a question when the settings ask for one. */
fun SimpleActivity.callNumber(sheets: Sheets, name: String, number: String) {
    hideKeyboard()
    if (!config.showCallConfirmation) {
        startCallIntent(number)
        return
    }
    sheets.show { sheet ->
        SheetTitle(stringResource(R.string.fork_call_question, name.ifBlank { shownNumber(number) }))
        if (name.isNotBlank()) {
            Text(shownNumber(number), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp, bottom = 24.dp))
        }
        Button(
            onClick = { sheet.close { startCallIntent(number) } },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(stringResource(C.string.call))
        }
    }
}

fun SimpleActivity.textFrom(sheets: Sheets, contact: Contact) {
    hideKeyboard()
    val number = numberOf(contact)
    if (number != null) launchSendSMSIntent(number) else pickNumber(sheets, contact) { launchSendSMSIntent(it) }
}

fun SimpleActivity.emailFrom(sheets: Sheets, contact: Contact) {
    hideKeyboard()
    when (contact.emails.size) {
        0 -> toast(R.string.no_contacts_with_emails)
        1 -> sendEmailIntent(contact.emails.first().value)
        else -> sheets.choose(
            title = contact.getNameToDisplay(),
            choices = contact.emails.map { email -> SheetChoice(email.value) { sendEmailIntent(email.value) } },
        )
    }
}

/** One text to everyone with a number. */
fun SimpleActivity.textAll(contacts: List<Contact>) {
    val people = contacts.filter { it.phoneNumbers.isNotEmpty() }
    if (people.isEmpty()) toast(C.string.no_phone_number_found) else sendSMSToContacts(ArrayList(people))
}

/** One email to everyone with an address. */
fun SimpleActivity.emailAll(contacts: List<Contact>) {
    val addresses = contacts.mapNotNull { it.emails.firstOrNull()?.value }.distinct()
    // Upstream shares to the addresses, which also offers apps that only take files.
    if (addresses.isEmpty()) toast(R.string.no_contacts_with_emails) else sendEmailIntent(addresses.joinToString(","))
}

private fun numberOf(contact: Contact) = (contact.phoneNumbers.firstOrNull { it.isPrimary } ?: contact.phoneNumbers.singleOrNull())?.value

private fun SimpleActivity.pickNumber(sheets: Sheets, contact: Contact, onPick: (String) -> Unit) {
    hideKeyboard()
    if (contact.phoneNumbers.isEmpty()) {
        toast(C.string.no_phone_number_found)
        return
    }
    sheets.choose(
        title = contact.getNameToDisplay(),
        choices = contact.phoneNumbers.map { number ->
            SheetChoice(shownNumber(number.value), getPhoneNumberTypeText(number.type, number.label)) { onPick(number.value) }
        },
    )
}

/** The name of a place contacts are kept in. */
fun Context.accountTitle(account: ContactAccount): String = when {
    account.isPrivate -> getString(R.string.fork_private_storage)
    account.isPhone -> getString(R.string.phone_storage)
    else -> account.name
}

/** What kind of place it is: who can read it, or the app that syncs it. */
fun Context.accountKind(account: ContactAccount): String? = when {
    account.isPrivate -> getString(R.string.fork_private_storage_body)
    account.isPhone -> getString(R.string.fork_phone_storage_body)
    else -> runCatching {
        val type = AccountManager.get(this).authenticatorTypes.first { it.type == account.type }
        packageManager.getText(type.packageName, type.labelId, null)?.toString()
    }.getOrNull()
}
