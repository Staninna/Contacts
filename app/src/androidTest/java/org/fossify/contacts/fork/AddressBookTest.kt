package org.fossify.contacts.fork

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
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
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.runBlocking
import org.fossify.commons.extensions.baseConfig
import org.fossify.commons.extensions.contactsDB
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.LocalContact
import org.fossify.contacts.fork.data.CannotHoldException
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.ContactEditor
import org.fossify.contacts.fork.data.DraftLine
import org.fossify.contacts.fork.data.DraftPhoto
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.data.SavedContact
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Saves and deletes through the phone's real address book and compares every stored row. All
 * contacts here are made by the test, and only those are removed afterwards.
 */
@RunWith(AndroidJUnit4::class)
class AddressBookTest {
    @get:Rule val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.GET_ACCOUNTS)

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val resolver = context.contentResolver
    private val repo = ForkContactsRepository(context)
    private val editor = ContactEditor(context)
    private val made = mutableSetOf<Long>()
    private val madeLocal = mutableSetOf<Int>()
    private val madeGroups = mutableListOf<Long>()
    private val hiddenAccount = ContactAccount("fork-test-hidden", "org.fossify.contacts.fork.test")
    private val otherAccount = ContactAccount("fork-test-other", "org.fossify.contacts.fork.test")
    private var ignoredBefore = HashSet<String>()
    private var mergeBefore = true

    @Before fun settings() {
        ignoredBefore = context.baseConfig.ignoredContactSources
        mergeBefore = context.baseConfig.mergeDuplicateContacts
        context.baseConfig.mergeDuplicateContacts = true
        context.baseConfig.ignoredContactSources = hashSetOf(People.identifier(hiddenAccount))
    }

    @After fun cleanUp() {
        context.baseConfig.ignoredContactSources = ignoredBefore
        context.baseConfig.mergeDuplicateContacts = mergeBefore
        made.forEach { resolver.delete(asSync(RawContacts.CONTENT_URI), "${RawContacts._ID} = ?", arrayOf(it.toString())) }
        madeGroups.forEach { resolver.delete(asSync(Groups.CONTENT_URI), "${Groups._ID} = ?", arrayOf(it.toString())) }
        madeLocal.forEach { context.contactsDB.deleteContactId(it) }
    }

    private fun asSync(uri: Uri) = uri.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build()

    private fun picture(color: Int, size: Int = 700): ByteArray {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun group(title: String): Long {
        val values = android.content.ContentValues().apply { put(Groups.TITLE, title) }
        return ContentUris.parseId(resolver.insert(Groups.CONTENT_URI, values)!!).also { madeGroups += it }
    }

    private fun row(vararg values: Pair<String, Any?>) = mapOf(*values)

    private fun insert(account: ContactAccount, vararg rows: Map<String, Any?>): Long {
        val operations = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_NAME, account.name.ifEmpty { null })
                .withValue(RawContacts.ACCOUNT_TYPE, account.type.ifEmpty { null })
                .withValue(RawContacts.CUSTOM_RINGTONE, "content://media/internal/audio/media/12")
                .build(),
        )
        rows.forEach { row ->
            operations += ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValueBackReference(Data.RAW_CONTACT_ID, 0)
                .apply { row.forEach { (column, value) -> withValue(column, value) } }
                .build()
        }
        return ContentUris.parseId(resolver.applyBatch(ContactsContract.AUTHORITY, operations)[0].uri!!).also { made += it }
    }

    /** Someone with a bit of everything, including things this app has no field for. */
    private fun fullContact(account: ContactAccount = ContactAccount.PHONE, first: String = "Forktest", family: Long? = null, club: Long? = null) = insert(
        account,
        row(
            Data.MIMETYPE to StructuredName.CONTENT_ITEM_TYPE, StructuredName.PREFIX to "Dr.", StructuredName.GIVEN_NAME to first,
            StructuredName.MIDDLE_NAME to "Q.", StructuredName.FAMILY_NAME to "Voorbeeld", StructuredName.SUFFIX to "Jr.",
            StructuredName.PHONETIC_GIVEN_NAME to "fork-test",
        ),
        row(Data.MIMETYPE to Nickname.CONTENT_ITEM_TYPE, Nickname.NAME to "Fork", Nickname.TYPE to Nickname.TYPE_SHORT_NAME),
        row(
            Data.MIMETYPE to Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to "+31 6 1234 5678", Phone.TYPE to Phone.TYPE_MOBILE,
            Data.IS_PRIMARY to 1, Data.IS_SUPER_PRIMARY to 1,
        ),
        row(Data.MIMETYPE to Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to "020-5550101", Phone.TYPE to Phone.TYPE_CUSTOM, Phone.LABEL to "Houseboat"),
        row(Data.MIMETYPE to Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to "020-5550102", Phone.TYPE to Phone.TYPE_ASSISTANT),
        row(Data.MIMETYPE to Email.CONTENT_ITEM_TYPE, Email.ADDRESS to "one@example.org", Email.TYPE to Email.TYPE_HOME),
        row(Data.MIMETYPE to Email.CONTENT_ITEM_TYPE, Email.ADDRESS to "two@example.org", Email.TYPE to Email.TYPE_CUSTOM, Email.LABEL to "Club"),
        row(
            Data.MIMETYPE to StructuredPostal.CONTENT_ITEM_TYPE, StructuredPostal.STREET to "Prinsengracht 263", StructuredPostal.POBOX to "PB 12",
            StructuredPostal.NEIGHBORHOOD to "Jordaan", StructuredPostal.CITY to "Amsterdam", StructuredPostal.POSTCODE to "1016 GV",
            StructuredPostal.REGION to "Noord-Holland", StructuredPostal.COUNTRY to "Nederland", StructuredPostal.TYPE to StructuredPostal.TYPE_CUSTOM,
            StructuredPostal.LABEL to "Museum",
        ),
        row(
            Data.MIMETYPE to Organization.CONTENT_ITEM_TYPE, Organization.COMPANY to "Acme", Organization.TITLE to "Designer",
            Organization.DEPARTMENT to "Research", Organization.OFFICE_LOCATION to "3B", Organization.TYPE to Organization.TYPE_OTHER,
        ),
        row(Data.MIMETYPE to Event.CONTENT_ITEM_TYPE, Event.START_DATE to "1990-12-09", Event.TYPE to Event.TYPE_BIRTHDAY),
        row(Data.MIMETYPE to Event.CONTENT_ITEM_TYPE, Event.START_DATE to "--06-21", Event.TYPE to Event.TYPE_ANNIVERSARY),
        row(Data.MIMETYPE to Event.CONTENT_ITEM_TYPE, Event.START_DATE to "2019-02-03", Event.TYPE to Event.TYPE_CUSTOM, Event.LABEL to "Moved in"),
        row(Data.MIMETYPE to Im.CONTENT_ITEM_TYPE, Im.DATA to "@fork:example.org", Im.PROTOCOL to Im.PROTOCOL_CUSTOM, Im.CUSTOM_PROTOCOL to "Matrix"),
        row(Data.MIMETYPE to Website.CONTENT_ITEM_TYPE, Website.URL to "https://example.org", Website.TYPE to Website.TYPE_BLOG),
        row(Data.MIMETYPE to Note.CONTENT_ITEM_TYPE, Note.NOTE to "First line\nSecond line "),
        row(Data.MIMETYPE to Photo.CONTENT_ITEM_TYPE, Photo.PHOTO to picture(Color.RED)),
        *listOfNotNull(family, club).map { row(Data.MIMETYPE to GroupMembership.CONTENT_ITEM_TYPE, GroupMembership.GROUP_ROW_ID to it) }.toTypedArray(),
        row(Data.MIMETYPE to "vnd.android.cursor.item/vnd.org.example.unknown", Data.DATA1 to "a", Data.DATA7 to "seven", Data.DATA15 to byteArrayOf(1, 2, 3)),
    )

    private data class Row(val id: Long, val mimetype: String, val values: Map<String, String?>, val blob: Int?, val version: Int)

    /** Every row with every column. The version tells whether a row was written, even with the same text. */
    private fun rows(rawId: Long): List<Row> {
        val stored = editor.rowsOf(rawId)
        val versions = resolver.query(Data.CONTENT_URI, arrayOf(Data._ID, Data.DATA_VERSION), "${Data.RAW_CONTACT_ID} = ?", arrayOf("$rawId"), null)!!.use {
            buildMap { while (it.moveToNext()) put(it.getLong(0), it.getInt(1)) }
        }
        return stored.map { Row(it.id, it.mimetype, it.values, it.blob?.contentHashCode(), versions.getValue(it.id)) }
    }

    private fun exists(rawId: Long) =
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID), "${RawContacts._ID} = ? AND ${RawContacts.DELETED} = 0", arrayOf("$rawId"), null)!!.use { it.count > 0 }

    private fun edit(rawId: Long, byParts: Boolean = false, change: (ContactDraft) -> ContactDraft): SavedContact = runBlocking {
        val contact = repo.loadContact(rawId.toInt(), false)!!
        val copies = repo.copiesOf(contact).drop(1)
        val original = editor.load(contact, byParts)!!
        editor.save(original, change(original.draft), copies).also { if (!it.isPrivate) made += it.id.toLong() else madeLocal += it.id }
    }

    /** Edits one thing and checks that only rows [mayChange] accepts were written. */
    private fun assertOnlyChanges(rawId: Long, mayChange: (Row) -> Boolean, change: (ContactDraft) -> ContactDraft) {
        val before = rows(rawId)
        edit(rawId, change = change)
        val after = rows(rawId)
        val untouched = before.filterNot(mayChange)
        assertEquals(untouched, after.filter { row -> untouched.any { it.id == row.id } })
        assertNotEquals("the edit itself went through", before, after)
    }

    @Test fun savingWithoutChangesWritesNothing() {
        val id = fullContact()
        val before = rows(id)
        val contact = runBlocking { repo.loadContact(id.toInt(), false)!! }
        for (byParts in listOf(false, true)) {
            val original = runBlocking { editor.load(contact, byParts)!! }
            assertFalse(original.draft.differsFrom(original.draft.copy()))
            edit(id, byParts) { it }
            assertEquals(before, rows(id))
        }
    }

    @Test fun changingTheFirstNameTouchesOnlyTheNameRow() {
        val id = fullContact()
        assertOnlyChanges(id, { it.mimetype == StructuredName.CONTENT_ITEM_TYPE }) { it.copy(firstName = "Vork") }
        val name = rows(id).first { it.mimetype == StructuredName.CONTENT_ITEM_TYPE }.values
        assertEquals("Vork", name[StructuredName.GIVEN_NAME])
        assertEquals("Q.", name[StructuredName.MIDDLE_NAME])
        assertEquals("Voorbeeld", name[StructuredName.FAMILY_NAME])
        assertEquals("fork-test", name[StructuredName.PHONETIC_GIVEN_NAME])
        assertTrue(name[StructuredName.DISPLAY_NAME]!!.contains("Vork"))
    }

    @Test fun changingEachFieldTouchesOnlyItsOwnRow() {
        val id = fullContact()
        val number = rows(id).first { it.values[Data.DATA1] == "020-5550101" }.id
        assertOnlyChanges(id, { it.id == number }) { d ->
            d.copy(phones = d.phones.map { if (it.rowId == number) it.copy(value = "020-5550199") else it })
        }
        assertEquals("Houseboat", rows(id).first { it.id == number }.values[Phone.LABEL])

        val address = rows(id).first { it.mimetype == StructuredPostal.CONTENT_ITEM_TYPE }
        assertOnlyChanges(id, { it.id == address.id }) { d -> d.copy(addresses = d.addresses.map { it.copy(city = "Haarlem") }) }
        val moved = rows(id).first { it.id == address.id }.values
        assertEquals("Haarlem", moved[StructuredPostal.CITY])
        assertTrue("the full text follows the parts", moved[StructuredPostal.FORMATTED_ADDRESS]!!.contains("Haarlem"))
        listOf(StructuredPostal.STREET, StructuredPostal.POBOX, StructuredPostal.NEIGHBORHOOD, StructuredPostal.POSTCODE, StructuredPostal.REGION, StructuredPostal.COUNTRY, StructuredPostal.LABEL)
            .forEach { assertEquals(address.values[it], moved[it]) }

        assertOnlyChanges(id, { it.mimetype == Organization.CONTENT_ITEM_TYPE }) { it.copy(company = "Globex") }
        val organization = rows(id).first { it.mimetype == Organization.CONTENT_ITEM_TYPE }.values
        assertEquals("Research", organization[Organization.DEPARTMENT])
        assertEquals("3B", organization[Organization.OFFICE_LOCATION])

        assertOnlyChanges(id, { it.mimetype == Note.CONTENT_ITEM_TYPE }) { it.copy(notes = "Other") }
        assertOnlyChanges(id, { it.mimetype == Nickname.CONTENT_ITEM_TYPE }) { it.copy(nickname = "Other") }
        assertOnlyChanges(id, { it.values[Data.DATA1] == "--06-21" }) { d -> d.copy(dates = d.dates.map { if (it.value == "--06-21") it.copy(value = "--07-21") else it }) }
        assertOnlyChanges(id, { it.mimetype == Website.CONTENT_ITEM_TYPE }) { d -> d.copy(websites = d.websites.map { it.copy(value = "https://example.com") }) }
        assertOnlyChanges(id, { false }) { d -> d.copy(emails = d.emails + DraftLine(1, null, "three@example.org", Email.TYPE_WORK)) }
    }

    @Test fun clearingAndRemovingTouchesNothingElse() {
        val id = fullContact()
        assertOnlyChanges(id, { it.values[Data.DATA1] == "one@example.org" }) { d -> d.copy(emails = d.emails.drop(1)) }
        assertEquals(listOf("two@example.org"), rows(id).filter { it.mimetype == Email.CONTENT_ITEM_TYPE }.map { it.values[Data.DATA1] })
        assertOnlyChanges(id, { it.mimetype == Organization.CONTENT_ITEM_TYPE }) { it.copy(company = "", jobTitle = "") }
        assertEquals("Research", rows(id).first { it.mimetype == Organization.CONTENT_ITEM_TYPE }.values[Organization.DEPARTMENT])
    }

    @Test fun groupsStarRingtoneAndPhoto() {
        val family = group("Forktest family")
        val club = group("Forktest club")
        val id = fullContact(family = family, club = club)
        assertOnlyChanges(id, { it.values[Data.DATA1] == "$club" && it.mimetype == GroupMembership.CONTENT_ITEM_TYPE }) { d ->
            d.copy(groups = d.groups.filter { it.id != club })
        }
        val before = rows(id)
        edit(id) { it.copy(starred = true, ringtone = "silent") }
        assertEquals("favorite and ringtone are not rows", before, rows(id))
        val starred = runBlocking { repo.loadContact(id.toInt(), false)!! }
        assertEquals(1, starred.starred)
        assertEquals("silent", starred.ringtone)

        val file = File(context.cacheDir, "forktest.jpg").apply { writeBytes(picture(Color.BLUE, 3000)) }
        assertOnlyChanges(id, { it.mimetype == Photo.CONTENT_ITEM_TYPE }) { it.copy(photo = DraftPhoto.Picked(Uri.fromFile(file).toString())) }
        val shown = runBlocking { repo.loadContact(id.toInt(), false)!! }.photoUri
        val stored = resolver.openInputStream(Uri.parse(shown))!!.use { android.graphics.BitmapFactory.decodeStream(it) }
        assertTrue("kept large, was ${stored.width}", stored.width > 300)
        assertTrue("the new picture is blue", Color.blue(stored.getPixel(10, 10)) > 200)
        assertOnlyChanges(id, { it.mimetype == Photo.CONTENT_ITEM_TYPE }) { it.copy(photo = DraftPhoto.Removed) }
        assertTrue(runBlocking { repo.loadContact(id.toInt(), false)!! }.photoUri.isEmpty())
    }

    @Test fun aPersonWhoIsTwoEntriesKeepsTheOther() {
        val first = fullContact()
        val second = fullContact(otherAccount)
        val before = rows(second)
        assertOnlyChanges(first, { it.mimetype == Note.CONTENT_ITEM_TYPE }) { it.copy(notes = "Only here") }
        assertEquals(before, rows(second))

        // The default number is the one thing both follow.
        edit(first) { d -> d.copy(phones = d.phones.map { it.copy(primary = it.value == "020-5550101") }) }
        listOf(first, second).forEach { id ->
            assertEquals(listOf("020-5550101"), rows(id).filter { it.mimetype == Phone.CONTENT_ITEM_TYPE && it.values[Data.IS_PRIMARY] == "1" }.map { it.values[Data.DATA1] })
        }
    }

    @Test fun deletingAPersonDeletesTheVisibleCopiesOnly() = runBlocking {
        val phone = fullContact()
        val other = fullContact(otherAccount)
        val hidden = fullContact(hiddenAccount)
        val stranger = fullContact(first = "Bystander")
        val hiddenBefore = rows(hidden)

        val person = repo.loadPeople().single { p -> p.copies.any { it.id.toLong() == phone } }
        assertEquals(setOf(phone, other), person.copies.map { it.id.toLong() }.toSet())
        val fromPage = repo.copiesOf(repo.loadContact(phone.toInt(), false)!!)
        assertEquals("the contact page deletes the same entries", setOf(phone, other), fromPage.map { it.id.toLong() }.toSet())

        assertTrue(repo.delete(person.copies))
        assertFalse(exists(phone))
        assertFalse(exists(other))
        assertTrue(exists(hidden))
        assertEquals(hiddenBefore, rows(hidden))
        assertTrue(exists(stranger))
    }

    @Test fun movingToAnotherAccountTakesEverythingAlong() {
        val family = group("Forktest family")
        val id = fullContact(family = family)
        val before = rows(id)
        val saved = edit(id) { it.copy(account = otherAccount, nickname = "Moved") }
        assertFalse(exists(id))
        val after = rows(saved.id.toLong())
        assertEquals(before.map { it.mimetype }.sorted(), after.map { it.mimetype }.sorted())
        fun texts(rows: List<Row>) = rows.filterNot { it.mimetype == Photo.CONTENT_ITEM_TYPE || it.mimetype == Nickname.CONTENT_ITEM_TYPE }
            .map { it.mimetype + it.values + it.blob }.sorted()
        assertEquals(texts(before), texts(after))
        assertEquals("Moved", after.first { it.mimetype == Nickname.CONTENT_ITEM_TYPE }.values[Data.DATA1])
        assertTrue(runBlocking { repo.loadContact(saved.id, false)!! }.photoUri.isNotEmpty())
    }

    @Test fun aContactWithMoreThanPrivateStorageHoldsStaysWhereItIs() {
        val id = fullContact()
        val before = rows(id)
        try {
            edit(id) { it.copy(account = ContactAccount.PRIVATE) }
            fail("should refuse")
        } catch (e: CannotHoldException) {
            assertEquals(before, rows(id))
        }
    }

    @Test fun aNewContactLandsInPhoneStorage() {
        val file = File(context.cacheDir, "forktest.jpg").apply { writeBytes(picture(Color.GREEN)) }
        val draft = ContactDraft(
            firstName = "Forktest",
            surname = "Nieuw",
            phones = listOf(DraftLine(1, null, "0612345678", Phone.TYPE_CUSTOM, "Boat", primary = true)),
            starred = true,
            photo = DraftPhoto.Picked(Uri.fromFile(file).toString()),
        )
        val saved = runBlocking { editor.save(editor.blank(ContactAccount.PHONE), draft) }
        made += saved.id.toLong()
        val account = repo.accounts().getValue(saved.id)
        assertTrue("$account", account.isPhone || android.os.Build.VERSION.SDK_INT >= 30 && account.name == RawContacts.getLocalAccountName(context))
        val contact = runBlocking { repo.loadContact(saved.id, false) }
        assertNotNull(contact)
        assertEquals("Boat", contact!!.phoneNumbers.single().label)
        assertEquals(1, contact.starred)
        assertTrue(contact.photoUri.isNotEmpty())
    }

    @Test fun privateContactsKeepWhatWasNotEdited() {
        val stored = LocalContact(
            null, "Dr.", "Forktest", "", "Private", "", "Nick", picture(Color.RED, 64), "",
            arrayListOf(PhoneNumber("06 1234", 0, "Boat", "061234", true), PhoneNumber("06 99", 2, "", "0699")),
            arrayListOf(org.fossify.commons.models.contacts.Email("a@example.org", 0, "Club")),
            arrayListOf(org.fossify.commons.models.contacts.Event("--06-21", 3)), 1,
            arrayListOf(Address("Straat 1\n1000 AA Stad", 1, "", street = "Straat 1", postcode = "1000 AA", city = "Stad")),
            "note ", arrayListOf(), "Acme", "Chef", arrayListOf("example.org"), arrayListOf(), "silent",
        )
        val id = context.contactsDB.insertOrUpdate(stored).toInt().also { madeLocal += it }
        fun load() = context.contactsDB.getContactWithId(id)!!
        val before = load()
        runBlocking {
            val original = editor.load(repo.loadContact(id, true)!!, byParts = false)!!
            assertTrue("an address with parts opens as parts", original.draft.addresses.single().byParts)
            editor.save(original, original.draft)
            // LocalContact compares by id, so compare a copy that is a plain list of its values.
            assertEquals(values(before), values(load()))
            editor.save(original, original.draft.copy(phones = original.draft.phones.map { if (it.value == "06 99") it.copy(value = "06 98") else it }))
        }
        val after = load()
        assertEquals("06 98", after.phoneNumbers[1].value)
        assertEquals(before.phoneNumbers[0], after.phoneNumbers[0])
        after.phoneNumbers = before.phoneNumbers
        assertEquals(values(before), values(after))
    }

    private fun values(c: LocalContact) = listOf(
        c.id, c.prefix, c.firstName, c.middleName, c.surname, c.suffix, c.nickname, c.photo?.contentHashCode(), c.photoUri, c.phoneNumbers, c.emails,
        c.events, c.starred, c.addresses, c.notes, c.groups, c.company, c.jobPosition, c.websites, c.IMs, c.ringtone,
    )
}
