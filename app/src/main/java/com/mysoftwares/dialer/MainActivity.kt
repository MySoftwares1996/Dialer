package com.mysoftwares.dialer

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.Uri
import com.mysoftwares.dialer.ui.DialerRoot
import com.mysoftwares.dialer.ui.DialerTheme

class MainActivity : ComponentActivity() {
    private var dialNumber by mutableStateOf("")
    private var tabNonce by mutableIntStateOf(0)
    private var requestedTab by mutableIntStateOf(TAB_RECENTS)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            DialerTheme {
                DialerRoot(
                    dialNumber = dialNumber,
                    onDialNumberChange = { dialNumber = it },
                    requestedTab = requestedTab,
                    tabNonce = tabNonce,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    /** Handles ACTION_DIAL/VIEW tel: links and "open settings" from the update notification. */
    private fun handle(intent: Intent?) {
        intent ?: return
        intent.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let {
            dialNumber = Uri.decode(it)
            requestedTab = TAB_KEYPAD
        }
        if (intent.hasExtra(EXTRA_TAB)) requestedTab = intent.getIntExtra(EXTRA_TAB, TAB_RECENTS)
        tabNonce++ // re-apply even if the requested tab is unchanged
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_FAVOURITES = 0
        const val TAB_RECENTS = 1
        const val TAB_CONTACTS = 2
        const val TAB_KEYPAD = 3
        const val TAB_SETTINGS = 4 // opened from the header gear, not the bottom bar
        const val TAB_BLOCKED = 5 // opened from Settings
    }
}
