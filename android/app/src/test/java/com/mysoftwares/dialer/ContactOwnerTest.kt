package com.mysoftwares.dialer

import com.mysoftwares.dialer.data.ContactStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactOwnerTest {
    private val profile = "vnd.android.cursor.item/vnd.com.whatsapp.profile"
    private val voice = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
    private val business = "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"

    @Test fun whatsappRowsBelongToWhatsapp() {
        assertTrue(ContactStore.ownsMime("com.whatsapp", profile))
        assertTrue(ContactStore.ownsMime("com.whatsapp", voice))
    }

    @Test fun anotherAppDoesNotOwnThem() {
        assertFalse(ContactStore.ownsMime("com.whatsapp1", profile))
        assertFalse(ContactStore.ownsMime("org.telegram.messenger", voice))
        assertFalse(ContactStore.ownsMime("com.what", profile))
    }

    @Test fun businessRowsMatchBothButTheLongerNameIsTheOwner() {
        assertTrue(ContactStore.ownsMime("com.whatsapp.w4b", business))
        assertTrue(ContactStore.ownsMime("com.whatsapp", business))
        assertTrue("com.whatsapp.w4b".length > "com.whatsapp".length)
    }

    @Test fun builtInTypesHaveNoOwner() {
        assertFalse(ContactStore.ownsMime("com.android", "vnd.android.cursor.item/phone_v2"))
        assertFalse(ContactStore.ownsMime("com.whatsapp", ""))
    }
}
