package org.fossify.contacts.fork.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.addContactsToGroup
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.contactsDB
import org.fossify.commons.extensions.groupsDB
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.removeContactsFromGroup
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.LocalContactsHelper
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Group
import kotlin.coroutines.resume

/** A place that holds contacts, the name people know it by, and how many are in it. */
data class SourceCount(val account: ContactAccount, val title: String, val count: Int)

/**
 * The fork's way into the address book. It reads through Fossify's own [ContactsHelper], so
 * sorting and private contacts behave as in upstream. The account filter and the merging of
 * duplicates are done here: upstream filters by account name only, and once it has merged, it no
 * longer knows which entries one row stands for.
 */
class ForkContactsRepository(private val context: Context) {

    fun hasReadPermission() = context.hasPermission(PERMISSION_READ_CONTACTS)

    /** Everyone the filter shows, in the chosen order. */
    suspend fun loadPeople(): List<Person> {
        val contacts = visibleContacts()
        return withContext(Dispatchers.Default) { People.group(contacts, context.baseConfig.mergeDuplicateContacts) }
    }

    /** [contact] followed by the other visible entries that are shown as the same person. */
    suspend fun copiesOf(contact: Contact): List<Contact> {
        if (!context.baseConfig.mergeDuplicateContacts) return listOf(contact)
        return People.copiesOf(contact, visibleContacts(onlyWithNumbers = false), mergeDuplicates = true)
    }

    private suspend fun visibleContacts(onlyWithNumbers: Boolean = context.baseConfig.showOnlyContactsWithNumbers): List<Contact> =
        contactsOutside(context.baseConfig.ignoredContactSources, onlyWithNumbers)

    private suspend fun contactsOutside(hidden: Set<String>, onlyWithNumbers: Boolean): List<Contact> {
        val contacts = suspendCancellableCoroutine { cont ->
            ContactsHelper(context).getContacts(getAll = true, showOnlyContactsWithNumbers = onlyWithNumbers) {
                if (cont.isActive) cont.resume(it)
            }
        }
        return withContext(Dispatchers.IO) {
            // Upstream hands a person's groups to one entry only.
            val groups = contacts.filter { it.groups.isNotEmpty() }.associate { it.contactId to it.groups }
            contacts.forEach { c -> if (!c.isPrivate() && c.groups.isEmpty()) groups[c.contactId]?.let { c.groups = it } }
            val accounts = accounts()
            People.visible(contacts, { accountOf(it, accounts) }, hidden)
        }
    }

    private fun accountOf(contact: Contact, accounts: Map<Int, ContactAccount>) =
        if (contact.isPrivate()) ContactAccount.PRIVATE else accounts[contact.id] ?: ContactAccount(contact.source, "")

