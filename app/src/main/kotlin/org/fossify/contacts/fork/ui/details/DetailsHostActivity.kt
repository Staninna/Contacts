package org.fossify.contacts.fork.ui.details

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import android.text.format.DateFormat
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.getContactPublicUri
import org.fossify.commons.extensions.getPhoneNumberTypeText
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.launchSendSMSIntent
import org.fossify.commons.extensions.launchViewContactIntent
import org.fossify.commons.extensions.launchViewIntent
import org.fossify.commons.extensions.sendEmailIntent
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.CONTACT_ID
import org.fossify.commons.helpers.IS_PRIVATE
import org.fossify.commons.helpers.ON_CLICK_CALL_CONTACT
import org.fossify.commons.helpers.ON_CLICK_EDIT_CONTACT
import org.fossify.commons.helpers.PERMISSION_CALL_PHONE
import org.fossify.commons.helpers.SILENT
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.contacts.Address
import org.fossify.commons.models.contacts.Contact
import org.fossify.commons.models.contacts.Email
import org.fossify.commons.models.contacts.Group
import org.fossify.commons.models.contacts.IM
import org.fossify.commons.models.contacts.SocialAction
import org.fossify.contacts.R
import org.fossify.contacts.activities.ContactActivity
import org.fossify.contacts.extensions.config
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.ui.common.SheetChoice
import org.fossify.contacts.fork.ui.common.Sheets
import org.fossify.contacts.fork.ui.common.accountKind
import org.fossify.contacts.fork.ui.common.accountTitle
import org.fossify.contacts.fork.ui.common.callFrom
import org.fossify.contacts.fork.ui.common.callNumber
import org.fossify.contacts.fork.ui.common.choose
import org.fossify.contacts.fork.ui.common.emailFrom
import org.fossify.contacts.fork.ui.common.shownNumber
import org.fossify.contacts.fork.ui.common.textFrom
import org.fossify.contacts.fork.ui.edit.ForkEditActivity
import org.fossify.contacts.fork.ui.group.ForkGroupActivity
import org.fossify.contacts.helpers.GROUP
import org.fossify.commons.R as C

/**
 * An activity that can show the contact page: the home screen, where the page opens in place, and
 * [ForkContactActivity] for links from outside. It extends upstream's [ContactActivity], so
 * sharing, type labels and the ringtone picker work as before.
 */
abstract class DetailsHostActivity : ContactActivity(), DetailsActions {
    protected val details: DetailsViewModel by viewModels()
    protected val sheets = Sheets()

    /** Leaves the contact page: goes back to the list, or closes the activity. */
    protected abstract fun closeDetails()

    override fun onResume() {
        super.onResume()
        org.fossify.contacts.fork.ForkUi.fixSystemBars(this)
        // Private contacts are in Fossify's own database, which doesn't tell when they change.
        details.reload()
    }

    /** Does what the settings say a tap on someone in a list does. */
    protected fun tapped(contact: Contact, copies: List<Contact>, photoKey: String) {
        when (config.onContactClick) {
            ON_CLICK_CALL_CONTACT -> callFrom(sheets, contact)
            ON_CLICK_EDIT_CONTACT -> editOneOf(copies)
            else -> {
                hideKeyboard()
                details.open(contact, copies, photoKey)
            }
        }
    }

    /** Opens the edit screen for one of [entries], after asking which when someone is in several accounts. */
    protected fun editOneOf(entries: List<Contact>) {
        hideKeyboard()
        fun edit(entry: Contact) = startActivity(
            Intent(this, ForkEditActivity::class.java)
                .putExtra(CONTACT_ID, entry.id)
                .putExtra(IS_PRIVATE, entry.isPrivate()),
        )
        if (entries.size < 2) {
            entries.firstOrNull()?.let(::edit)
            return
        }
        lifecycleScope.launch {
            val accounts = withContext(Dispatchers.IO) { ForkContactsRepository(applicationContext).accounts() }
            sheets.choose(
                getString(R.string.fork_edit_which),
                entries.map { entry ->
                    val account = if (entry.isPrivate()) ContactAccount.PRIVATE else accounts[entry.id] ?: ContactAccount(entry.source, "")
                    SheetChoice(accountTitle(account), accountKind(account)) { edit(entry) }
                },
            )
        }
    }

