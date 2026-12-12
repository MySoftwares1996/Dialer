package com.mysoftwares.dialer.ui

import com.mysoftwares.dialer.R
import androidx.compose.ui.res.stringResource
import android.content.ContentUris
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.data.CallEntry
import com.mysoftwares.dialer.data.ContactDetails
import com.mysoftwares.dialer.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val photoCache = android.util.LruCache<String, ImageBitmap>(64)

/** Round contact photo, or the name's first letter when there is none. */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp) {
    val ctx = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, photoUri) {
        value = photoUri?.let { uri ->
            photoCache.get(uri) ?: withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }?.also { photoCache.put(uri, it) }
        }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.trim().firstOrNull()?.uppercase() ?: "?", fontSize = (size.value * 0.42f).sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactDetailsSheet(contactId: Long, recents: List<CallEntry>, onCall: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var details by remember { mutableStateOf<ContactDetails?>(null) }
    LaunchedEffect(contactId) { details = Repository.contactDetails(ctx, contactId) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        val d = details
        if (d == null) {
            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@ModalBottomSheet
        }
        val history = remember(recents, d) {
            recents.filter { r -> d.phones.any { DialUtils.sameNumber(it.value, r.number) } }.take(15)
        }
        val fmt = remember { SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()) }

        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(d.name, d.photoUri, 88.dp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.name, fontSize = 26.sp, textAlign = TextAlign.Center)
                if (d.starred) Icon(Icons.Filled.Star, "Favourite", tint = AppColors.Star, modifier = Modifier.padding(start = 6.dp).size(20.dp))
            }
            d.company?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val first = d.phones.firstOrNull()?.value
                FilledTonalButton(onClick = { first?.let(onCall) }, enabled = first != null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Call, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.call))
                }
                FilledTonalButton(onClick = { first?.let { sms(ctx, it) } }, enabled = first != null, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Message, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.message))
                }
            }

            Section("Phone numbers")
            d.phones.forEach { ph ->
                ListItem(
                    headlineContent = { Text(DialUtils.format(ph.value)) },
                    supportingContent = { Text(ph.label) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { sms(ctx, ph.value) }) { Icon(Icons.AutoMirrored.Filled.Message, "Message") }
                            IconButton(onClick = { onCall(ph.value) }) { Icon(Icons.Filled.Call, "Call") }
                        }
                    },
                )
            }
            if (d.phones.isEmpty()) Text(stringResource(R.string.no_phone_numbers), color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (d.emails.isNotEmpty()) {
                Section("Email")
                d.emails.forEach { e ->
                    ListItem(
                        modifier = Modifier.clickable {
                            ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${e.value}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        headlineContent = { Text(e.value) },
                        supportingContent = { Text(e.label) },
                        leadingContent = { Icon(Icons.Filled.Email, null) },
                    )
                }
            }

            Section("Recent calls")
            if (history.isEmpty()) Text(stringResource(R.string.no_calls_with_this_contact), color = MaterialTheme.colorScheme.onSurfaceVariant)
            history.forEach { h ->
                ListItem(
                    leadingContent = {
                        when (h.type) {
                            CallLog.Calls.OUTGOING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallMade, "Outgoing")
                            CallLog.Calls.INCOMING_TYPE -> Icon(Icons.AutoMirrored.Filled.CallReceived, "Incoming")
                            else -> Icon(Icons.AutoMirrored.Filled.CallMissed, "Missed", tint = AppColors.Missed)
                        }
                    },
                    headlineContent = { Text(fmt.format(Date(h.date))) },
                    trailingContent = {
                        Text(if (h.durationSec > 0) "%d:%02d".format(h.durationSec / 60, h.durationSec % 60) else "—",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                )
            }

            TextButton(onClick = {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, d.contactId))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }) { Text(stringResource(R.string.open_in_contacts_app)) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(16.dp))
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth())
}

private fun sms(ctx: android.content.Context, number: String) {
    ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
