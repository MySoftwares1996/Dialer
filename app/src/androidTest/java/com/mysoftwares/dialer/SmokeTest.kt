package com.mysoftwares.dialer

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Opens the real app on an emulator, visits every screen, and saves screenshots.
 * It cannot place real calls or send SMS (an emulator has no carrier), but it proves the app starts,
 * every tab renders, and the keypad / settings / blocked-numbers flows do not crash.
 */
class SmokeTest {
    @get:Rule(order = 0)
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG, Manifest.permission.READ_PHONE_STATE, Manifest.permission.POST_NOTIFICATIONS,
    )

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        rule.waitForIdle()
        val inst = InstrumentationRegistry.getInstrumentation()
        val bmp = inst.uiAutomation.takeScreenshot() ?: return
        val dir = File(inst.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun key(digit: String) = rule.onAllNodes(hasText(digit) and hasClickAction()).onFirst()

    @Test
    fun walkThroughEveryScreen() {
        rule.waitForIdle()
        shot("01-start")

        for ((i, tab) in listOf("Favourites", "Recents", "Contacts", "Keypad").withIndex()) {
            rule.onNodeWithContentDescription(tab).performClick()
            shot("0${i + 2}-$tab")
        }

        // Keypad: type digits, long-press 0 (adds "+"), the call button becomes enabled.
        key("5").performClick()
        key("5").performClick()
        key("5").performClick()
        key("0").performTouchInput { longClick() }
        rule.onNodeWithContentDescription("Call").assertIsEnabled()
        shot("06-keypad-typed")

        rule.onNodeWithContentDescription("Settings").performClick()
        rule.onNodeWithText("Default phone app").assertExists()
        shot("07-settings")

        rule.onNodeWithText("Manage blocked numbers").performScrollTo().performClick()
        rule.onNodeWithText("Calls from these numbers are rejected automatically.").assertExists()
        shot("08-blocked-numbers")
    }
}
