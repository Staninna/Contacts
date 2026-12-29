package org.fossify.contacts.fork.ui.edit

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.format.DateFormat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.getCachePhoto
import org.fossify.commons.extensions.getContactUriRawId
import org.fossify.commons.extensions.getFilenameFromPath
import org.fossify.commons.extensions.getLookupUriRawId
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.CONTACT_ID
import org.fossify.commons.helpers.IS_PRIVATE
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.commons.helpers.SILENT
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.activities.ContactActivity
import org.fossify.contacts.extensions.getCachePhotoUri
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ContactDraft
import org.fossify.contacts.fork.data.DraftPhoto
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.ui.common.SheetChoice
import org.fossify.contacts.fork.ui.common.SheetHost
import org.fossify.contacts.fork.ui.common.Sheets
import org.fossify.contacts.fork.ui.common.accountTitle
import org.fossify.contacts.fork.ui.common.choose
import org.fossify.contacts.fork.ui.common.confirm
import org.fossify.contacts.fork.ui.sheets.account
import org.fossify.contacts.fork.ui.sheets.fields
import org.fossify.contacts.fork.ui.sheets.groups
import org.fossify.contacts.fork.ui.sheets.newGroup
import org.fossify.contacts.fork.ui.theme.ForkTheme
import org.fossify.contacts.helpers.ADD_NEW_CONTACT_NUMBER
import org.fossify.contacts.helpers.IS_FROM_SIMPLE_CONTACTS
import org.fossify.commons.R as C

/**
 * The fork's edit screen, for contacts from the app itself and for apps that ask to add or change
 * one. It extends upstream's [ContactActivity] for the ringtone picker and sharing.
 */
class ForkEditActivity : ContactActivity(), EditActions {
    private val viewModel: EditViewModel by viewModels()
    private val sheets = Sheets()
    private val snackbar = SnackbarHostState()

    /** Where the camera or the crop app writes, and the picture as it was before the crop. */
    private var pendingPhoto: Uri? = null
    private var uncropped: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingPhoto = savedInstanceState?.getString(PENDING_PHOTO)?.let(Uri::parse)
        uncropped = savedInstanceState?.getString(UNCROPPED)?.let(Uri::parse)
        enableEdgeToEdge()
        setContent {
            ForkTheme {
                val state = viewModel.state
                LaunchedEffect(state.missing) {
                    if (state.missing) {
                        toast(C.string.unknown_error_occurred)
                        finish()
                    }
                }
                EditScreen(state, viewModel.changed, snackbar, this)
                SheetHost(sheets)
            }
        }

