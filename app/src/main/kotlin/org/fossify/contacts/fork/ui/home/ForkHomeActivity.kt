package org.fossify.contacts.fork.ui.home

import android.app.Activity
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Icon
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.appLaunched
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.convertToBitmap
import org.fossify.commons.extensions.shortcutManager
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.LICENSE_AUTOFITTEXTVIEW
import org.fossify.commons.helpers.LICENSE_GLIDE
import org.fossify.commons.helpers.LICENSE_GSON
import org.fossify.commons.helpers.LICENSE_INDICATOR_FAST_SCROLL
import org.fossify.commons.helpers.LICENSE_JODA
import org.fossify.commons.helpers.PERMISSION_GET_ACCOUNTS
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.commons.helpers.TAB_GROUPS
import org.fossify.commons.helpers.TAB_LAST_USED
import org.fossify.commons.models.FAQItem
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.BuildConfig
import org.fossify.contacts.R
import org.fossify.contacts.activities.EditContactActivity
import org.fossify.contacts.extensions.config
import org.fossify.contacts.extensions.shareContacts
import org.fossify.contacts.fork.ui.common.SheetChoice
import org.fossify.contacts.fork.ui.common.SheetHost
import org.fossify.contacts.fork.ui.common.callFrom
import org.fossify.contacts.fork.ui.common.choose
import org.fossify.contacts.fork.ui.common.emailAll
import org.fossify.contacts.fork.ui.common.textAll
import org.fossify.contacts.fork.ui.common.textFrom
import org.fossify.contacts.fork.ui.details.DetailsHostActivity
import org.fossify.contacts.fork.ui.details.DetailsScreen
import org.fossify.contacts.fork.ui.edit.ForkEditActivity
import org.fossify.contacts.fork.ui.picker.ForkPickActivity
import org.fossify.contacts.fork.ui.settings.ForkSettingsActivity
import org.fossify.contacts.fork.ui.sheets.addToGroup
import org.fossify.contacts.fork.ui.sheets.deleteGroup
import org.fossify.contacts.fork.ui.sheets.filter
import org.fossify.contacts.fork.ui.sheets.importFrom
import org.fossify.contacts.fork.ui.sheets.newGroup
import org.fossify.contacts.fork.ui.sheets.renameGroup
import org.fossify.contacts.fork.ui.sheets.sort
import org.fossify.contacts.fork.ui.theme.ForkTheme
import org.fossify.commons.R as C

/** The fork's home screen: contacts and groups, and the page of a contact, in Material 3 Expressive. */
class ForkHomeActivity : DetailsHostActivity(), HomeActions {
    private val viewModel: HomeViewModel by viewModels()
    private var permissionsAsked = false
    private var tabs by mutableStateOf(listOf(HomeTab.Contacts))

