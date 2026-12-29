package org.fossify.contacts.fork.ui.picker

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.fossify.commons.extensions.getContactPublicUri
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.IS_PRIVATE
import org.fossify.commons.helpers.KEY_PHONE
import org.fossify.commons.helpers.PERMISSION_GET_ACCOUNTS
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.R
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.fork.ui.edit.ForkEditActivity
import org.fossify.contacts.fork.ui.home.ContactItem
import org.fossify.contacts.fork.ui.theme.ForkTheme
import org.fossify.contacts.helpers.ADD_NEW_CONTACT_NUMBER
import org.fossify.contacts.helpers.KEY_EMAIL
import org.fossify.contacts.helpers.KEY_NAME
import org.fossify.commons.R as C

/**
 * The people picker. Upstream's InsertOrEditContactActivity hands it every request of another app,
 * and the answer is the same as upstream's: the address of a contact, or of its number or email.
 * Inside the app it picks several people at once, see [several].
 */
class ForkPickActivity : SimpleActivity(), PickActions {
    private val viewModel: PickViewModel by viewModels()

    /** The edit screen saved what the other app sent, so there is nothing left to pick. */
    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ForkTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                PickScreen(state, this, viewModel::search)
            }
        }
        val kind = kind()
        val title = when (kind) {
            PickKind.Several -> intent.getStringExtra(TITLE).orEmpty()
            PickKind.SaveWith -> getString(C.string.add_to_existing_contact)
            else -> getString(R.string.select_contact)
        }
        fun open() = viewModel.open(kind, title, intent.getIntArrayExtra(SELECTED)?.toSet().orEmpty())
        // A refusal isn't the end: the private contacts can still be picked.
        handlePermission(PERMISSION_READ_CONTACTS) { read ->
            if (read) handlePermission(PERMISSION_WRITE_CONTACTS) { handlePermission(PERMISSION_GET_ACCOUNTS) { open() } } else open()
        }
    }

    override fun onResume() {
        super.onResume()
        org.fossify.contacts.fork.ForkUi.fixSystemBars(this)
    }

    /** Some apps name the kind of data by its address, others by its type. */
    private fun kind() = when {
        intent.action == SEVERAL -> PickKind.Several
        intent.action != Intent.ACTION_PICK -> PickKind.SaveWith
        intent.data == Phone.CONTENT_URI || intent.type in listOf(Phone.CONTENT_TYPE, "vnd.android.cursor.dir/phone") -> PickKind.PhoneNumber
        intent.data == Email.CONTENT_URI || intent.type == Email.CONTENT_TYPE -> PickKind.EmailAddress
        else -> PickKind.Contact
    }

    // PickActions

    override fun back() = finish()

    override fun pick(item: ContactItem) {
        val kind = viewModel.state.value.kind
        if (kind == PickKind.Several) {
            viewModel.toggle(item.id)
            return
        }
        hideKeyboard()
        val contact = item.copies.firstOrNull(kind::offers) ?: return
        if (kind == PickKind.SaveWith) saveWith(contact) else answer(contact, kind.mimeType)
    }

    private fun answer(contact: Contact, mimeType: String?) = ensureBackgroundThread {
        val uri = if (mimeType == null) {
            getContactPublicUri(contact)
        } else {
            Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, ContactsHelper(this).getContactMimeTypeId(contact.id.toString(), mimeType))
        }
        runOnUiThread {
            setResult(RESULT_OK, Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            finish()
        }
    }

    private fun saveWith(contact: Contact) = ensureBackgroundThread {
        val uri = getContactPublicUri(contact)
        runOnUiThread {
            editor.launch(
                Intent(this, ForkEditActivity::class.java)
                    .setAction(ADD_NEW_CONTACT_NUMBER)
                    .setData(uri)
                    .putExtra(IS_PRIVATE, contact.isPrivate())
                    .passOn(),
            )
        }
    }

    override fun createContact() {
        hideKeyboard()
        // Straight to the fork's own screen: Android would ask which of the installed contacts apps to use.
        val insert = Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI, this, ForkEditActivity::class.java).passOn()
        intent.getStringExtra(KEY_NAME)?.takeIf { it.isNotEmpty() }?.let { insert.putExtra(KEY_NAME, it) }
        editor.launch(insert)
    }

    /** Hands the number or email address this picker was opened with to the edit screen. */
    private fun Intent.passOn() = apply {
        getPhoneNumberFromIntent(this@ForkPickActivity.intent)?.takeIf { it.isNotEmpty() }?.let { putExtra(KEY_PHONE, it) }
        getEmailFromIntent(this@ForkPickActivity.intent)?.takeIf { it.isNotEmpty() }?.let { putExtra(KEY_EMAIL, it) }
    }

    override fun done() {
        setResult(RESULT_OK, Intent().putExtra(ADDED, viewModel.added.toIntArray()).putExtra(REMOVED, viewModel.removed.toIntArray()))
        finish()
    }

    companion object {
        private const val SEVERAL = "org.fossify.contacts.fork.PICK_SEVERAL"
        private const val TITLE = "title"
        private const val SELECTED = "selected"
        private const val ADDED = "added"
        private const val REMOVED = "removed"

        /** Ticks people in a list where [selected] are ticked already. The answer is who was [added] and [removed]. */
        fun several(context: Context, title: String, selected: List<Int>) = Intent(context, ForkPickActivity::class.java)
            .setAction(SEVERAL)
            .putExtra(TITLE, title)
            .putExtra(SELECTED, selected.toIntArray())

        fun added(result: Intent): Set<Int> = result.getIntArrayExtra(ADDED)?.toSet().orEmpty()
        fun removed(result: Intent): Set<Int> = result.getIntArrayExtra(REMOVED)?.toSet().orEmpty()
    }
}
