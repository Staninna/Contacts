package org.fossify.contacts.fork.data

import android.provider.ContactsContract.CommonDataKinds.BaseTypes
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data

/** A row of the address book's data table, as stored. [blob] is only filled for photos and the like. */
class StoredRow(val id: Long, val mimetype: String, val values: Map<String, String?>, val blob: ByteArray? = null) {
    operator fun get(column: String) = values[column].orEmpty()
}

sealed interface RowChange {
    data class Insert(val mimetype: String, val values: Map<String, Any?>) : RowChange
    data class Update(val rowId: Long, val values: Map<String, Any?>) : RowChange
    data class Delete(val rowId: Long) : RowChange
}

/**
 * Turns an edit into the smallest set of row changes. Upstream deletes every row of a contact and
 * writes back what its own model can hold, which loses address parts, the department, labels and
 * the kinds of rows it doesn't know. Here a row nobody edited is not mentioned at all, and an
 * edited row only has its edited columns written.
 */
object RowChanges {

    fun between(old: ContactDraft, new: ContactDraft, rows: List<StoredRow>): List<RowChange> = buildList {
        addAll(name(old, new, rows))
        addAll(single(old.nickname, new.nickname, Nickname.CONTENT_ITEM_TYPE, Nickname.NAME, rows, mapOf(Nickname.TYPE to Nickname.TYPE_DEFAULT)))
        addAll(lines(old.phones, new.phones, Phone.CONTENT_ITEM_TYPE, ::phoneColumns))
        addAll(lines(old.emails, new.emails, Email.CONTENT_ITEM_TYPE, ::typedColumns))
        addAll(addresses(old.addresses, new.addresses))
        addAll(lines(old.chats, new.chats, Im.CONTENT_ITEM_TYPE, ::chatColumns))
        addAll(lines(old.dates, new.dates, Event.CONTENT_ITEM_TYPE, ::typedColumns))
        addAll(lines(old.websites, new.websites, Website.CONTENT_ITEM_TYPE, ::typedColumns))
        addAll(organization(old, new, rows))
        addAll(single(old.notes, new.notes, Note.CONTENT_ITEM_TYPE, Note.NOTE, rows))
        val had = old.groups.mapNotNull { it.id }
        new.groups.mapNotNull { it.id }.filterNot { it in had }.forEach {
            add(RowChange.Insert(GroupMembership.CONTENT_ITEM_TYPE, mapOf(GroupMembership.GROUP_ROW_ID to it)))
        }
    }

    /** Groups the edit took away. Upstream shows a person's groups across all copies, so these go by person, not by row. */
    fun removedGroups(old: ContactDraft, new: ContactDraft): List<Long> {
        val left = new.groups.mapNotNull { it.id }
        return old.groups.mapNotNull { it.id }.filterNot { it in left }
    }

    /** The row whose text the screens show when a contact has several of a kind that should occur once. */
    fun shownRow(rows: List<StoredRow>, mimetype: String, vararg columns: String): StoredRow? {
        val ofKind = rows.filter { it.mimetype == mimetype }
        return ofKind.lastOrNull { row -> columns.any { row[it].isNotEmpty() } } ?: ofKind.lastOrNull()
    }

    /** Only the columns whose text changed. Android fills in the full name from the parts. */
    private fun changed(vararg pairs: Triple<String, String, String>): Map<String, Any?> =
        pairs.filter { (_, old, new) -> old != new && old != new.trim() }.associate { (column, _, new) -> column to new.trim().ifEmpty { null } }

    private fun name(old: ContactDraft, new: ContactDraft, rows: List<StoredRow>): List<RowChange> {
        val values = changed(
            Triple(StructuredName.PREFIX, old.prefix, new.prefix),
            Triple(StructuredName.GIVEN_NAME, old.firstName, new.firstName),
            Triple(StructuredName.MIDDLE_NAME, old.middleName, new.middleName),
            Triple(StructuredName.FAMILY_NAME, old.surname, new.surname),
            Triple(StructuredName.SUFFIX, old.suffix, new.suffix),
        )
        val row = rows.firstOrNull { it.mimetype == StructuredName.CONTENT_ITEM_TYPE }
        return when {
            values.isEmpty() -> emptyList()
            row != null -> listOf(RowChange.Update(row.id, values))
            else -> listOf(RowChange.Insert(StructuredName.CONTENT_ITEM_TYPE, values))
        }
    }

    private fun single(
        old: String,
        new: String,
        mimetype: String,
        column: String,
        rows: List<StoredRow>,
        extra: Map<String, Any?> = emptyMap(),
    ): List<RowChange> {
        val values = changed(Triple(column, old, new))
        if (values.isEmpty()) return emptyList()
        val row = shownRow(rows, mimetype, column)
        return when {
            row == null -> listOf(RowChange.Insert(mimetype, values + extra))
            values[column] == null -> listOf(RowChange.Delete(row.id))
            else -> listOf(RowChange.Update(row.id, values))
        }
    }

