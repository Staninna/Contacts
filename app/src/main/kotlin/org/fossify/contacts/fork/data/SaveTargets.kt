package org.fossify.contacts.fork.data

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentResolver
import android.content.Context
import android.content.SyncAdapterType
import android.provider.ContactsContract
import kotlinx.coroutines.runBlocking
import org.fossify.commons.extensions.getSharedPrefs
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.SIGNAL_PACKAGE
import org.fossify.commons.helpers.SMT_PRIVATE
import org.fossify.commons.helpers.TELEGRAM_PACKAGE
import org.fossify.commons.helpers.THREEMA_PACKAGE
import org.fossify.commons.helpers.WHATSAPP_PACKAGE
import org.fossify.commons.models.contacts.Contact

/**
 * Where new and imported contacts go. The choice is the phone's own storage, which every app can
 * read, or an account that really syncs contacts to somewhere. Messengers and read-only accounts
 * also own contacts, but whatever is saved there never leaves the phone and can vanish with them.
 */
class SaveTargets(private val context: Context) {
    private val prefs get() = context.getSharedPrefs()

    fun available(): List<ContactAccount> = listOf(ContactAccount.PHONE) + syncing()

    /** The chosen place, or phone storage when nothing was chosen or the account is gone. */
    fun default(): ContactAccount {
        val chosen = parse(prefs.getString(KEY, null) ?: return ContactAccount.PHONE)
        return if (chosen in available()) chosen else ContactAccount.PHONE
    }

    fun setDefault(account: ContactAccount) = prefs.edit().putString(KEY, People.identifier(account)).apply()

    private fun syncing(): List<ContactAccount> {
        val accounts = runCatching { AccountManager.get(context).accounts.toList() }.getOrDefault(emptyList())
        return syncing(accounts, ContentResolver.getSyncAdapterTypes()?.toList().orEmpty()) {
            ContentResolver.getIsSyncable(it, ContactsContract.AUTHORITY) > 0
        }
    }

    companion object {
        const val KEY = "fork_save_new_contacts_in"
        private val messengers = setOf(SIGNAL_PACKAGE, TELEGRAM_PACKAGE, WHATSAPP_PACKAGE, THREEMA_PACKAGE)

        fun syncing(accounts: List<Account>, adapters: List<SyncAdapterType>, isSyncable: (Account) -> Boolean): List<ContactAccount> {
            val types = adapters.filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }.map { it.accountType }.toSet() - messengers
            return accounts.filter { it.type in types && isSyncable(it) }.map { ContactAccount(it.name, it.type) }
        }

        /** Reads "name:type". Names can hold a colon, account types cannot. */
        fun parse(identifier: String): ContactAccount =
            if (identifier == SMT_PRIVATE) ContactAccount.PRIVATE else ContactAccount(identifier.substringBeforeLast(':', ""), identifier.substringAfterLast(':', ""))
    }
}

/** Puts one contact of an imported file into the place its [Contact.source] names, as "name:type". */
object ForkImport {
    fun insert(context: Context, contact: Contact): Boolean = try {
        val editor = ContactEditor(context)
        val account = SaveTargets.parse(contact.source)
        runBlocking { editor.save(editor.blank(account), draftOf(contact, account)) }
        true
    } catch (e: Exception) {
        context.showErrorToast(e)
        false
    }

    fun draftOf(contact: Contact, account: ContactAccount) = ContactDraft(
        prefix = contact.prefix,
        firstName = contact.firstName,
        middleName = contact.middleName,
        surname = contact.surname,
        suffix = contact.suffix,
        nickname = contact.nickname,
        phones = contact.phoneNumbers.mapIndexed { i, n -> DraftLine(i.toLong(), null, n.value, n.type, n.label, n.isPrimary) },
        emails = contact.emails.mapIndexed { i, e -> DraftLine(i.toLong(), null, e.value, e.type, e.label) },
        addresses = contact.addresses.mapIndexed { i, a ->
            val address = DraftAddress(
                i.toLong(), null, a.value, a.type, a.label, a.street, a.neighborhood, a.city, a.postcode, a.pobox, a.region, a.country,
            )
            address.copy(byParts = address.parts.any { it.isNotBlank() })
        },
        chats = contact.IMs.mapIndexed { i, m -> DraftLine(i.toLong(), null, m.value, m.type, m.label) },
        dates = contact.events.mapIndexed { i, e -> DraftLine(i.toLong(), null, e.value, e.type) },
        websites = contact.websites.mapIndexed { i, w -> DraftLine(i.toLong(), null, w, ContactsContract.CommonDataKinds.Website.TYPE_HOMEPAGE) },
        company = contact.organization.company,
        jobTitle = contact.organization.jobPosition,
        notes = contact.notes,
        groups = contact.groups,
        starred = contact.starred == 1,
        ringtone = contact.ringtone,
        photo = if (contact.photoUri.isEmpty()) DraftPhoto.Unchanged else DraftPhoto.Picked(contact.photoUri),
        account = account,
    )
}
