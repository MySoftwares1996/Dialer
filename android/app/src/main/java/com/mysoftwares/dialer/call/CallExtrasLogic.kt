package com.mysoftwares.dialer.call

/** The decisions behind the call pill, pop-up, announcer and auto-answer. Pure, so they are unit tested. */
object CallExtrasLogic {
    val DEFAULT_REPLIES = listOf("Can't talk now. I'll call you back.", "I'm on my way.", "I'm in a meeting.", "Call me later?")
    const val MAX_REPLIES = 6
    const val MAX_REPLY_LENGTH = 160

    /** One reply per line. Blank lines are dropped; nothing usable means the defaults. */
    fun parseReplies(raw: String?): List<String> {
        val list = raw.orEmpty().lines().map { it.trim().take(MAX_REPLY_LENGTH) }.filter { it.isNotEmpty() }.take(MAX_REPLIES)
        return list.ifEmpty { DEFAULT_REPLIES }
    }

    /** What the phone says when it rings. Digits are spoken one by one so "98765" is not "ninety-eight thousand". */
    fun announceText(name: String?, number: String): String {
        if (!name.isNullOrBlank()) return "Call from $name"
        val digits = number.filter { it.isDigit() }
        return if (digits.isEmpty()) "Call from a private number" else "Call from " + digits.toList().joinToString(" ")
    }

    /** mode: 0 off, 1 only with headphones or Bluetooth, 2 always. */
    fun shouldAnnounce(mode: Int, headphones: Boolean) = mode == 2 || (mode == 1 && headphones)

    /** Auto-answer waits [seconds] and only ever runs with headphones, Bluetooth or a car connected. */
    fun shouldAutoAnswer(seconds: Int, headphones: Boolean) = seconds > 0 && headphones

    /** AudioDeviceInfo types of wired and wireless headsets, headphones, hearing aids and USB headsets. */
    private val HEADSET_TYPES = setOf(3, 4, 7, 8, 11, 22, 23, 26, 27, 30, 31)
    // 3 wired headset, 4 wired headphones, 7 bluetooth sco, 8 bluetooth a2dp, 11 usb device, 22 usb headset,
    // 23 hearing aid, 26 ble headset, 27 ble speaker, 30 ble broadcast, 31 ble headset (newer)
    fun isHeadsetType(type: Int) = type in HEADSET_TYPES

    /** The incoming pop-up only appears while you are using the phone: unlocked, screen on, call screen not already showing. */
    fun popupWanted(pref: Boolean, canDraw: Boolean, screenShowing: Boolean, locked: Boolean, interactive: Boolean) =
        pref && canDraw && !screenShowing && !locked && interactive

    /** The pill shows during a call, when you are somewhere other than the call screen. */
    fun pillWanted(pref: Boolean, canDraw: Boolean, screenShowing: Boolean, locked: Boolean, interactive: Boolean) =
        pref && canDraw && !screenShowing && !locked && interactive
}
