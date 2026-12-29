package org.fossify.contacts.fork

import android.provider.ContactsContract.CommonDataKinds.Event as EventKind
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Event
import org.fossify.contacts.fork.ui.home.Birthdays
import org.fossify.contacts.fork.ui.home.FavoritesOrder
import org.fossify.contacts.fork.ui.home.HomeLayout
import org.fossify.contacts.fork.ui.home.SWIPE_ARMED_AT
import org.fossify.contacts.fork.ui.home.moved
import org.fossify.contacts.fork.ui.home.swipeResult
import org.fossify.contacts.fork.ui.home.toItem
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeLayoutTest {
    private fun person(id: Int, name: String, birthday: String? = null) = Contact(
        id = id,
        contactId = id,
        firstName = name,
        events = if (birthday == null) arrayListOf() else arrayListOf(Event(birthday, EventKind.TYPE_BIRTHDAY)),
    ).toItem(showPhoneNumbers = false)

    private val people = listOf(person(1, "Anna"), person(2, "Amir"), person(3, "Ben"), person(4, "Clara"))

    @Test fun `a letter is found under everything that is above it`() {
        val sections = HomeLayout.sections(people, byDate = false)
        assertEquals(listOf("A", "B", "C"), sections.map { it.letter })
        // The list is: favorites, A, Anna, Amir, B, Ben, C, Clara.
        assertEquals(mapOf("A" to 1, "B" to 4, "C" to 6), HomeLayout.starts(sections, above = 1))
        // A card with birthdays moves everything down by one.
        assertEquals(mapOf("A" to 2, "B" to 5, "C" to 7), HomeLayout.starts(sections, above = 2))
    }

    @Test fun `a list by date has no letters and keeps its order`() {
        val sections = HomeLayout.sections(people, byDate = true)
        assertEquals(listOf(listOf(1, 2, 3, 4)), sections.map { s -> s.items.map { it.id } })
        assertEquals(emptyMap<String, Int>(), HomeLayout.starts(sections, above = 1))
        assertEquals(emptyList<Any>(), HomeLayout.sections(emptyList(), byDate = true))
    }

    @Test fun `someone who stands apart in the list doesn't take their letter along`() {
        fun letters(vararg names: String) = HomeLayout.sections(names.mapIndexed { i, name -> person(i + 1, name) }, byDate = false).map { it.letter }
        assertEquals("descending, with someone without a surname first", listOf("Y", "W", "F", "A"), letters("Forktest", "Yilmaz", "Wei", "Fischer", "Alves"))
        assertEquals("ascending, with someone without a surname last", listOf("A", "F", "W", "Y"), letters("Alves", "Fischer", "Wei", "Yilmaz", "Forktest"))
        assertEquals("numbers come last, or first when it's the other way around", listOf("A", "B", "#"), letters("Anna", "Ben", "112"))
        assertEquals(listOf("#", "B", "A"), letters("112", "Ben", "Anna"))
    }

    @Test fun `birthdays of the next two weeks, the nearest first`() {
        val today = LocalDate.of(2026, 12, 28)
        val all = listOf(
            person(1, "In two weeks", "1990-01-11"),
            person(2, "Just too late", "1990-01-12"),
            person(3, "Today", "2000-12-28"),
            person(4, "Yesterday", "2000-12-27"),
            person(5, "No year", "--01-02"),
            person(6, "Nothing"),
        )
        val upcoming = Birthdays.upcoming(all, today)
        assertEquals(listOf(3, 5, 1), upcoming.map { it.item.id })
        assertEquals(listOf(0, 5, 14), upcoming.map { it.inDays })
        assertEquals(listOf(26, null, 37), upcoming.map { it.turning })
    }

    @Test fun `favorites keep the order they were dragged into`() {
        val order = FavoritesOrder.parse(FavoritesOrder.format(listOf(people[2], people[0], people[3])))
        assertEquals(listOf(3, 1, 4), order)
        assertEquals("someone added later comes last", listOf(3, 1, 4, 2), FavoritesOrder.sort(people, order).map { it.id })
        assertEquals(emptyList<Int>(), FavoritesOrder.parse(""))
        val merged = people[1].copy(copies = listOf(people[1].contact, people[0].contact))
        assertEquals("any entry of a person counts", listOf(3, 2, 4), FavoritesOrder.sort(listOf(merged, people[2], people[3]), order).map { it.id })
    }

    @Test fun `a dragged face trades places`() {
        assertEquals(listOf("b", "c", "a"), moved(listOf("a", "b", "c"), 0, 2))
        assertEquals(listOf("c", "a", "b"), moved(listOf("a", "b", "c"), 2, 0))
    }

    @Test fun `only a pull past the mark calls or texts`() {
        val width = 1000
        assertEquals(0, swipeResult(width * SWIPE_ARMED_AT - 1, width))
        assertEquals(1, swipeResult(width * SWIPE_ARMED_AT, width))
        assertEquals(-1, swipeResult(-width * SWIPE_ARMED_AT, width))
        assertEquals("a row that isn't laid out yet does nothing", 0, swipeResult(50f, 0))
    }
}
