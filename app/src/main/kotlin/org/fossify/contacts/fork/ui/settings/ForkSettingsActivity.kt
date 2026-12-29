package org.fossify.contacts.fork.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.fossify.commons.dialogs.FilePickerDialog
import org.fossify.commons.extensions.getCurrentFormattedDateTime
import org.fossify.commons.extensions.humanizePath
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ON_CLICK_CALL_CONTACT
import org.fossify.commons.helpers.ON_CLICK_EDIT_CONTACT
import org.fossify.commons.helpers.ON_CLICK_VIEW_CONTACT
import org.fossify.commons.helpers.TAB_CONTACTS
import org.fossify.commons.helpers.TAB_GROUPS
import org.fossify.commons.helpers.TAB_LAST_USED
import org.fossify.commons.helpers.isRPlus
import org.fossify.commons.helpers.isTiramisuPlus
import org.fossify.contacts.R
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.extensions.cancelScheduledAutomaticBackup
import org.fossify.contacts.extensions.config
import org.fossify.contacts.extensions.scheduleNextAutomaticBackup
import org.fossify.contacts.fork.data.SaveTargets
import org.fossify.contacts.fork.ui.common.SheetChoice
import org.fossify.contacts.fork.ui.common.SheetHost
import org.fossify.contacts.fork.ui.common.Sheets
import org.fossify.contacts.fork.ui.common.accountTitle
import org.fossify.contacts.fork.ui.common.choose
import org.fossify.contacts.fork.ui.sheets.BackupChoice
import org.fossify.contacts.fork.ui.sheets.account
import org.fossify.contacts.fork.ui.sheets.backup
import org.fossify.contacts.fork.ui.sheets.exportContacts
import org.fossify.contacts.fork.ui.sheets.exportTo
import org.fossify.contacts.fork.ui.sheets.fields
import org.fossify.contacts.fork.ui.sheets.importFrom
import org.fossify.contacts.fork.ui.theme.ForkTheme
import java.util.Locale
import kotlin.system.exitProcess
import org.fossify.commons.R as C

/** The fork's settings. Every setting keeps the key upstream stored it under. */
class ForkSettingsActivity : SimpleActivity(), SettingsActions {
    private val sheets = Sheets()
    private var state by mutableStateOf<SettingsState?>(null)

    /** The accounts an export leaves out, while the system asks where the file goes. */
    private var hiddenFromExport = emptySet<String>()

