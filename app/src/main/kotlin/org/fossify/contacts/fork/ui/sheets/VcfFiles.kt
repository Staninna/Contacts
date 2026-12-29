package org.fossify.contacts.fork.ui.sheets

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.contacts.activities.SimpleActivity
import org.fossify.contacts.extensions.copyUriToTempFile
import org.fossify.contacts.fork.data.ForkContactsRepository
import org.fossify.contacts.fork.data.People
import org.fossify.contacts.fork.ui.common.Sheets
import org.fossify.contacts.helpers.DEFAULT_FILE_NAME
import org.fossify.contacts.helpers.VcfExporter
import org.fossify.contacts.helpers.VcfImporter
import org.fossify.commons.R as C

/** Asks where the people in a .vcf file should go, and puts them there. */
fun SimpleActivity.importFrom(uri: Uri, sheets: Sheets, onDone: () -> Unit) {
    val path = try {
        when (uri.scheme) {
            "file" -> uri.path
            "content" -> copyUriToTempFile(uri, "import-${System.currentTimeMillis()}-$DEFAULT_FILE_NAME")?.absolutePath
            else -> return toast(C.string.invalid_file_format)
        }
    } catch (e: Exception) {
        return showErrorToast(e)
    } ?: return toast(C.string.unknown_error_occurred)

    sheets.importContacts(this) { account ->
        toast(C.string.importing)
        ensureBackgroundThread {
            val result = VcfImporter(this).importContacts(path, People.identifier(account))
            toast(
                when (result) {
                    VcfImporter.ImportResult.IMPORT_OK -> C.string.importing_successful
                    VcfImporter.ImportResult.IMPORT_PARTIAL -> C.string.importing_some_entries_failed
                    else -> C.string.importing_failed
                },
            )
            runOnUiThread(onDone)
        }
    }
}

/** Writes everyone outside the accounts in [hidden] to the file the system picker made. */
fun SimpleActivity.exportTo(uri: Uri, hidden: Set<String>) {
    lifecycleScope.launch {
        val contacts = ForkContactsRepository(applicationContext).loadForExport(hidden)
        if (contacts.isEmpty()) {
            toast(C.string.no_entries_for_exporting)
            return@launch
        }
        withContext(Dispatchers.IO) {
            try {
                VcfExporter().exportContacts(
                    context = this@exportTo,
                    outputStream = contentResolver.openOutputStream(uri),
                    contacts = contacts,
                    showExportingToast = true,
                ) { result ->
                    toast(
                        when (result) {
                            VcfExporter.ExportResult.EXPORT_OK -> C.string.exporting_successful
                            VcfExporter.ExportResult.EXPORT_PARTIAL -> C.string.exporting_some_entries_failed
                            else -> C.string.exporting_failed
                        },
                    )
                }
            } catch (e: Exception) {
                showErrorToast(e)
            }
        }
    }
}