    private fun organization(old: ContactDraft, new: ContactDraft, rows: List<StoredRow>): List<RowChange> {
        val values = changed(
            Triple(Organization.COMPANY, old.company, new.company),
            Triple(Organization.TITLE, old.jobTitle, new.jobTitle),
        )
        if (values.isEmpty()) return emptyList()
        val row = shownRow(rows, Organization.CONTENT_ITEM_TYPE, Organization.COMPANY, Organization.TITLE)
            ?: return listOf(RowChange.Insert(Organization.CONTENT_ITEM_TYPE, values + (Organization.TYPE to Organization.TYPE_WORK)))
        val nothingLeft = new.company.isBlank() && new.jobTitle.isBlank() &&
            row.values.none { (column, value) -> column in OtherOrganizationColumns && !value.isNullOrEmpty() }
        return listOf(if (nothingLeft) RowChange.Delete(row.id) else RowChange.Update(row.id, values))
    }

    /** Department, job description, symbol, phonetic name and office: not on the screen, so they keep the row alive. */
    private val OtherOrganizationColumns = setOf(Data.DATA5, Data.DATA6, Data.DATA7, Data.DATA8, Data.DATA9)

    private fun lines(
        old: List<DraftLine>,
        new: List<DraftLine>,
        mimetype: String,
        columns: (DraftLine) -> Map<String, Any?>,
    ): List<RowChange> = buildList {
        val left = new.filter { it.value.isNotBlank() }
        old.filter { o -> left.none { it.rowId == o.rowId } }.forEach { add(RowChange.Delete(it.rowId!!)) }
        left.forEach { line ->
            val before = old.firstOrNull { it.rowId != null && it.rowId == line.rowId }
            if (before == null) {
                add(RowChange.Insert(mimetype, columns(line).filterValues { it != null }))
            } else {
                val was = columns(before)
                val now = columns(line)
                val values = now.filterTo(mutableMapOf()) { (column, value) -> was[column] != value }
                // An untouched value keeps its spaces: only a value that was edited is trimmed.
                if (line.value == before.value) values.remove(Data.DATA1)
                // Android refuses a label without the type it belongs to.
                val kind = KindColumns.filter { it in now }
                if (kind.any { it in values }) kind.forEach { values[it] = now[it] }
                if (values.isNotEmpty()) add(RowChange.Update(line.rowId!!, values))
            }
        }
    }

    private val KindColumns = listOf(Data.DATA2, Data.DATA3, Im.PROTOCOL, Im.CUSTOM_PROTOCOL)

    private fun labelOf(line: DraftLine, custom: Int) = line.label.trim().takeIf { line.type == custom && it.isNotEmpty() }

    private fun typedColumns(line: DraftLine): Map<String, Any?> =
        mapOf(Data.DATA1 to line.value.trim(), Data.DATA2 to line.type, Data.DATA3 to labelOf(line, BaseTypes.TYPE_CUSTOM))

    private fun phoneColumns(line: DraftLine): Map<String, Any?> = typedColumns(line) + (Data.IS_PRIMARY to if (line.primary) 1 else 0)

    private fun chatColumns(line: DraftLine): Map<String, Any?> =
        mapOf(Im.DATA to line.value.trim(), Im.PROTOCOL to line.type, Im.CUSTOM_PROTOCOL to labelOf(line, Im.PROTOCOL_CUSTOM))

    private fun addresses(old: List<DraftAddress>, new: List<DraftAddress>): List<RowChange> = buildList {
        val left = new.filterNot { it.isBlank }
        old.filter { o -> left.none { it.rowId == o.rowId } }.forEach { add(RowChange.Delete(it.rowId!!)) }
        left.forEach { address ->
            val before = old.firstOrNull { it.rowId != null && it.rowId == address.rowId }
            val texts = if (address.byParts) {
                changed(
                    Triple(StructuredPostal.STREET, before?.street.orEmpty(), address.street),
                    Triple(StructuredPostal.NEIGHBORHOOD, before?.neighborhood.orEmpty(), address.neighborhood),
                    Triple(StructuredPostal.CITY, before?.city.orEmpty(), address.city),
                    Triple(StructuredPostal.POSTCODE, before?.postcode.orEmpty(), address.postcode),
                    Triple(StructuredPostal.POBOX, before?.pobox.orEmpty(), address.pobox),
                    Triple(StructuredPostal.REGION, before?.region.orEmpty(), address.region),
                    Triple(StructuredPostal.COUNTRY, before?.country.orEmpty(), address.country),
                )
            } else {
                changed(Triple(StructuredPostal.FORMATTED_ADDRESS, before?.formatted.orEmpty(), address.formatted))
            }
            val label = address.label.trim().takeIf { address.type == BaseTypes.TYPE_CUSTOM && it.isNotEmpty() }
            val kind = if (before?.type == address.type && before.label == address.label) {
                emptyMap()
            } else {
                mapOf(StructuredPostal.TYPE to address.type, StructuredPostal.LABEL to label)
            }
            when {
                before == null -> add(RowChange.Insert(StructuredPostal.CONTENT_ITEM_TYPE, texts + kind))
                texts.isNotEmpty() || kind.isNotEmpty() -> add(RowChange.Update(address.rowId!!, texts + kind))
            }
        }
    }
}
