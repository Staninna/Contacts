package org.fossify.contacts.fork

import android.graphics.Bitmap
import android.provider.ContactsContract.CommonDataKinds.Event as EventKind
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Email
import org.fossify.commons.models.contacts.Event
import org.fossify.commons.models.contacts.Group
import org.fossify.commons.models.contacts.IM
import org.fossify.commons.models.contacts.Organization
import org.fossify.commons.models.contacts.SocialAction
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.ContactSearch
import org.fossify.contacts.fork.data.ForkImport
import org.fossify.contacts.fork.ui.details.DetailsActions
import org.fossify.contacts.fork.ui.details.DetailsScreen
import org.fossify.contacts.fork.ui.details.DetailsState
import org.fossify.contacts.fork.ui.edit.EditActions
import org.fossify.contacts.fork.ui.edit.EditScreen
import org.fossify.contacts.fork.ui.edit.EditState
import org.fossify.contacts.fork.ui.group.GroupActions
import org.fossify.contacts.fork.ui.group.GroupScreen
import org.fossify.contacts.fork.ui.group.GroupState
import org.fossify.contacts.fork.ui.home.Birthday
import org.fossify.contacts.fork.ui.home.GroupItem
import org.fossify.contacts.fork.ui.home.HomeActions
import org.fossify.contacts.fork.ui.home.HomeScreen
import org.fossify.contacts.fork.ui.home.HomeState
import org.fossify.contacts.fork.ui.home.HomeTab
import org.fossify.contacts.fork.ui.home.SearchResult
import org.fossify.contacts.fork.ui.home.toItem
import org.fossify.contacts.fork.ui.picker.PickActions
import org.fossify.contacts.fork.ui.picker.PickKind
import org.fossify.contacts.fork.ui.picker.PickScreen
import org.fossify.contacts.fork.ui.picker.PickState
import org.fossify.contacts.fork.ui.settings.SettingsActions
import org.fossify.contacts.fork.ui.settings.SettingsScreen
import org.fossify.contacts.fork.ui.settings.SettingsState
import org.fossify.contacts.fork.ui.theme.ForkTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy

/**
 * Renders the fork's screens with sample people and writes PNGs to app/build/fork-screenshots,
 * so the UI can be reviewed without a phone or emulator.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** Screen actions that do nothing, since nobody taps on a picture. */
    private inline fun <reified T : Any> nothing(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, arguments ->
            when {
                method.name == "equals" -> proxy === arguments[0]
                method.name == "hashCode" -> System.identityHashCode(proxy)
                method.returnType == String::class.java -> ""
                method.returnType == Boolean::class.java -> false
                else -> null
            }
        } as T

    private fun shot(name: String, dark: Boolean = false, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                ForkTheme(darkTheme = dark, content = content)
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/fork-screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun person(id: Int, first: String, last: String, phone: String? = null, starred: Boolean = false, company: String = "") = Contact(
        id = id,
        contactId = id,
        firstName = first,
        surname = last,
        phoneNumbers = if (phone != null) arrayListOf(PhoneNumber(phone, 2, "", phone)) else arrayListOf(),
        starred = if (starred) 1 else 0,
        organization = Organization(company, ""),
    )

    private val people = listOf(
        person(1, "Anna", "Smith", "+31 6 1234 5678", starred = true),
        person(2, "Amir", "Haddad", "+31 6 2345 6789", company = "Haddad & Co"),
        person(3, "Ben", "Okafor", "+31 6 3456 7890", starred = true),
        person(4, "Bianca", "Rossi"),
        person(5, "Chen", "Wei", "+31 20 555 0101", starred = true),
        person(6, "Clara", "Jansen", "+31 6 4567 8901"),
        person(7, "Daan", "de Vries", "+31 6 5678 9012"),
        person(8, "Elif", "Kaya", "+31 6 6789 0123", starred = true),
        person(9, "Émile", "Laurent", "+33 6 12 34 56 78"),
        person(10, "Femke", "Bakker", "+31 6 7890 1234"),
    ).map { it.toItem(showPhoneNumbers = false) }

    private val home = HomeState(
        loading = false,
        contacts = people,
        favorites = people.filter { it.starred },
        groups = listOf(
            GroupItem(Group(1L, "Family"), "Family", 3, people.take(3)),
            GroupItem(Group(2L, "Climbing"), "Climbing", 5, people.drop(3).take(5)),
            GroupItem(Group(3L, "Book club"), "Book club", 0, emptyList()),
        ),
    )
    private val withBirthday = home.copy(birthdays = listOf(Birthday(people[5], inDays = 1, turning = 36)))

    private fun homeShot(name: String, state: HomeState, tab: HomeTab = HomeTab.Contacts, dark: Boolean = false, fontScale: Float = 1f) =
        shot(name, dark, fontScale) {
            HomeScreen(
                state = state,
                tabs = HomeTab.entries,
                initialTab = tab,
                actions = nothing<HomeActions>(),
                onQueryChange = {},
                onToggleSelect = {},
                onSelectAll = {},
                onClearSelection = {},
                onSetFavorite = {},
                onDelete = {},
            )
        }

    @Test fun homeContacts() = homeShot("home_contacts", withBirthday)
    @Test fun homeContactsDark() = homeShot("home_contacts_dark", withBirthday, dark = true)
    @Test fun homeContactsLargeText() = homeShot("home_contacts_large_text", withBirthday, fontScale = 2f)

    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test fun homeContactsLandscape() = homeShot("home_contacts_landscape", home)
    @Test fun homeByDate() = homeShot("home_by_date", home.copy(byDate = true, favorites = emptyList()))
    @Test fun homeGroups() = homeShot("home_groups", home, HomeTab.Groups)
    @Test fun homeSelecting() = homeShot("home_selecting", home.copy(selected = setOf(1, 3)))

    @Test fun homeSearch() {
        val query = "an"
        val results = ContactSearch.search(query, people.map { ContactSearch.Candidate(it.id, it.name, emptyList(), emptyList()) })
            .map { m -> SearchResult(people.first { it.id == m.key }, null) }
        homeShot("home_search", home.copy(query = query, results = results))
    }

    @Test fun homeEmptySearch() = homeShot("home_search_empty", home.copy(query = "zzz", results = emptyList()))

    private val anna = Contact(
        id = 1,
        contactId = 1,
        firstName = "Anna",
        surname = "Smith",
        nickname = "Annie",
        phoneNumbers = arrayListOf(
            PhoneNumber("+31 6 1234 5678", 2, "", "+31612345678", isPrimary = true),
            PhoneNumber("+31 20 555 0101", 3, "", "+31205550101"),
        ),
        emails = arrayListOf(Email("anna@example.org", 1, "")),
        addresses = arrayListOf(Address("Prinsengracht 263\n1016 GV Amsterdam", 1, "")),
        events = arrayListOf(Event("1990-12-09", EventKind.TYPE_BIRTHDAY), Event("--06-21", EventKind.TYPE_ANNIVERSARY)),
        notes = "Met at the climbing gym. Prefers Signal.",
        organization = Organization("Acme", "Product designer"),
        websites = arrayListOf("anna.example.org"),
        IMs = arrayListOf(IM("@anna:matrix.org", 3, "")),
        groups = arrayListOf(Group(1L, "Family"), Group(2L, "Climbing")),
        starred = 1,
    )

    private val detailsActions = object : DetailsActions by nothing<DetailsActions>() {
        override fun ringtoneTitle(): String? = null
        override fun shown(number: String) = number
        override fun phoneType(number: PhoneNumber) = if (number.isPrimary) "Mobile" else "Work"
        override fun emailType(email: Email) = "Home"
        override fun addressType(address: Address) = "Home"
        override fun imType(im: IM) = "Matrix"
        override fun monthDayPattern() = "d MMMM"
    }

    private fun detailsShot(name: String, dark: Boolean = false) {
        val state = DetailsState(
            loading = false,
            contact = anna,
            linked = listOf(anna),
            sources = listOf("anna@nextcloud.example"),
            social = listOf(SocialAction(1, 0, "Signal message", "", 1, "org.thoughtcrime.securesms")),
            starred = true,
            visibleFields = Int.MAX_VALUE,
        )
        shot(name, dark) { DetailsScreen(state, detailsActions) }
    }

    @Test fun details() = detailsShot("details")
    @Test fun detailsDark() = detailsShot("details_dark", dark = true)

    @Config(qualifiers = "w411dp-h2200dp-xxhdpi")
    @Test fun detailsFull() = detailsShot("details_full")

    private val editActions = object : EditActions by nothing<EditActions>() {
        override fun ringtoneTitle(ringtone: String?) = "Default ringtone"
        override fun accountTitle(account: ContactAccount) = "Phone storage"
        override fun monthDayPattern() = "d MMMM"
    }

    private fun editShot(name: String, isNew: Boolean = false, dark: Boolean = false, fontScale: Float = 1f) {
        val state = EditState(
            loading = false,
            isNew = isNew,
            draft = if (isNew) ContactDraft() else ForkImport.draftOf(anna, ContactAccount.PHONE),
            contact = if (isNew) null else anna,
            visibleFields = Int.MAX_VALUE,
        )
        shot(name, dark, fontScale) { EditScreen(state, changed = false, SnackbarHostState(), editActions) }
    }

    @Test fun edit() = editShot("edit")
    @Test fun editDark() = editShot("edit_dark", dark = true)
    @Test fun editNew() = editShot("edit_new", isNew = true)
    @Test fun editLargeText() = editShot("edit_large_text", fontScale = 2f)

    @Config(qualifiers = "w411dp-h3200dp-xxhdpi")
    @Test fun editFull() = editShot("edit_full")

    private val family = GroupState(Group(1L, "Family"), members = people.take(6), loading = false)

    @Test fun group() = shot("group") { GroupScreen(family, nothing<GroupActions>()) }
    @Test fun groupDark() = shot("group_dark", dark = true) { GroupScreen(family, nothing<GroupActions>()) }
    @Test fun groupEmpty() = shot("group_empty") { GroupScreen(family.copy(members = emptyList()), nothing<GroupActions>()) }

    private fun pickShot(name: String, kind: PickKind, title: String, selected: Set<Int> = emptySet(), dark: Boolean = false) =
        shot(name, dark) { PickScreen(PickState(kind, title, loading = false, people = people, selected = selected), nothing<PickActions>()) {} }

    @Test fun pickSeveral() = pickShot("pick_several", PickKind.Several, "Favorites", setOf(1, 3))
    @Test fun pickSaveWith() = pickShot("pick_save_with", PickKind.SaveWith, "Add to an existing contact", dark = true)

    private val settings = SettingsState(
        language = "English",
        useEnglish = null,
        showPhotos = true,
        showNumbers = false,
        formatNumbers = true,
        surnameFirst = false,
        onlyWithNumbers = false,
        mergeDuplicates = true,
        groupsTab = true,
        startTab = "Contacts",
        onTap = "View contact details",
        saveIn = "Phone storage",
        showPrivate = true,
        confirmCalls = false,
        autoBackup = true,
    )

    @Test fun settings() = shot("settings") { SettingsScreen(settings, nothing<SettingsActions>()) }

    @Config(qualifiers = "w411dp-h2200dp-xxhdpi")
    @Test fun settingsFull() = shot("settings_full", dark = true) { SettingsScreen(settings, nothing<SettingsActions>()) }
}