    protected fun openGroupPage(group: Group) = startActivity(Intent(this, ForkGroupActivity::class.java).putExtra(GROUP, group))

    // DetailsActions

    private val shown get() = details.state.value
    private val main get() = shown.linked.firstOrNull()

    override fun back() = closeDetails()

    override fun call(number: String?) {
        val contact = shown.contact ?: return
        if (number != null) callNumber(sheets, contact.getNameToDisplay(), number) else callFrom(sheets, contact)
    }

    override fun message(number: String?) {
        if (number != null) launchSendSMSIntent(number) else shown.contact?.let { textFrom(sheets, it) }
    }

    override fun email(address: String?) {
        if (address != null) sendEmailIntent(address) else shown.contact?.let { emailFrom(sheets, it) }
    }

    override fun openAddress(address: Address) {
        val query = Uri.encode(address.value.replace('\n', ' '))
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query")))
        } catch (e: ActivityNotFoundException) {
            toast(C.string.no_app_found)
        }
    }

    override fun openWebsite(url: String) {
        launchViewIntent(if (url.startsWith("http")) url else "https://$url")
    }

    override fun openSocial(action: SocialAction) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, action.dataId), action.mimetype)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        try {
            startActivity(intent)
        } catch (e: SecurityException) {
            handlePermission(PERMISSION_CALL_PHONE) { ok ->
                if (ok) runCatching { startActivity(intent) } else toast(C.string.no_phone_call_permission)
            }
        } catch (e: ActivityNotFoundException) {
            toast(C.string.no_app_found)
        }
    }

    override fun openGroup(group: Group) = openGroupPage(group)

    override fun edit() = editOneOf(shown.linked)

    override fun share() {
        shown.contact?.let { shareContact(it) }
    }

    override fun openWith() {
        main?.let { launchViewContactIntent(getContactPublicUri(it)) }
    }

    override fun delete() {
        lifecycleScope.launch { if (details.delete()) closeDetails() else toast(C.string.unknown_error_occurred) }
    }

    override fun toggleFavorite() = details.toggleFavorite()

    override fun pickRingtone() {
        // The picker of upstream's base class reads the present ringtone from this field.
        contact = main ?: return
        try {
            startActivityForResult(getRingtonePickerIntent(), INTENT_SELECT_RINGTONE)
        } catch (e: ActivityNotFoundException) {
            toast(C.string.no_app_found)
        }
    }

    /** The custom ringtone's name, or null when the contact uses the default one. */
    override fun ringtoneTitle(): String? {
        val ringtone = shown.contact?.ringtone ?: return null
        return when {
            ringtone.isEmpty() || ringtone == SILENT -> getString(C.string.no_sound)
            ringtone == getDefaultRingtoneUri().toString() -> null
            else -> runCatching { RingtoneManager.getRingtone(this, Uri.parse(ringtone))?.getTitle(this) }.getOrNull()
        }
    }

    override fun customRingtoneSelected(ringtonePath: String) = ringtoneUpdated(ringtonePath)

    override fun systemRingtoneSelected(uri: Uri?) = ringtoneUpdated(uri?.toString() ?: "")

    private fun ringtoneUpdated(path: String) {
        val base = main ?: return
        lifecycleScope.launch {
            ForkContactsRepository(applicationContext).setRingtone(listOf(base), path)
            details.reload()
        }
    }

    override fun shown(number: String): String = shownNumber(number)
    override fun phoneType(number: PhoneNumber) = getPhoneNumberTypeText(number.type, number.label)
    override fun emailType(email: Email) = getEmailTypeText(email.type, email.label)
    override fun addressType(address: Address) = getAddressTypeText(address.type, address.label)
    override fun imType(im: IM) = getIMTypeText(im.type, im.label)

    override fun copy(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(text, text))
    }

    override fun monthDayPattern(): String = DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMMd")
}
