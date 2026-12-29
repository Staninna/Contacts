package org.fossify.contacts.fork

import android.accounts.Account
import android.content.Context
import android.content.SyncAdapterType
import android.provider.ContactsContract
import androidx.test.core.app.ApplicationProvider
import org.fossify.contacts.fork.data.ContactAccount
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.data.SaveTargets
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SaveTargetsTest {
    private fun adapter(type: String, authority: String = ContactsContract.AUTHORITY, uploads: Boolean = true) =
        SyncAdapterType(authority, type, true, uploads)

    @Test fun `only accounts that upload contacts are offered`() {
        val accounts = listOf(
            Account("anna@nextcloud", "dav.address_book"),
            Account("paused@nextcloud", "dav.address_book"),
            Account("Messenger", "com.example.readonly"),
            Account("WhatsApp", "com.whatsapp"),
            Account("mail@example.org", "com.example.mail"),
        )
        val adapters = listOf(
            adapter("dav.address_book"),
            adapter("com.example.readonly", uploads = false),
            adapter("com.whatsapp"),
            adapter("com.example.mail", authority = "com.android.calendar"),
        )
        val offered = SaveTargets.syncing(accounts, adapters) { it.name != "paused@nextcloud" }
        assertEquals(listOf(ContactAccount("anna@nextcloud", "dav.address_book")), offered)
    }

    @Test fun `phone storage is the default, also when the chosen account is gone`() {
        val targets = SaveTargets(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(ContactAccount.PHONE, targets.default())
        targets.setDefault(ContactAccount("gone@example.org", "dav.address_book"))
        assertEquals(ContactAccount.PHONE, targets.default())
    }

    @Test fun `an account is read back as it was stored`() {
        listOf(ContactAccount.PHONE, ContactAccount.PRIVATE, ContactAccount("a:b@example.org", "dav.address_book")).forEach {
            assertEquals(it, SaveTargets.parse(People.identifier(it)))
        }
    }
}