    /** The account of every entry, by its id. */
    fun accounts(): Map<Int, ContactAccount> = buildMap {
        if (!hasReadPermission()) return@buildMap
        val projection = arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE)
        context.contentResolver.query(RawContacts.CONTENT_URI, projection, "${RawContacts.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) put(it.getInt(0), ContactAccount(it.getString(1).orEmpty(), it.getString(2).orEmpty()))
        }
    }

    /** Every entry outside the accounts in [hidden], for an export. Duplicates stay apart, as each is its own entry. */
    suspend fun loadForExport(hidden: Set<String>): ArrayList<Contact> = ArrayList(contactsOutside(hidden, onlyWithNumbers = false))

    /** The groups people can see, without those that wait for a sync to be deleted for good. */
    suspend fun loadGroups(): List<Group> = withContext(Dispatchers.IO) {
        val live = groupAccounts().keys
        ContactsHelper(context).getStoredGroupsSync().filter { it.isPrivateSecretGroup() || it.id in live }
    }

    /** The account of every group in the phone's address book, by its id. */
    private fun groupAccounts(): Map<Long, ContactAccount> = buildMap {
        if (!hasReadPermission()) return@buildMap
        val projection = arrayOf(Groups._ID, Groups.ACCOUNT_NAME, Groups.ACCOUNT_TYPE)
        context.contentResolver.query(Groups.CONTENT_URI, projection, "${Groups.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) put(it.getLong(0), ContactAccount(it.getString(1).orEmpty(), it.getString(2).orEmpty()))
        }
    }

    suspend fun createGroup(title: String, account: ContactAccount): Group? = withContext(Dispatchers.IO) {
        if (account.isPhone) {
            // An empty name would be an account of its own, so phone storage is written as no account at all.
            val values = ContentValues().apply {
                put(Groups.TITLE, title)
                put(Groups.GROUP_VISIBLE, 1)
            }
            runCatching { context.contentResolver.insert(Groups.CONTENT_URI, values) }.getOrNull()?.let { Group(ContentUris.parseId(it), title) }
        } else {
            ContactsHelper(context).createNewGroup(title, account.name, account.type)
        }
    }

    suspend fun renameGroup(group: Group, title: String) = withContext(Dispatchers.IO) {
        val renamed = group.copy(title = title, contactsCount = 0)
        if (group.isPrivateSecretGroup()) context.groupsDB.insertOrUpdate(renamed) else ContactsHelper(context).renameGroup(renamed)
    }

    /** Deletes the group. The people in it stay. */
    suspend fun deleteGroup(group: Group): Boolean = withContext(Dispatchers.IO) {
        val id = group.id ?: return@withContext false
        if (group.isPrivateSecretGroup()) {
            context.groupsDB.deleteGroupId(id)
            return@withContext true
        }
        // Deleting as if we were the sync would let an account's next sync bring the group back.
        val nothingSyncsIt = groupAccounts()[id]?.isPhone != false
        val uri = ContentUris.withAppendedId(Groups.CONTENT_URI, id).buildUpon()
        if (nothingSyncsIt) uri.appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
        runCatching { context.contentResolver.delete(uri.build(), null, null) }.isSuccess
    }

    /**
     * Puts people in a group. A group belongs to an account, so of someone with several entries the
     * one in that account goes in, or else the main one.
     */
    suspend fun addToGroup(people: List<List<Contact>>, group: Group) = withContext(Dispatchers.IO) {
        val id = group.id ?: return@withContext
        val account = if (group.isPrivateSecretGroup()) ContactAccount.PRIVATE else groupAccounts()[id]
        val accounts = accounts()
        val chosen = people
            .filterNot { copies -> copies.any { c -> c.groups.any { it.id == id } } }
            .mapNotNull { copies -> copies.firstOrNull { accountOf(it, accounts) == account } ?: copies.firstOrNull() }
        if (chosen.isNotEmpty()) context.addContactsToGroup(ArrayList(chosen), id)
    }

    suspend fun removeFromGroup(contacts: List<Contact>, group: Group) = withContext(Dispatchers.IO) {
        val id = group.id ?: return@withContext
        if (contacts.isNotEmpty()) context.removeContactsFromGroup(ArrayList(contacts), id)
    }

    /** The places contacts are in on this phone, with how many each holds. */
    suspend fun sources(): List<SourceCount> = withContext(Dispatchers.IO) {
        val sources = suspendCancellableCoroutine { cont ->
            ContactsHelper(context).getContactSources { if (cont.isActive) cont.resume(it.toList()) }
        }
        val counts = accounts().values.groupingBy { People.identifier(it) }.eachCount()
        val private = LocalContactsHelper(context).getAllContacts().size
        sources.map { source ->
            val account = ContactAccount(source.name, source.type)
            SourceCount(account, source.publicName, if (account.isPrivate) private else counts[People.identifier(account)] ?: 0)
        }
    }

    suspend fun loadContact(id: Int, isPrivate: Boolean): Contact? = withContext(Dispatchers.IO) {
        ContactsHelper(context).getContactWithId(id, isPrivate)
    }

    suspend fun setFavorite(contacts: List<Contact>, favorite: Boolean) = withContext(Dispatchers.IO) {
        val value = if (favorite) 1 else 0
        contacts.filter { it.isPrivate() }.forEach { context.contactsDB.updateStarred(value, it.id) }
        val people = contacts.filterNot { it.isPrivate() }.map { it.contactId.toLong() }.distinct()
        batch(people) { id ->
            ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Contacts.CONTENT_URI, id))
                .withValue(Contacts.STARRED, value)
                .build()
        }
    }

    /** What rings when one of these people calls. Empty is silence. */
    suspend fun setRingtone(contacts: List<Contact>, ringtone: String) = withContext(Dispatchers.IO) {
        val (private, stored) = contacts.partition { it.isPrivate() }
        private.forEach { LocalContactsHelper(context).updateRingtone(it.id, ringtone) }
        stored.map { it.contactId.toString() }.distinct().forEach { ContactsHelper(context).updateRingtone(it, ringtone) }
    }

    /** Deletes exactly these entries. Other entries of the same person stay. */
    suspend fun delete(contacts: List<Contact>): Boolean = withContext(Dispatchers.IO) {
        contacts.filter { it.isPrivate() }.map { it.id.toLong() }.chunked(BATCH).forEach { context.contactsDB.deleteContactIds(it) }
        batch(contacts.filterNot { it.isPrivate() }.map { it.id.toLong() }.distinct()) { id ->
            ContentProviderOperation.newDelete(RawContacts.CONTENT_URI)
                .withSelection("${RawContacts._ID} = ?", arrayOf(id.toString()))
                .build()
        }
    }

    private fun batch(ids: List<Long>, operation: (Long) -> ContentProviderOperation): Boolean {
        if (ids.isEmpty()) return true
        if (!context.hasPermission(PERMISSION_WRITE_CONTACTS)) return false
        return runCatching {
            ids.chunked(BATCH).forEach { context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(it.map(operation))) }
        }.isSuccess
    }

    /** Emits whenever anything in the system address book changes (edits, syncs, other apps). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        }
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    private companion object {
        const val BATCH = 50
    }
}