        val asked = intent.action == Intent.ACTION_EDIT || intent.action == Intent.ACTION_INSERT || intent.action == ADD_NEW_CONTACT_NUMBER
        if (asked && !intent.getBooleanExtra(IS_FROM_SIMPLE_CONTACTS, false)) {
            handlePermission(PERMISSION_READ_CONTACTS) { read ->
                if (read) handlePermission(PERMISSION_WRITE_CONTACTS) { write -> if (write) open() else refused() } else refused()
            }
        } else {
            open()
        }
    }

    override fun onResume() {
        super.onResume()
        org.fossify.contacts.fork.ForkUi.fixSystemBars(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_PHOTO, pendingPhoto?.toString())
        outState.putString(UNCROPPED, uncropped?.toString())
    }

    private fun refused() {
        toast(C.string.no_contacts_permission)
        finish()
    }

    private fun open() {
        val find = whoToEdit()
        viewModel.open(find, prefill(intent, isNew = find == null))
    }

    /** Finds the contact the intent names, or null when it asks for a new one. */
    private fun whoToEdit(): (suspend (ForkContactsRepository) -> Contact?)? {
        val id = intent.getIntExtra(CONTACT_ID, 0)
        val isPrivate = intent.getBooleanExtra(IS_PRIVATE, false)
        if (id != 0) return { it.loadContact(id, isPrivate) }
        val data = intent.data
        if ((intent.action != Intent.ACTION_EDIT && intent.action != ADD_NEW_CONTACT_NUMBER) || data?.path == null) return null
        val local = data.lastPathSegment.orEmpty().takeIf { it.startsWith("local_") }?.removePrefix("local_")?.toIntOrNull()
        if (local != null) return { it.loadContact(local, true) }
        return { repo ->
            val raw = withContext(Dispatchers.IO) {
                if (data.path!!.contains("lookup")) getLookupUriRawId(data) else getContactUriRawId(data)
            }
            if (raw == -1) null else repo.loadContact(raw, false)
        }
    }

    // EditActions

    override fun update(change: (ContactDraft) -> ContactDraft) = viewModel.update(change)
    override fun focusOn(key: Long?) = viewModel.focusOn(key)

    override fun leave() {
        hideKeyboard()
        finish()
    }

    override fun save() {
        hideKeyboard()
        if (viewModel.state.draft.account.isPrivate) {
            saveNow()
        } else {
            handlePermission(PERMISSION_WRITE_CONTACTS) { if (it) saveNow() else toast(C.string.no_contacts_permission) }
        }
    }

    private fun saveNow() {
        lifecycleScope.launch {
            when (val result = viewModel.save()) {
                is SaveResult.Saved -> {
                    setResult(RESULT_OK)
                    finish()
                }
                SaveResult.Empty -> snackbar.showSnackbar(getString(R.string.fields_empty))
                SaveResult.CannotHold -> snackbar.showSnackbar(getString(R.string.fork_cannot_move, accountTitle(viewModel.state.draft.account)))
                is SaveResult.Failed -> showErrorToast(result.error)
            }
        }
    }

    override fun share() {
        viewModel.state.contact?.let { shareContact(it) }
    }

    override fun delete() {
        lifecycleScope.launch {
            val copies = viewModel.copies()
            sheets.confirm(
                title = getString(R.string.fork_delete_contact_title, viewModel.state.draft.name),
                body = if (copies.size > 1) getString(R.string.fork_delete_contact_linked_body, copies.size) else getString(R.string.fork_delete_contacts_body),
                action = getString(C.string.delete),
            ) {
                lifecycleScope.launch { if (viewModel.delete(copies)) finish() else toast(C.string.unknown_error_occurred) }
            }
        }
    }

    override fun chooseFields() = sheets.fields(this) { viewModel.fieldsChanged() }

    override fun chooseGroups() {
        lifecycleScope.launch {
            sheets.groups(
                groups = viewModel.groups(),
                selected = viewModel.state.draft.groups.map { it.id }.toSet(),
                onNew = {
                    sheets.newGroup(this@ForkEditActivity) { title, account ->
                        lifecycleScope.launch {
                            val group = viewModel.createGroup(title, account)
                            if (group == null) toast(C.string.unknown_error_occurred) else update { it.copy(groups = it.groups + group) }
                        }
                    }
                },
                onDone = { chosen -> update { it.copy(groups = chosen) } },
            )
        }
    }

    override fun chooseAccount() {
        lifecycleScope.launch {
            sheets.account(this@ForkEditActivity, getString(R.string.fork_saved_in), viewModel.accounts(), viewModel.state.draft.account) { account ->
                update { it.copy(account = account) }
            }
        }
    }

    override fun accountTitle(account: ContactAccount): String = (this as android.content.Context).accountTitle(account)

    override fun monthDayPattern(): String = DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMMd")

    // Ringtone

    override fun pickRingtone() {
        // The picker of upstream's base class reads the present ringtone from this field.
        contact = (viewModel.state.contact ?: Contact(id = 0, contactId = 0)).copy(ringtone = viewModel.state.draft.ringtone)
        launch(getRingtonePickerIntent(), INTENT_SELECT_RINGTONE)
    }

    override fun ringtoneTitle(ringtone: String?): String = when {
        ringtone == null || ringtone == getDefaultRingtoneUri().toString() -> getString(R.string.fork_default_ringtone)
        ringtone.isEmpty() || ringtone == SILENT -> getString(C.string.no_sound)
        else -> runCatching { RingtoneManager.getRingtone(this, Uri.parse(ringtone))?.getTitle(this) }.getOrNull() ?: ringtone.getFilenameFromPath()
    }

    override fun customRingtoneSelected(ringtonePath: String) = update { it.copy(ringtone = ringtonePath) }

    override fun systemRingtoneSelected(uri: Uri?) = update { it.copy(ringtone = uri?.toString() ?: "") }

    // Photo

    override fun changePhoto() {
        hideKeyboard()
        sheets.choose(
            getString(R.string.change_photo),
            buildList {
                add(SheetChoice(getString(C.string.take_photo), icon = Icons.Rounded.PhotoCamera, onClick = ::takePhoto))
                add(SheetChoice(getString(C.string.choose_photo), icon = Icons.Rounded.PhotoLibrary, onClick = ::pickPhoto))
                if (viewModel.state.face.exists) {
                    add(SheetChoice(getString(R.string.remove_photo), icon = Icons.Rounded.Delete) { update { it.copy(photo = DraftPhoto.Removed) } })
                }
            },
        )
    }

    private fun takePhoto() {
        val target = getCachePhotoUri()
        pendingPhoto = target
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            .putExtra(MediaStore.EXTRA_OUTPUT, target)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        launch(intent, TAKE_PHOTO)
    }

    private fun pickPhoto() {
        val target = getCachePhotoUri()
        pendingPhoto = target
        val intent = Intent(Intent.ACTION_PICK).apply {
            type = "image/*"
            clipData = ClipData("Attachment", arrayOf("text/uri-list"), ClipData.Item(target))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            putExtra(MediaStore.EXTRA_OUTPUT, target)
        }
        launch(intent, CHOOSE_PHOTO)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        super.onActivityResult(requestCode, resultCode, resultData)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            TAKE_PHOTO, CHOOSE_PHOTO -> crop(resultData?.data)
            CROP_PHOTO -> cropped()
        }
    }

    private fun crop(picked: Uri?) {
        val written = pendingPhoto
        lifecycleScope.launch {
            val picture = withContext(Dispatchers.IO) {
                when {
                    written != null && hasContent(written) -> written
                    // The crop app may not read what we were given, so it gets a copy of our own.
                    picked != null -> copy(picked)
                    else -> null
                }
            }
            if (picture == null) {
                toast(C.string.unknown_error_occurred)
                return@launch
            }
            uncropped = picture
            val target = getCachePhotoUri()
            pendingPhoto = target
            val intent = Intent("com.android.camera.action.CROP").apply {
                setDataAndType(picture, "image/*")
                putExtra(MediaStore.EXTRA_OUTPUT, target)
                // No size: Google Photos ignores the aspect and would squeeze whatever was cropped into that size.
                putExtra("aspectX", 1)
                putExtra("aspectY", 1)
                putExtra("crop", "true")
                putExtra("scale", "true")
                putExtra("scaleUpIfNeeded", "true")
                clipData = ClipData("Attachment", arrayOf("text/primaryUri-list"), ClipData.Item(target))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            try {
                startActivityForResult(intent, CROP_PHOTO)
            } catch (e: ActivityNotFoundException) {
                // A phone without an app that crops still gets its photo.
                usePhoto(picture)
            } catch (e: Exception) {
                showErrorToast(e)
            }
        }
    }

    private fun cropped() {
        val target = pendingPhoto
        lifecycleScope.launch {
            val written = target != null && withContext(Dispatchers.IO) { hasContent(target) }
            (if (written) target else uncropped)?.let(::usePhoto)
        }
    }

    private fun usePhoto(uri: Uri) = update { it.copy(photo = DraftPhoto.Picked(uri.toString())) }

    private fun hasContent(uri: Uri) = runCatching { contentResolver.openInputStream(uri)?.use { it.read() != -1 } }.getOrNull() == true

    private fun copy(from: Uri): Uri? = runCatching {
        val file = getCachePhoto()
        contentResolver.openInputStream(from)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        getCachePhotoUri(file)
    }.getOrNull()

    private fun launch(intent: Intent, request: Int) = try {
        startActivityForResult(intent, request)
    } catch (e: ActivityNotFoundException) {
        toast(C.string.no_app_found)
    } catch (e: Exception) {
        showErrorToast(e)
    }

    private companion object {
        const val TAKE_PHOTO = 1
        const val CHOOSE_PHOTO = 2
        const val CROP_PHOTO = 3
        const val PENDING_PHOTO = "fork_pending_photo"
        const val UNCROPPED = "fork_uncropped_photo"
    }
}
