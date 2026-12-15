package io.github.simplelauncher.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ContactHit(val lookupUri: String, val name: String, val photoUri: String?, val number: String?)

interface ContactsSource {
    fun permitted(): Boolean
    suspend fun search(query: String, limit: Int = 5): List<ContactHit>
}

class AndroidContacts(private val context: Context) : ContactsSource {
    override fun permitted(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override suspend fun search(query: String, limit: Int): List<ContactHit> {
        if (!permitted() || query.isBlank() || limit <= 0) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(query)).buildUpon()
                    .appendQueryParameter(android.provider.ContactsContract.LIMIT_PARAM_KEY, limit.toString())
                    .build()
                val hits = ArrayList<ContactHit>()
                context.contentResolver.query(
                    uri,
                    arrayOf(
                        Contacts.LOOKUP_KEY,
                        Contacts._ID,
                        Contacts.DISPLAY_NAME_PRIMARY,
                        Contacts.PHOTO_THUMBNAIL_URI,
                        Contacts.HAS_PHONE_NUMBER,
                    ),
                    null,
                    null,
                    "${Contacts.DISPLAY_NAME_PRIMARY} ASC",
                )?.use { c ->
                    while (hits.size < limit && c.moveToNext()) {
                        val lookup = c.getString(0) ?: continue
                        val id = c.getLong(1)
                        val name = c.getString(2) ?: continue
                        val number = if (c.getInt(4) == 1) primaryNumber(id) else null
                        hits += ContactHit(
                            Contacts.getLookupUri(id, lookup).toString(),
                            name,
                            c.getString(3),
                            number,
                        )
                    }
                }
                hits
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Permission revoked mid-query, or a provider that failed: no contacts, never a crash.
                emptyList()
            }
        }
    }

    private fun primaryNumber(contactId: Long): String? =
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER, Phone.IS_SUPER_PRIMARY),
            "${Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            "${Phone.IS_SUPER_PRIMARY} DESC",
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
}

fun contactViewIntent(hit: ContactHit): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(hit.lookupUri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun dialIntent(number: String): Intent =
    Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
