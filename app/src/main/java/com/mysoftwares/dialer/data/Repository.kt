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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CallEntry(
    val id: Long,
    val number: String,
    val name: String?,
    val type: Int,
    val date: Long,
    val durationSec: Long,
)

data class ContactEntry(val id: Long, val name: String, val number: String, val starred: Boolean = false)

fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

object Repository {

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
        )
        val out = ArrayList<ContactEntry>()
        runCatching {
            ctx.contentResolver.query(p, projection, null, null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC")?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val num = c.getString(2) ?: continue
                    out += ContactEntry(c.getLong(0), name, num, c.getInt(3) == 1)
                }
            }
        }
        out.distinctBy { it.name to it.number.filter(Char::isDigit) }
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