    private val importPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val file = result.data?.data
        if (result.resultCode == RESULT_OK && file != null) importFrom(file, sheets) {}
    }

    private val exportPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val file = result.data?.data
        if (result.resultCode == RESULT_OK && file != null) exportTo(file, hiddenFromExport)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hiddenFromExport = savedInstanceState?.getStringArray(HIDDEN)?.toSet().orEmpty()
        enableEdgeToEdge()
        read()
        setContent {
            ForkTheme {
                state?.let { SettingsScreen(it, this) }
                SheetHost(sheets)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        org.fossify.contacts.fork.ForkUi.fixSystemBars(this)
        read()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArray(HIDDEN, hiddenFromExport.toTypedArray())
    }

    private fun read() {
        val config = config
        val groups = config.showTabs and TAB_GROUPS != 0
        state = SettingsState(
            language = if (isTiramisuPlus()) Locale.getDefault().displayLanguage else null,
            useEnglish = if (!isTiramisuPlus() && (config.wasUseEnglishToggled || Locale.getDefault().language != "en")) config.useEnglish else null,
            showPhotos = config.showContactThumbnails,
            showNumbers = config.showPhoneNumbers,
            formatNumbers = config.formatPhoneNumbers,
            surnameFirst = config.startNameWithSurname,
            onlyWithNumbers = config.showOnlyContactsWithNumbers,
            mergeDuplicates = config.mergeDuplicateContacts,
            groupsTab = groups,
            startTab = if (groups) getString(startTabTitle()) else null,
            onTap = getString(onTapTitle(config.onContactClick)),
            saveIn = accountTitle(SaveTargets(this).default()),
            showPrivate = config.showPrivateContacts,
            confirmCalls = config.showCallConfirmation,
            autoBackup = if (isRPlus()) config.autoBackup else null,
        )
    }

    /** Stores a setting and shows the new state. */
    private fun change(what: () -> Unit) {
        what()
        read()
    }

    // SettingsActions

    override fun back() = finish()
    override fun customize() = startCustomizationActivity()
    override fun changeLanguage() {
        if (isTiramisuPlus()) launchChangeAppLanguageIntent()
    }

    override fun useEnglish(on: Boolean) {
        config.useEnglish = on
        exitProcess(0)
    }

    override fun showPhotos(on: Boolean) = change { config.showContactThumbnails = on }
    override fun showNumbers(on: Boolean) = change { config.showPhoneNumbers = on }
    override fun formatNumbers(on: Boolean) = change { config.formatPhoneNumbers = on }
    override fun surnameFirst(on: Boolean) = change { config.startNameWithSurname = on }
    override fun onlyWithNumbers(on: Boolean) = change { config.showOnlyContactsWithNumbers = on }
    override fun mergeDuplicates(on: Boolean) = change { config.mergeDuplicateContacts = on }
    override fun showPrivate(on: Boolean) = change { config.showPrivateContacts = on }
    override fun confirmCalls(on: Boolean) = change { config.showCallConfirmation = on }

    override fun groupsTab(on: Boolean) = change {
        // The contacts are always there, whatever an older version stored.
        config.showTabs = if (on) config.showTabs or TAB_GROUPS or TAB_CONTACTS else (config.showTabs and TAB_GROUPS.inv()) or TAB_CONTACTS
    }

    /** Favorites had a tab of their own once. Whoever started there starts on the contacts now. */
    private fun startTabTitle() = when (config.defaultTab) {
        TAB_GROUPS -> C.string.groups_tab
        TAB_LAST_USED -> C.string.last_used_tab
        else -> C.string.contacts_tab
    }

    override fun pickStartTab() = pick(
        title = C.string.default_tab_to_open,
        choices = listOf(TAB_CONTACTS to C.string.contacts_tab, TAB_GROUPS to C.string.groups_tab, TAB_LAST_USED to C.string.last_used_tab),
        chosen = startTabTitle(),
    ) { config.defaultTab = it }

    private fun onTapTitle(value: Int) = when (value) {
        ON_CLICK_CALL_CONTACT -> C.string.call_contact
        ON_CLICK_EDIT_CONTACT -> C.string.edit_contact
        else -> C.string.view_contact
    }

    override fun pickOnTap() = pick(
        title = C.string.on_contact_click,
        choices = listOf(ON_CLICK_VIEW_CONTACT, ON_CLICK_CALL_CONTACT, ON_CLICK_EDIT_CONTACT).map { it to onTapTitle(it) },
        chosen = onTapTitle(config.onContactClick),
    ) { config.onContactClick = it }

    private fun pick(title: Int, choices: List<Pair<Int, Int>>, chosen: Int, store: (Int) -> Unit) = sheets.choose(
        title = getString(title),
        choices = choices.map { (value, name) -> SheetChoice(getString(name), selected = name == chosen) { change { store(value) } } },
    )

    override fun pickFields() = sheets.fields(this) {}

    override fun pickSaveIn() {
        val targets = SaveTargets(this)
        sheets.account(this, getString(R.string.fork_save_new_in), targets.available(), targets.default()) { change { targets.setDefault(it) } }
    }

    override fun autoBackup(on: Boolean) {
        if (on) {
            askBackup { change { config.autoBackup = true } }
        } else {
            cancelScheduledAutomaticBackup()
            change { config.autoBackup = false }
        }
    }

    override fun manageBackup() = askBackup {}

    private fun askBackup(onSaved: () -> Unit) = sheets.backup(
        current = BackupChoice(
            folder = config.autoBackupFolder,
            filename = config.autoBackupFilename.ifEmpty { "${getString(R.string.contacts)}_%Y%M%D_%h%m%s" },
            sources = config.autoBackupContactSources,
        ),
        folderTitle = { humanizePath(it) },
        pickFolder = ::pickFolder,
        onSave = {
            config.autoBackupFolder = it.folder
            config.autoBackupFilename = it.filename
            config.autoBackupContactSources = it.sources
            onSaved()
            scheduleNextAutomaticBackup()
        },
    )

    private fun pickFolder(current: String, onPicked: (String) -> Unit) {
        FilePickerDialog(this, current, pickFile = false, showFAB = true) { path ->
            handleSAFDialog(path) { granted ->
                if (granted) handleSAFDialogSdk30(path) { alsoGranted -> if (alsoGranted) onPicked(path) }
            }
        }
    }

    override fun importFile() = open(importPicker, Intent(Intent.ACTION_GET_CONTENT))

    override fun exportFile() = sheets.exportContacts(this, "contacts_${getCurrentFormattedDateTime()}") { filename, hidden ->
        hiddenFromExport = hidden
        open(exportPicker, Intent(Intent.ACTION_CREATE_DOCUMENT).putExtra(Intent.EXTRA_TITLE, filename))
    }

    private fun open(picker: ActivityResultLauncher<Intent>, intent: Intent) = try {
        picker.launch(intent.addCategory(Intent.CATEGORY_OPENABLE).setType("text/x-vcard"))
    } catch (e: ActivityNotFoundException) {
        toast(C.string.system_service_disabled, Toast.LENGTH_LONG)
    }

    private companion object {
        const val HIDDEN = "hidden_from_export"
    }
}
