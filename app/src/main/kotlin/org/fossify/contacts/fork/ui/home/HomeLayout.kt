package org.fossify.contacts.fork.ui.home

import android.provider.ContactsContract.CommonDataKinds.Event
import org.fossify.contacts.fork.data.ContactDates
import java.time.LocalDate

/** People under one letter. No [letter] means the list has no letters, as when it follows the date. */
data class Section(val letter: String?, val items: List<ContactItem>)

/** Which rows the list has and where its letters are, apart from the screen so it can be tested. */
object HomeLayout {
    fun sections(people: List<ContactItem>, byDate: Boolean): List<Section> = when {
        people.isEmpty() -> emptyList()
        byDate -> listOf(Section(null, people))
        else -> {
            // Sorted by surname, people without one stand first or last. They go to their letter instead of taking it along.
            val order = compareBy<String>({ it == "#" }, { it })
            val steps = people.zipWithNext { a, b -> order.compare(a.section, b.section) }
            val descending = steps.count { it > 0 } > steps.count { it < 0 }
            people.groupBy { it.section }.toSortedMap(if (descending) order.reversed() else order).map { (letter, items) -> Section(letter, items) }
        }
    }

    /**
     * Where each letter sits in the list, counting every row. [above] is how many rows come before
     * the first letter, such as the birthdays and the favorites.
     */
    fun starts(sections: List<Section>, above: Int): Map<String, Int> = buildMap {
        var index = above
        sections.forEach { section ->
            if (section.letter != null) {
                put(section.letter, index)
                index++
            }
            index += section.items.size
        }
    }
}

/** Someone whose birthday is near. [turning] is null when nobody wrote down the year. */
data class Birthday(val item: ContactItem, val inDays: Int, val turning: Int?)

object Birthdays {
    private const val DAYS = 14

    /** The birthdays of today up to two weeks from now, the nearest first. */
    fun upcoming(people: List<ContactItem>, today: LocalDate = LocalDate.now()): List<Birthday> = people.mapNotNull { item ->
        item.contact.events
            .filter { it.type == Event.TYPE_BIRTHDAY }
            .firstNotNullOfOrNull { ContactDates.parse(it.value, today) }
            ?.takeIf { it.daysUntil <= DAYS }
            ?.let { Birthday(item, it.daysUntil, it.turning) }
    }.sortedBy { it.inDays }
}

/** The order someone gave their favorites, stored as upstream stores it: "[12,7,40]". */
object FavoritesOrder {
    fun parse(stored: String): List<Int> = Regex("-?\\d+").findAll(stored).mapNotNull { it.value.toIntOrNull() }.toList()

    fun format(favorites: List<ContactItem>) = favorites.joinToString(",", "[", "]") { it.id.toString() }

    /** Favorites that were added after the last drag come last, in the order of the list. */
    fun sort(favorites: List<ContactItem>, order: List<Int>): List<ContactItem> {
        val place = order.withIndex().associate { (index, id) -> id to index }
        // The entry that stands for a person can change, so any of their entries counts.
        return favorites.sortedBy { item -> item.copies.mapNotNull { place[it.id] }.minOrNull() ?: Int.MAX_VALUE }
    }
}
