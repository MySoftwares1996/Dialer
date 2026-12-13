package com.mysoftwares.dialer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.facebook.react.ReactActivity
import com.facebook.react.ReactActivityDelegate
import com.facebook.react.defaults.DefaultReactActivityDelegate
import com.mysoftwares.dialer.bridge.BridgeEvents

class MainActivity : ReactActivity() {

    override fun onResume() {
        super.onResume()
        com.mysoftwares.dialer.diag.StallWatch.start()
    }

    override fun onPause() {
        com.mysoftwares.dialer.diag.StallWatch.stop()
        super.onPause()
    }


    override fun getMainComponentName(): String = "Dialer"

    override fun createReactActivityDelegate(): ReactActivityDelegate =
        object : DefaultReactActivityDelegate(this, mainComponentName, false) {
            override fun getLaunchOptions(): Bundle = launchBundle(intent)
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        BridgeEvents.emit("newIntent", launchBundle(intent).let { b ->
            org.json.JSONObject().put("dial", b.getString("dial")).put("tab", if (b.containsKey("tab")) b.getInt("tab") else -1).toString()
        })
    }

    /** tel: links / ACTION_DIAL and "open a tab" extras (e.g. from notifications) become JS props. */
    private fun launchBundle(intent: Intent?): Bundle = Bundle().apply {
        intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let { putString("dial", Uri.decode(it)) }
        if (intent?.hasExtra(EXTRA_TAB) == true) putInt("tab", intent.getIntExtra(EXTRA_TAB, -1))
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_FAVOURITES = 0
        const val TAB_RECENTS = 1
        const val TAB_CONTACTS = 2
        const val TAB_KEYPAD = 3
        const val TAB_SETTINGS = 4
        const val TAB_BLOCKED = 5
    }
}
