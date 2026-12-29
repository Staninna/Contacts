package org.fossify.contacts.fork.ui.group

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.fossify.commons.extensions.toast
import org.fossify.commons.models.contacts.Group
import org.fossify.contacts.fork.ui.common.SheetHost
import org.fossify.contacts.fork.ui.common.emailAll
import org.fossify.contacts.fork.ui.common.textAll
import org.fossify.contacts.fork.ui.details.DetailsHostActivity
import org.fossify.contacts.fork.ui.details.DetailsScreen
import org.fossify.contacts.fork.ui.home.ContactItem
import org.fossify.contacts.fork.ui.home.HomeHost
import org.fossify.contacts.fork.ui.picker.ForkPickActivity
import org.fossify.contacts.fork.ui.sheets.deleteGroup
import org.fossify.contacts.fork.ui.sheets.renameGroup
import org.fossify.contacts.fork.ui.theme.ForkTheme
import org.fossify.contacts.helpers.GROUP
import org.fossify.commons.R as C

/** The page of a group. Contacts open in place, as they do from the list. */
class ForkGroupActivity : DetailsHostActivity(), GroupActions {
    private val viewModel: GroupViewModel by viewModels()

    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data
        if (result.resultCode == RESULT_OK && picked != null) viewModel.change(ForkPickActivity.added(picked), ForkPickActivity.removed(picked))
    }

    private val ringtonePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val picked = result.data
        if (result.resultCode == RESULT_OK && picked?.hasExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI) == true) {
            viewModel.setRingtone(picked.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)?.toString().orEmpty())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val group = intent.getSerializableExtra(GROUP) as? Group
        if (group?.id == null) {
            finish()
            return
        }
        enableEdgeToEdge()
        viewModel.open(group)
        setContent {
            ForkTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val page by details.page.collectAsStateWithLifecycle()
                val open by details.state.collectAsStateWithLifecycle()
                LaunchedEffect(state.gone) { if (state.gone) finish() }
                LaunchedEffect(open.missing, page) { if (open.missing && page != null) closeDetails() }
                HomeHost(
                    page = page,
                    onClosePage = ::closeDetails,
                    home = { GroupScreen(state, this, active = page == null) },
                    details = { DetailsScreen(open, this, it.photoKey) },
                )
                SheetHost(sheets)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    override fun closeDetails() = details.close()

    // GroupActions

    override fun leave() = finish()

    override fun openPerson(item: ContactItem, photoKey: String) = tapped(item.contact, item.copies, photoKey)

    private val members get() = viewModel.state.value.members

    override fun textAll() = textAll(members.map { it.contact })

    override fun emailAll() = emailAll(members.map { it.contact })

    override fun addPeople() = picker.launch(ForkPickActivity.several(this, viewModel.state.value.group.title, members.map { it.id }))

    override fun toggle(item: ContactItem) = viewModel.toggle(item.id)

    override fun clearSelection() = viewModel.clearSelection()

    override fun removeSelected() = viewModel.change(added = emptySet(), removed = viewModel.state.value.selected)

    override fun rename() = sheets.renameGroup(viewModel.state.value.group) { viewModel.rename(it) }

    override fun deleteGroup() = sheets.deleteGroup(this, viewModel.state.value.group) { viewModel.delete() }

    override fun pickGroupRingtone() {
        val usual = getDefaultRingtoneUri()
        try {
            ringtonePicker.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, usual)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, usual),
            )
        } catch (e: ActivityNotFoundException) {
            toast(C.string.no_app_found)
        }
    }
}
