package org.fossify.contacts.fork.ui.details

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.fossify.commons.extensions.getContactUriRawId
import org.fossify.commons.extensions.getLookupKeyFromUri
import org.fossify.commons.extensions.getLookupUriRawId
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.CONTACT_ID
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.IS_PRIVATE
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.models.contacts.Contact
import org.fossify.contacts.fork.ui.common.SheetHost
import org.fossify.contacts.fork.ui.theme.ForkTheme

/** The contact page on its own, for links from other apps, shortcuts and the group page. */
class ForkContactActivity : DetailsHostActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ForkTheme {
                val state by details.state.collectAsStateWithLifecycle()
                LaunchedEffect(state.missing) { if (state.missing) finish() }
                DetailsScreen(state = state, actions = this)
                SheetHost(sheets)
            }
        }

        val external = intent.action == ContactsContract.QuickContact.ACTION_QUICK_CONTACT || intent.action == Intent.ACTION_VIEW
        if (external) {
            handlePermission(PERMISSION_READ_CONTACTS) { granted ->
                if (granted) {
                    details.load(refFromIntent())
                } else {
                    toast(org.fossify.commons.R.string.no_contacts_permission)
                    finish()
                }
            }
        } else if (savedInstanceState == null || details.state.value.contact == null) {
            details.load(refFromIntent())
        }
    }

    override fun closeDetails() = finish()

    private fun refFromIntent(): ContactRef {
        val id = intent.getIntExtra(CONTACT_ID, 0)
        if (id != 0) return ContactRef.ById(id, intent.getBooleanExtra(IS_PRIVATE, false))
        val data = intent.data
        // Private contacts have an address too, for the shortcut on the phone's home screen.
        data?.lastPathSegment?.takeIf { it.startsWith("local_") }?.removePrefix("local_")?.toIntOrNull()?.let { return ContactRef.ById(it, true) }
        return ContactRef.Resolved {
            if (data == null) return@Resolved null
            val helper = ContactsHelper(this)
            if (data.path?.contains("lookup") == true) {
                getLookupKeyFromUri(data)?.let { key -> helper.getContactWithLookupKey(key)?.let { return@Resolved it } }
                val raw = getLookupUriRawId(data)
                if (raw != -1) helper.getContactWithId(raw, false) else null
            } else {
                val raw = getContactUriRawId(data)
                if (raw != -1) helper.getContactWithId(raw, false) else null
            }
        }
    }

    companion object {
        fun intent(context: Context, contact: Contact) = Intent(context, ForkContactActivity::class.java)
            .putExtra(CONTACT_ID, contact.id)
            .putExtra(IS_PRIVATE, contact.isPrivate())
    }
}
