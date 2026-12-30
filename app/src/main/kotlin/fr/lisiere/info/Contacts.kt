package fr.lisiere.info

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.Contacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Contact(val uri: Uri, val name: String)

/** Les contacts du téléphone, cherchés par leur nom. */
class ContactSource(private val context: Context) {
    fun allowed() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    suspend fun search(text: String): List<Contact> = withContext(Dispatchers.IO) {
        if (text.trim().length < 2 || !allowed()) return@withContext emptyList()
        val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(text.trim()))
        val columns = arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY)
        runCatching {
            context.contentResolver.query(uri, columns, null, null, "${Contacts.STARRED} DESC, ${Contacts.SORT_KEY_PRIMARY}")?.use { row ->
                buildList {
                    while (size < MOST && row.moveToNext()) add(Contact(Contacts.getLookupUri(row.getLong(0), row.getString(1)), row.getString(2).orEmpty()))
                }
            }
        }.getOrNull().orEmpty().filter { it.name.isNotBlank() }
    }

    fun open(contact: Contact): Boolean = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, contact.uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    private companion object {
        const val MOST = 5
    }
}
