package com.mysoftwares.dialer

import com.mysoftwares.dialer.data.ContactStore
import org.junit.Assert.assertEquals
import org.junit.Test

class ContactOwnerTest {
    @Test fun whatsappRowsBelongToWhatsapp() {
        assertEquals("com.whatsapp", ContactStore.ownerPackage("vnd.android.cursor.item/vnd.com.whatsapp.profile"))
        assertEquals("com.whatsapp", ContactStore.ownerPackage("vnd.android.cursor.item/vnd.com.whatsapp.voip.call"))
    }

    @Test fun businessAppIsNotMixedUpWithTheNormalOne() {
        assertEquals("com.whatsapp.w4b", ContactStore.ownerPackage("vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile"))
    }

    @Test fun builtInTypesHaveNoOwner() {
        assertEquals("", ContactStore.ownerPackage("vnd.android.cursor.item/phone_v2"))
        assertEquals("", ContactStore.ownerPackage(""))
    }
}
