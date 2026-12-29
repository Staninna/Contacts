package org.fossify.contacts.fork.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.contactsDB
import org.fossify.commons.extensions.normalizePhoneNumber
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.IM
import org.fossify.commons.models.contacts.LocalContact
import java.io.ByteArrayOutputStream
import kotlin.math.max
import org.fossify.commons.models.contacts.Email as LocalEmail
import org.fossify.commons.models.contacts.Event as LocalEvent

/** A saved contact, by the id the rest of the app knows it by. */
data class SavedContact(val id: Int, val isPrivate: Boolean)

/** Thrown when a contact has details that the place it should move to cannot hold. */
class CannotHoldException : Exception()

/**
 * Loads a contact for editing and writes back only what the edit changed.
 *
 * Contacts in the phone's address book are read row by row and saved through [RowChanges], in one
 * transaction: it all goes through, or nothing does. Fossify's private contacts sit in this app's
 * own database, where one row holds everything, and keep whatever the screen doesn't show.
 */
class ContactEditor(private val context: Context) {
    private val resolver get() = context.contentResolver

    /** What the contact looked like when editing began. */
    class Original internal constructor(
        val draft: ContactDraft,
        internal val rawId: Long?,
        internal val rows: List<StoredRow>,
        internal val local: LocalContact?,
    ) {
        val isNew get() = rawId == null && local == null
    }

    fun blank(account: ContactAccount) = Original(ContactDraft(account = account), null, emptyList(), null)

    /** [byParts] asks for addresses in parts. One that has parts is always opened that way. */
    suspend fun load(contact: Contact, byParts: Boolean): Original? = withContext(Dispatchers.IO) {
        if (contact.isPrivate()) {
            context.contactsDB.getContactWithId(contact.id)?.let { Original(draftOf(it, contact, byParts), null, emptyList(), it) }
        } else {
            val rawId = contact.id.toLong()
            val account = accountOf(rawId) ?: return@withContext null
            val rows = rowsOf(rawId)
            Original(draftOf(rows, contact, account, byParts), rawId, rows, null)
        }
    }

    /**
     * Saves [new] over [original]. [copies] are the other visible entries of the same person: they
     * share its groups, its photo and which number is the default one.
     */
    suspend fun save(original: Original, new: ContactDraft, copies: List<Contact> = emptyList()): SavedContact = withContext(Dispatchers.IO) {
        val photo = (new.photo as? DraftPhoto.Picked)?.let { encode(decode(Uri.parse(it.uri))) }
        val keptPhoto = new.photo is DraftPhoto.Unchanged
        when {
            original.isNew -> if (new.account.isPrivate) insertLocal(new, photo) else insert(new, photo)
            original.local != null ->
                if (new.account.isPrivate) {
                    saveLocal(original.local, original.draft, new, photo)
                } else {
                    val saved = insert(new.withNewRows(), photo ?: original.local.photo.takeIf { keptPhoto })
                    context.contactsDB.deleteContactId(original.local.id!!)
                    saved
                }
            else -> {
                val rawId = original.rawId!!
                when {
                    new.account == original.draft.account -> {
                        update(rawId, original, new, photo, copies)
                        SavedContact(rawId.toInt(), false)
                    }
                    new.account.isPrivate -> {
                        if (!canHoldLocally(original.rows)) throw CannotHoldException()
                        val saved = insertLocal(new, photo ?: if (keptPhoto) fullPhoto(rawId) else null)
                        deleteEntry(rawId)
                        saved
                    }
                    else -> move(rawId, original, new, photo, copies)
                }
            }
        }
    }

    // Reading

