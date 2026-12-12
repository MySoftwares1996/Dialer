package com.mysoftwares.dialer.data

import com.mysoftwares.dialer.DialUtils

/** Fast number -> contact lookup (bucketed by the last digits, confirmed with a locale-aware compare). */
class ContactIndex(contacts: List<ContactEntry>) {
    private val buckets: Map<String, List<ContactEntry>> =
        contacts.groupBy { bucket(it.number) }.filterKeys { it.isNotEmpty() }

    fun find(number: String): ContactEntry? {
        val b = bucket(number)
        if (b.isEmpty()) return null
        return buckets[b]?.firstOrNull { DialUtils.sameNumber(it.number, number) }
    }

    private fun bucket(n: String) = DialUtils.digitsOnly(n).filter(Char::isDigit).takeLast(7)
}
