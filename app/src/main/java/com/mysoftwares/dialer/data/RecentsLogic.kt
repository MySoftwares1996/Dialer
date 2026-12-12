package com.mysoftwares.dialer.data

import com.mysoftwares.dialer.DialUtils

class CallGroup(val latest: CallEntry, val count: Int)

/** Same caller if the numbers match; calls with no number (private/unknown) are never merged. */
fun sameCaller(a: CallEntry, b: CallEntry, sameNumber: (String, String) -> Boolean = DialUtils::sameNumber): Boolean =
    if (DialUtils.isBlankNumber(a.number) || DialUtils.isBlankNumber(b.number)) a.id == b.id
    else sameNumber(a.number, b.number)

/** Collapses consecutive calls from the same caller ("Deepika (3)"). */
fun groupCalls(list: List<CallEntry>, sameNumber: (String, String) -> Boolean = DialUtils::sameNumber): List<CallGroup> {
    val out = ArrayList<CallGroup>()
    var i = 0
    while (i < list.size) {
        var j = i + 1
        while (j < list.size && sameCaller(list[i], list[j], sameNumber)) j++
        out += CallGroup(list[i], j - i)
        i = j
    }
    return out
}