    fun rowsOf(rawId: Long): List<StoredRow> {
        val columns = DataColumns + Data.IS_PRIMARY + Data.IS_SUPER_PRIMARY + Data.DATA15
        val projection = arrayOf(Data._ID, Data.MIMETYPE) + columns
        return resolver.query(Data.CONTENT_URI, projection, "${Data.RAW_CONTACT_ID} = ?", arrayOf(rawId.toString()), Data._ID)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val blobs = columns.indices.filter { c.getType(it + 2) == Cursor.FIELD_TYPE_BLOB }
                    val values = columns.indices.filterNot { it in blobs }.associate { columns[it] to c.getString(it + 2) }
                    add(StoredRow(c.getLong(0), c.getString(1).orEmpty(), values, blobs.firstOrNull()?.let { c.getBlob(it + 2) }))
                }
            }
        }.orEmpty()
    }

    private fun accountOf(rawId: Long): ContactAccount? {
        val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId)
        return resolver.query(uri, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), null, null, null)?.use {
            if (it.moveToFirst()) ContactAccount(it.getString(0).orEmpty(), it.getString(1).orEmpty()) else null
        }
    }

    private fun contactIdOf(rawId: Long): Long? {
        val uri = ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId)
        return resolver.query(uri, arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
    }

    private fun draftOf(rows: List<StoredRow>, contact: Contact, account: ContactAccount, byParts: Boolean): ContactDraft {
        val name = rows.firstOrNull { it.mimetype == StructuredName.CONTENT_ITEM_TYPE }
        val organization = RowChanges.shownRow(rows, Organization.CONTENT_ITEM_TYPE, Organization.COMPANY, Organization.TITLE)
        fun lines(mimetype: String, type: String = Data.DATA2, label: String = Data.DATA3) = rows
            .filter { it.mimetype == mimetype && it[Data.DATA1].isNotBlank() }
            .map { DraftLine(it.id, it.id, it[Data.DATA1], it[type].toIntOrNull() ?: 0, it[label], it[Data.IS_PRIMARY].let { p -> p.isNotEmpty() && p != "0" }) }
        return ContactDraft(
            prefix = name?.get(StructuredName.PREFIX).orEmpty(),
            firstName = name?.get(StructuredName.GIVEN_NAME).orEmpty(),
            middleName = name?.get(StructuredName.MIDDLE_NAME).orEmpty(),
            surname = name?.get(StructuredName.FAMILY_NAME).orEmpty(),
            suffix = name?.get(StructuredName.SUFFIX).orEmpty(),
            nickname = RowChanges.shownRow(rows, Nickname.CONTENT_ITEM_TYPE, Nickname.NAME)?.get(Nickname.NAME).orEmpty(),
            phones = lines(Phone.CONTENT_ITEM_TYPE),
            emails = lines(Email.CONTENT_ITEM_TYPE),
            addresses = rows.filter { it.mimetype == StructuredPostal.CONTENT_ITEM_TYPE }.map { addressOf(it, byParts) }.filterNot { it.isBlank },
            chats = lines(Im.CONTENT_ITEM_TYPE, Im.PROTOCOL, Im.CUSTOM_PROTOCOL),
            dates = lines(Event.CONTENT_ITEM_TYPE),
            websites = lines(Website.CONTENT_ITEM_TYPE),
            company = organization?.get(Organization.COMPANY).orEmpty(),
            jobTitle = organization?.get(Organization.TITLE).orEmpty(),
            notes = RowChanges.shownRow(rows, Note.CONTENT_ITEM_TYPE, Note.NOTE)?.get(Note.NOTE).orEmpty(),
            groups = contact.groups,
            starred = contact.starred == 1,
            ringtone = contact.ringtone,
            account = account,
        )
    }

    private fun addressOf(row: StoredRow, byParts: Boolean): DraftAddress {
        val address = DraftAddress(
            key = row.id,
            rowId = row.id,
            formatted = row[StructuredPostal.FORMATTED_ADDRESS],
            type = row[StructuredPostal.TYPE].toIntOrNull() ?: 0,
            label = row[StructuredPostal.LABEL],
            street = row[StructuredPostal.STREET],
            neighborhood = row[StructuredPostal.NEIGHBORHOOD],
            city = row[StructuredPostal.CITY],
            postcode = row[StructuredPostal.POSTCODE],
            pobox = row[StructuredPostal.POBOX],
            region = row[StructuredPostal.REGION],
            country = row[StructuredPostal.COUNTRY],
        )
        return address.copy(byParts = byParts || address.hasPartsBeyondStreet)
    }

    // Writing to the phone's address book

    private fun update(rawId: Long, original: Original, new: ContactDraft, photo: ByteArray?, copies: List<Contact>) {
        val old = original.draft
        val operations = ArrayList<ContentProviderOperation>()
        // Rows that go first, so a number that moves between lines never meets itself.
        val changes = RowChanges.between(old, new, original.rows).sortedBy { if (it is RowChange.Delete) 0 else 1 }
        changes.forEach { change ->
            operations += when (change) {
                is RowChange.Delete -> ContentProviderOperation.newDelete(dataUri(change.rowId)).build()
                is RowChange.Update -> ContentProviderOperation.newUpdate(dataUri(change.rowId)).withAll(change.values).withExpectedCount(1).build()
                is RowChange.Insert -> insertRow(change).withValue(Data.RAW_CONTACT_ID, rawId).build()
            }
        }

        val everyEntry = (listOf(rawId) + copies.filterNot { it.isPrivate() }.map { it.id.toLong() }).distinct()
        RowChanges.removedGroups(old, new).forEach { group ->
            everyEntry.forEach { id ->
                operations += ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection(
                    "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ? AND ${GroupMembership.GROUP_ROW_ID} = ?",
                    arrayOf(id.toString(), GroupMembership.CONTENT_ITEM_TYPE, group.toString()),
                ).build()
            }
        }

        if (new.photo is DraftPhoto.Removed) {
            everyEntry.forEach { id ->
                operations += ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection(
                    "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
                    arrayOf(id.toString(), Photo.CONTENT_ITEM_TYPE),
                ).build()
            }
        } else if (photo != null) {
            val row = original.rows.firstOrNull { it.mimetype == Photo.CONTENT_ITEM_TYPE }
            val values = mapOf(Photo.PHOTO to photo, Data.IS_PRIMARY to 1, Data.IS_SUPER_PRIMARY to 1)
            operations += if (row != null) {
                ContentProviderOperation.newUpdate(dataUri(row.id)).withAll(values).withExpectedCount(1).build()
            } else {
                insertRow(RowChange.Insert(Photo.CONTENT_ITEM_TYPE, values)).withValue(Data.RAW_CONTACT_ID, rawId).build()
            }
        }

        personUpdate(rawId, old, new)?.let { operations += it }
        if (old.phones.firstOrNull { it.primary }?.value != new.phones.firstOrNull { it.primary }?.value) {
            operations += defaultNumberInCopies(new, everyEntry - rawId)
        }
        if (operations.isNotEmpty()) apply(operations)
    }

    /** Favorite and ringtone belong to the person as a whole, not to one entry. */
    private fun personUpdate(rawId: Long, old: ContactDraft, new: ContactDraft): ContentProviderOperation? {
        val values = buildMap {
            if (old.starred != new.starred) put(Contacts.STARRED, if (new.starred) 1 else 0)
            if (old.ringtone != new.ringtone) put(Contacts.CUSTOM_RINGTONE, new.ringtone)
        }
        if (values.isEmpty()) return null
        val contactId = contactIdOf(rawId) ?: return null
        return ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Contacts.CONTENT_URI, contactId)).withAll(values).build()
    }

    /** Copies of this person follow a new default number, when they have it. */
    private fun defaultNumberInCopies(new: ContactDraft, copies: List<Long>): List<ContentProviderOperation> {
        fun key(number: String) = ContactSearch.digitsOf(number).takeLast(9)
        val wanted = new.phones.firstOrNull { it.primary }?.let { key(it.value) }
        return copies.flatMap { id ->
            val numbers = rowsOf(id).filter { it.mimetype == Phone.CONTENT_ITEM_TYPE }
            if (wanted != null && numbers.none { key(it[Phone.NUMBER]) == wanted }) return@flatMap emptyList()
            numbers.mapNotNull { row ->
                val primary = if (key(row[Phone.NUMBER]) == wanted) "1" else "0"
                if (row[Data.IS_PRIMARY].ifEmpty { "0" } == primary) return@mapNotNull null
                ContentProviderOperation.newUpdate(dataUri(row.id)).withValue(Data.IS_PRIMARY, primary.toInt()).build()
            }
        }
    }

    private fun insert(new: ContactDraft, photo: ByteArray?): SavedContact {
        val rows = RowChanges.between(ContactDraft(), new, emptyList()).filterIsInstance<RowChange.Insert>().toMutableList()
        // The list only finds entries that have a name row, even an empty one.
        if (rows.none { it.mimetype == StructuredName.CONTENT_ITEM_TYPE }) rows += RowChange.Insert(StructuredName.CONTENT_ITEM_TYPE, emptyMap())
        if (photo != null) rows += RowChange.Insert(Photo.CONTENT_ITEM_TYPE, mapOf(Photo.PHOTO to photo))
        val id = insertEntry(new.account, new.starred, new.ringtone, rows)
        return SavedContact(id.toInt(), false)
    }

    private fun insertEntry(account: ContactAccount, starred: Boolean, ringtone: String?, rows: List<RowChange.Insert>): Long {
        val (name, type) = storedAccount(account)
        val operations = ArrayList<ContentProviderOperation>()
        operations += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_NAME, name)
            .withValue(RawContacts.ACCOUNT_TYPE, type)
            .withValue(RawContacts.STARRED, if (starred) 1 else 0)
            .apply { if (ringtone != null) withValue(RawContacts.CUSTOM_RINGTONE, ringtone) }
            .build()
        rows.forEach { operations += insertRow(it).withValueBackReference(Data.RAW_CONTACT_ID, 0).build() }
        return ContentUris.parseId(apply(operations).first().uri!!)
    }

    /** Phone storage is no account at all on most phones, but Android lets a maker give it a name. */
    private fun storedAccount(account: ContactAccount): Pair<String?, String?> = when {
        !account.isPhone -> account.name to account.type
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> RawContacts.getLocalAccountName(context) to RawContacts.getLocalAccountType(context)
        else -> null to null
    }

    /**
     * Android cannot change the account of an entry, so moving is copying every row, editing the
     * copy, and only then deleting the old entry. When a step fails the copy goes and the old
     * entry is still as it was.
     */
    private fun move(rawId: Long, original: Original, new: ContactDraft, photo: ByteArray?, copies: List<Contact>): SavedContact {
        val rows = original.rows
        val copied = rows.map { row ->
            val values: Map<String, Any?> = when (row.mimetype) {
                Photo.CONTENT_ITEM_TYPE -> mapOf(Photo.PHOTO to (fullPhoto(rawId) ?: row.blob))
                else -> row.values.filterValues { it != null } + if (row.blob != null) mapOf(Data.DATA15 to row.blob) else emptyMap()
            }
            RowChange.Insert(row.mimetype, values)
        }
        val id = insertEntry(new.account, original.draft.starred, original.draft.ringtone, copied)
        val defaults = mutableSetOf<Long>()
        try {
            val written = rowsOf(id)
            // Android may have added a row of its own, like the group every contact of an account is in.
            val left = written.toMutableList()
            val newRow = rows.associate { row ->
                val twin = left.firstOrNull { it.mimetype == row.mimetype && it[Data.DATA1] == row[Data.DATA1] }
                left.remove(checkNotNull(twin) { "the copy is not complete" })
                if (row[Data.IS_SUPER_PRIMARY] == "1") defaults += twin.id
                row.id to twin.id
            }
            val copy = Original(original.draft.withRows { newRow[it] }, id, written, null)
            update(id, copy, new.withRows { newRow[it] }, photo, copies)
        } catch (e: Exception) {
            deleteEntry(id)
            throw e
        }
        deleteEntry(rawId)
        // Android drops the default number of a person while two of their entries claim it, so it goes back now there is one.
        runCatching {
            val lost = rowsOf(id).filter { it.id in defaults && it[Data.IS_PRIMARY] == "1" && it[Data.IS_SUPER_PRIMARY] != "1" }
            apply(lost.mapTo(ArrayList()) { ContentProviderOperation.newUpdate(dataUri(it.id)).withValue(Data.IS_SUPER_PRIMARY, 1).build() })
        }
        return SavedContact(id.toInt(), false)
    }

    private fun ContactDraft.withNewRows() = withRows { null }

    private fun ContactDraft.withRows(rowOf: (Long) -> Long?): ContactDraft {
        fun List<DraftLine>.renamed() = map { it.copy(rowId = it.rowId?.let(rowOf)) }
        return copy(
            phones = phones.renamed(),
            emails = emails.renamed(),
            chats = chats.renamed(),
            dates = dates.renamed(),
            websites = websites.renamed(),
            addresses = addresses.map { it.copy(rowId = it.rowId?.let(rowOf)) },
        )
    }

    private fun deleteEntry(rawId: Long) {
        resolver.delete(RawContacts.CONTENT_URI, "${RawContacts._ID} = ?", arrayOf(rawId.toString()))
    }

    private fun insertRow(change: RowChange.Insert) =
        ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, change.mimetype).withAll(change.values)

    private fun ContentProviderOperation.Builder.withAll(values: Map<String, Any?>) = apply {
        values.forEach { (column, value) -> withValue(column, value) }
    }

    private fun dataUri(rowId: Long) = ContentUris.withAppendedId(Data.CONTENT_URI, rowId)

    private fun apply(operations: ArrayList<ContentProviderOperation>) = resolver.applyBatch(ContactsContract.AUTHORITY, operations)

    // Fossify's private contacts

    private fun draftOf(local: LocalContact, contact: Contact, byParts: Boolean) = ContactDraft(
        prefix = local.prefix,
        firstName = local.firstName,
        middleName = local.middleName,
        surname = local.surname,
        suffix = local.suffix,
        nickname = local.nickname,
        phones = local.phoneNumbers.mapIndexed { i, n -> DraftLine(i + 1L, i + 1L, n.value, n.type, n.label, n.isPrimary) },
        emails = local.emails.mapIndexed { i, e -> DraftLine(i + 1L, i + 1L, e.value, e.type, e.label) },
        addresses = local.addresses.mapIndexed { i, a ->
            val address = DraftAddress(
                i + 1L, i + 1L, a.value, a.type, a.label, a.street, a.neighborhood, a.city, a.postcode, a.pobox, a.region, a.country,
            )
            // An address typed as one text has no parts at all, so it can only be shown as that text.
            address.copy(byParts = address.hasPartsBeyondStreet || address.street.isNotBlank() || (byParts && a.value.isBlank()))
        },
        chats = local.IMs.mapIndexed { i, m -> DraftLine(i + 1L, i + 1L, m.value, m.type, m.label) },
        dates = local.events.mapIndexed { i, e -> DraftLine(i + 1L, i + 1L, e.value, e.type) },
        websites = local.websites.mapIndexed { i, w -> DraftLine(i + 1L, i + 1L, w, Website.TYPE_HOMEPAGE) },
        company = local.company,
        jobTitle = local.jobPosition,
        notes = local.notes,
        groups = contact.groups,
        starred = local.starred == 1,
        ringtone = local.ringtone,
        account = ContactAccount.PRIVATE,
    )

    private fun insertLocal(new: ContactDraft, photo: ByteArray?): SavedContact {
        val empty = LocalContact(
            null, "", "", "", "", "", "", null, "", arrayListOf(), arrayListOf(), arrayListOf(), 0, arrayListOf(), "", arrayListOf(), "", "",
            arrayListOf(), arrayListOf(), null,
        )
        return saveLocal(empty, ContactDraft(), new.withNewRows(), photo)
    }

    private fun saveLocal(stored: LocalContact, old: ContactDraft, new: ContactDraft, photo: ByteArray?): SavedContact {
        /** An untouched line is written back as it was stored. */
        fun <T> List<DraftLine>.merged(before: List<DraftLine>, originals: List<T>, make: (DraftLine) -> T): ArrayList<T> =
            filter { it.value.isNotBlank() }.mapTo(arrayListOf()) { line ->
                val was = before.firstOrNull { it.rowId != null && it.rowId == line.rowId }
                if (was != null && was.copy(key = line.key) == line) originals[(line.rowId!! - 1).toInt()] else make(line)
            }

        val shownGroups = old.groups.mapNotNull { it.id }
        val local = stored.copy(
            prefix = new.prefix.edited(old.prefix),
            firstName = new.firstName.edited(old.firstName),
            middleName = new.middleName.edited(old.middleName),
            surname = new.surname.edited(old.surname),
            suffix = new.suffix.edited(old.suffix),
            nickname = new.nickname.edited(old.nickname),
            phoneNumbers = new.phones.merged(old.phones, stored.phoneNumbers) {
                PhoneNumber(it.value.trim(), it.type, it.label.trim(), it.value.normalizePhoneNumber(), it.primary)
            },
            emails = new.emails.merged(old.emails, stored.emails) { LocalEmail(it.value.trim(), it.type, it.label.trim()) },
            events = new.dates.merged(old.dates, stored.events) { LocalEvent(it.value.trim(), it.type) },
            IMs = new.chats.merged(old.chats, stored.IMs) { IM(it.value.trim(), it.type, it.label.trim()) },
            websites = new.websites.merged(old.websites, stored.websites) { it.value.trim() },
            addresses = new.addresses.filterNot { it.isBlank }.mapTo(arrayListOf()) { address ->
                val was = old.addresses.firstOrNull { it.rowId != null && it.rowId == address.rowId }
                if (was != null && was.copy(key = address.key) == address) stored.addresses[(address.rowId!! - 1).toInt()] else localAddress(address)
            },
            company = new.company.edited(old.company),
            jobPosition = new.jobTitle.edited(old.jobTitle),
            notes = new.notes.edited(old.notes),
            // A group this app no longer lists stays, like everything else the screen doesn't show.
            groups = ArrayList(stored.groups.filterNot { it in shownGroups } + new.groups.mapNotNull { it.id }),
            starred = if (new.starred) 1 else 0,
            ringtone = new.ringtone,
            photo = when {
                photo != null -> photo
                new.photo is DraftPhoto.Removed -> null
                else -> stored.photo
            },
            photoUri = if (photo != null || new.photo is DraftPhoto.Removed) "" else stored.photoUri,
        )
        val id = context.contactsDB.insertOrUpdate(local)
        check(id > 0) { "the contact could not be stored" }
        return SavedContact(id.toInt(), true)
    }

    private fun String.edited(old: String) = if (this == old) this else trim()

    private fun localAddress(a: DraftAddress): Address {
        if (!a.byParts) return Address(a.formatted.trim(), a.type, a.label.trim())
        val lines = listOf(
            listOf(a.street, a.pobox, a.neighborhood).filter { it.isNotBlank() }.joinToString(" ") { it.trim() },
            listOf(a.postcode, a.city).filter { it.isNotBlank() }.joinToString(" ") { it.trim() },
            a.region.trim(),
            a.country.trim(),
        )
        return Address(
            lines.filter { it.isNotEmpty() }.joinToString("\n"), a.type, a.label.trim(),
            country = a.country.trim(), region = a.region.trim(), city = a.city.trim(), postcode = a.postcode.trim(),
            pobox = a.pobox.trim(), street = a.street.trim(), neighborhood = a.neighborhood.trim(),
        )
    }

    /** Private storage has no place for a department, labelled dates, phonetic names or other apps' rows. */
    private fun canHoldLocally(rows: List<StoredRow>): Boolean {
        val single = setOf(Nickname.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE)
        if (rows.groupBy { it.mimetype }.any { (kind, list) -> kind in single && list.size > 1 }) return false
        return rows.all { row ->
            when (row.mimetype) {
                StructuredName.CONTENT_ITEM_TYPE -> listOf(Data.DATA7, Data.DATA8, Data.DATA9).all { row[it].isEmpty() }
                Organization.CONTENT_ITEM_TYPE -> listOf(Data.DATA5, Data.DATA6, Data.DATA7, Data.DATA8, Data.DATA9).all { row[it].isEmpty() }
                Event.CONTENT_ITEM_TYPE -> row[Event.LABEL].isEmpty()
                Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, StructuredPostal.CONTENT_ITEM_TYPE, Im.CONTENT_ITEM_TYPE,
                Website.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE, Photo.CONTENT_ITEM_TYPE,
                GroupMembership.CONTENT_ITEM_TYPE,
                -> true
                else -> false
            }
        }
    }

    // Photos

    private fun fullPhoto(rawId: Long): ByteArray? = runCatching {
        val uri = Uri.withAppendedPath(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
        resolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull()

    private fun decode(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val scale = PHOTO_SIZE.toFloat() / max(info.size.width, info.size.height)
                if (scale < 1) decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val full = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: throw IllegalArgumentException("not a picture")
        val scale = PHOTO_SIZE.toFloat() / max(full.width, full.height)
        return if (scale < 1) Bitmap.createScaledBitmap(full, max(1, (full.width * scale).toInt()), max(1, (full.height * scale).toInt()), true) else full
    }

    /** Small enough to travel to the address book in one transaction, which Android caps at 1 MB. */
    private fun encode(bitmap: Bitmap): ByteArray {
        var quality = 92
        while (true) {
            val bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            if (bytes.size <= PHOTO_BYTES || quality <= 40) return bytes
            quality -= 12
        }
    }

    private companion object {
        const val PHOTO_SIZE = 1080
        const val PHOTO_BYTES = 600_000

        val DataColumns = arrayOf(
            Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5, Data.DATA6, Data.DATA7, Data.DATA8,
            Data.DATA9, Data.DATA10, Data.DATA11, Data.DATA12, Data.DATA13, Data.DATA14,
        )
    }
}
