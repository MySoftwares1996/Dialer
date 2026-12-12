package com.mysoftwares.dialer.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.CommonDataKinds.Email as E
import android.provider.ContactsContract.CommonDataKinds.Organization as O
import android.provider.ContactsContract.CommonDataKinds.Phone as P
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.withContext

data class CallEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val durationSec: Long,
)

data class ContactEntry(
    val id: Long,
    val name: String,
    val number: String,
    val starred: Boolean = false,
    val contactId: Long = 0,
    val photoUri: String? = null,
)

/** One address-book person, merged from all of their phone rows. */
data class ContactPerson(
    val contactId: Long,
    val name: String,
    val numbers: List<String>,
    val photoUri: String?,
    val starred: Boolean,
)

data class LabeledValue(val label: String, val value: String)

data class ContactDetails(
    val contactId: Long,
    val name: String,
    val company: String?,
    val photoUri: String?,
    val starred: Boolean,
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
)

fun List<ContactEntry>.toPeople(): List<ContactPerson> =
    groupBy { it.contactId }.map { (id, rows) ->
        ContactPerson(id, rows.first().name, rows.map { it.number }.distinctBy { n -> n.filter(Char::isDigit) },
            rows.firstNotNullOfOrNull { it.photoUri }, rows.any { it.starred })
    }.sortedBy { it.name.lowercase() }

fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

object Repository {

    /** Emits whenever the call log or contacts change, so lists stay fresh without re-querying on every tab switch. */
    fun changes(ctx: Context): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val observer = object : android.database.ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        val cr = ctx.contentResolver
        runCatching {
            cr.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
            cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        }
        awaitClose { cr.unregisterContentObserver(observer) }
    }


    suspend fun recents(ctx: Context, limit: Int = 1000): List<CallEntry> = withContext(Dispatchers.IO) {
        if (!ctx.has(Manifest.permission.READ_CALL_LOG)) return@withContext emptyList()
        val projection = arrayOf(
            CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION,
        )
        val args = Bundle().apply {
            putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(CallLog.Calls.DATE))
            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
        }
        val out = ArrayList<CallEntry>()
        runCatching {
            ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, projection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    out += CallEntry(
                        id = c.getLong(0),
                        number = c.getString(1).orEmpty(),
                        name = c.getString(2)?.takeIf { it.isNotBlank() },
                        type = c.getInt(3),
                        date = c.getLong(4),
                        durationSec = c.getLong(5),
                    )
                }
            }
        }
        out
    }

    suspend fun contacts(ctx: Context): List<ContactEntry> = withContext(Dispatchers.IO) {
        if (!ctx.has(Manifest.permission.READ_CONTACTS)) return@withContext emptyList()
        val p = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.STARRED,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
        )
        val out = ArrayList<ContactEntry>()
        runCatching {
            ctx.contentResolver.query(p, projection, null, null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC")?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val num = c.getString(2) ?: continue
                    out += ContactEntry(c.getLong(0), name, num, c.getInt(3) == 1, c.getLong(4), c.getString(5))
                }
            }
        }
        out.distinctBy { it.name to it.number.filter(Char::isDigit) }
    }

    suspend fun contactDetails(ctx: Context, contactId: Long): ContactDetails? = withContext(Dispatchers.IO) {
        if (!ctx.has(Manifest.permission.READ_CONTACTS)) return@withContext null
        runCatching {
            val cr = ctx.contentResolver
            val id = arrayOf(contactId.toString())
            var name = ""
            var starred = false
            var photo: String? = null
            cr.query(ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.STARRED, ContactsContract.Contacts.PHOTO_URI),
                "${ContactsContract.Contacts._ID}=?", id, null)?.use {
                if (it.moveToFirst()) { name = it.getString(0).orEmpty(); starred = it.getInt(1) == 1; photo = it.getString(2) }
            }
            val phones = ArrayList<LabeledValue>()
            cr.query(P.CONTENT_URI, arrayOf(P.NUMBER, P.TYPE, P.LABEL), "${P.CONTACT_ID}=?", id, null)?.use {
                while (it.moveToNext()) {
                    val n = it.getString(0) ?: continue
                    phones += LabeledValue(P.getTypeLabel(ctx.resources, it.getInt(1), it.getString(2)).toString(), n)
                }
            }
            val emails = ArrayList<LabeledValue>()
            cr.query(E.CONTENT_URI, arrayOf(E.ADDRESS, E.TYPE, E.LABEL), "${E.CONTACT_ID}=?", id, null)?.use {
                while (it.moveToNext()) {
                    val a = it.getString(0) ?: continue
                    emails += LabeledValue(E.getTypeLabel(ctx.resources, it.getInt(1), it.getString(2)).toString(), a)
                }
            }
            var company: String? = null
            cr.query(ContactsContract.Data.CONTENT_URI, arrayOf(O.COMPANY, O.TITLE),
                "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                arrayOf(contactId.toString(), O.CONTENT_ITEM_TYPE), null)?.use {
                if (it.moveToFirst()) company = listOfNotNull(it.getString(1), it.getString(0)).filter { x -> x.isNotBlank() }.joinToString(", ").ifBlank { null }
            }
            ContactDetails(contactId, name, company, photo, starred,
                phones.distinctBy { it.value.filter(Char::isDigit) }, emails.distinctBy { it.value.lowercase() })
        }.getOrNull()
    }

    /** Resolve a display name for a number; null when unknown or permission is missing. */
    suspend fun lookupName(ctx: Context, number: String): String? = withContext(Dispatchers.IO) {
        if (number.isBlank() || !ctx.has(Manifest.permission.READ_CONTACTS)) return@withContext null
        runCatching {
            val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
    }
}