    private val favoritesPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data ?: return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) viewModel.changeFavorites(ForkPickActivity.added(picked), ForkPickActivity.removed(picked))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appLaunched(BuildConfig.APPLICATION_ID)

        tabs = enabledTabs()
        val initial = initialTab()
        setContent {
            ForkTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val page by details.page.collectAsStateWithLifecycle()
                val open by details.state.collectAsStateWithLifecycle()
                LaunchedEffect(open.missing, page) { if (open.missing && page != null) closeDetails() }
                HomeHost(
                    page = page,
                    onClosePage = ::closeDetails,
                    home = {
                        HomeScreen(
                            state = state,
                            tabs = tabs,
                            initialTab = initial,
                            actions = this,
                            onQueryChange = viewModel::onQueryChange,
                            onToggleSelect = viewModel::toggleSelection,
                            onSelectAll = viewModel::selectAll,
                            onClearSelection = viewModel::clearSelection,
                            onSetFavorite = { fav -> viewModel.setFavorite(state.selectedItems, fav) },
                            onDelete = { viewModel.delete(state.selectedItems) },
                            active = page == null,
                        )
                    },
                    details = { DetailsScreen(open, this, it.photoKey) },
                )
                SheetHost(sheets)
            }
        }

        askPermissions()
        handleExternalIntent(intent)
        updateShortcut()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternalIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        tabs = enabledTabs()
        if (permissionsAsked) viewModel.refresh()
    }

    override fun closeDetails() = details.close()

    private fun askPermissions() {
        handlePermission(PERMISSION_READ_CONTACTS) { granted ->
            permissionsAsked = true
            if (granted) {
                handlePermission(PERMISSION_WRITE_CONTACTS) {
                    handlePermission(PERMISSION_GET_ACCOUNTS) { viewModel.refresh() }
                }
            } else {
                viewModel.refresh()
            }
        }
    }

    private fun enabledTabs() = if (config.showTabs and TAB_GROUPS != 0) HomeTab.entries else listOf(HomeTab.Contacts)

    /** Favorites are part of the contacts now, so someone who started on them starts there. */
    private fun initialTab(): HomeTab {
        val groups = when (config.defaultTab) {
            TAB_LAST_USED -> config.lastUsedViewPagerPage == GROUPS_PAGE
            else -> config.defaultTab == TAB_GROUPS
        }
        return if (groups && HomeTab.Groups in tabs) HomeTab.Groups else HomeTab.Contacts
    }

    private fun handleExternalIntent(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            else -> null
        } ?: return
        importFrom(uri, sheets) { viewModel.refresh() }
        intent?.action = null
    }

    private fun updateShortcut() {
        val appIconColor = config.appIconColor
        if (config.lastHandledShortcutColor == appIconColor) return
        runCatching {
            val label = getString(C.string.create_new_contact)
            val drawable = resources.getDrawable(C.drawable.shortcut_plus, theme) as LayerDrawable
            drawable.findDrawableByLayerId(C.id.shortcut_plus_background).applyColorFilter(appIconColor)
            val shortcut = ShortcutInfo.Builder(this, "create_new_contact")
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(Icon.createWithBitmap(drawable.convertToBitmap()))
                .setIntent(Intent(this, EditContactActivity::class.java).setAction(Intent.ACTION_VIEW))
                .build()
            shortcutManager.dynamicShortcuts = listOf(shortcut)
            config.lastHandledShortcutColor = appIconColor
        }
    }

    // HomeActions

    override fun openContact(item: ContactItem, photoKey: String) = tapped(item.contact, item.copies, photoKey)

    override fun call(item: ContactItem) = callFrom(sheets, item.contact)

    override fun message(item: ContactItem) = textFrom(sheets, item.contact)

    override fun createContact() = startActivity(Intent(this, ForkEditActivity::class.java))

    override fun createGroup() = newGroup {}

    private fun newGroup(onCreated: (Group) -> Unit) = sheets.newGroup(this) { title, account ->
        viewModel.createGroup(title, account) { group ->
            if (group == null) toast(C.string.unknown_error_occurred) else onCreated(group)
        }
    }

    override fun openGroup(group: GroupItem) = openGroupPage(group.group)

    override fun groupOptions(group: GroupItem) = sheets.choose(
        title = group.title,
        choices = listOf(
            SheetChoice(getString(R.string.fork_rename_group), icon = Icons.Rounded.Edit) {
                sheets.renameGroup(group.group) { viewModel.renameGroup(group.group, it) }
            },
            SheetChoice(getString(R.string.fork_delete_group), icon = Icons.Rounded.Delete) {
                sheets.deleteGroup(this, group.group) { viewModel.deleteGroup(group.group) }
            },
        ),
    )

    override fun pickFavorites() {
        val now = viewModel.state.value.favorites.map { it.id }
        favoritesPicker.launch(ForkPickActivity.several(this, getString(C.string.favorites), now))
    }

    override fun orderFavorites(favorites: List<ContactItem>) = viewModel.orderFavorites(favorites)

    override fun textSelected(items: List<ContactItem>) = textAll(items.map { it.contact })

    override fun emailSelected(items: List<ContactItem>) = emailAll(items.map { it.contact })

    override fun addToGroup(items: List<ContactItem>) {
        fun add(group: Group) = viewModel.addToGroup(items, group) { toast(getString(R.string.fork_added_to, group.title)) }
        sheets.addToGroup(viewModel.state.value.groups.map { it.group }, onNew = { newGroup(::add) }, onPick = ::add)
    }

    override fun share(items: List<ContactItem>) = shareContacts(ArrayList(items.map { it.contact }))

    override fun pin(item: ContactItem) {
        lifecycleScope.launch {
            if (pinPerson(applicationContext, item)) viewModel.clearSelection() else toast(R.string.fork_cannot_pin)
        }
    }

    override fun sort() = sheets.sort(this) { viewModel.refresh() }

    override fun filter() = sheets.filter(this) { viewModel.refresh() }

    override fun settings() = startActivity(Intent(this, ForkSettingsActivity::class.java))

    override fun about() {
        val licenses = LICENSE_JODA or LICENSE_GLIDE or LICENSE_GSON or LICENSE_INDICATOR_FAST_SCROLL or LICENSE_AUTOFITTEXTVIEW
        val faq = arrayListOf(
            FAQItem(R.string.faq_1_title, R.string.faq_1_text),
            FAQItem(C.string.faq_9_title_commons, C.string.faq_9_text_commons),
        )
        startAboutActivity(R.string.app_name, licenses, BuildConfig.VERSION_NAME, faq, true)
    }

    override fun requestPermission() = askPermissions()

    override fun tabChanged(tab: HomeTab) {
        config.lastUsedViewPagerPage = if (tab == HomeTab.Groups) GROUPS_PAGE else 0
    }

    private companion object {
        /** Where the groups were when favorites had a tab of their own, so a stored value keeps its meaning. */
        const val GROUPS_PAGE = 2
    }
}
