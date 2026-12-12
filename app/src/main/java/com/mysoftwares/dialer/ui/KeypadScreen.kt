package com.mysoftwares.dialer.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mysoftwares.dialer.DialUtils
import com.mysoftwares.dialer.data.ContactEntry

private val KEYS = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF",
    "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ",
    "*" to "", "0" to "+", "#" to "",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    modifier: Modifier,
    number: String,
    onChange: (String) -> Unit,
    contacts: List<ContactEntry>,
    onCall: (String) -> Unit,
) {
    val suggestions = remember(number, contacts) {
        if (number.isEmpty()) emptyList()
        else contacts.filter { DialUtils.matches(number, it.name, it.number) }.take(3)
    }
    Column(modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(suggestions, key = { it.id }) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text(c.number) },
                    modifier = Modifier.clickable { onChange(DialUtils.digitsOnly(c.number)) },
                )
            }
        }
        Text(
            if (number.isEmpty()) " " else DialUtils.format(number),
            fontSize = 34.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        KEYS.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { (digit, letters) ->
                    Key(digit, letters,
                        onClick = { onChange(number + digit) },
                        onLongClick = if (digit == "0") ({ onChange("$number+") }) else null)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            FilledIconButton(
                onClick = { onCall(number) }, enabled = number.isNotEmpty(),
                modifier = Modifier.size(72.dp), shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF1B8A4B), contentColor = Color.White),
            ) { Icon(Icons.Filled.Call, "Call", Modifier.size(32.dp)) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (number.isNotEmpty()) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape)
                            .combinedClickable(onClick = { onChange(number.dropLast(1)) }, onLongClick = { onChange("") }),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.AutoMirrored.Filled.Backspace, "Delete") }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(digit: String, letters: String, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Box(
        Modifier.padding(6.dp).size(76.dp).clip(CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(digit, fontSize = 28.sp)
            if (letters.isNotEmpty()) Text(letters, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
