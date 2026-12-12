package com.mysoftwares.dialer.update

/** Turns GitHub's auto-generated release body (markdown) into short plain "What's new" text. */
object ReleaseNotes {
    private val byUser = Regex("""\s+by\s+@[\w\[\]-]+(\s+in\s+https?://\S+)?""")
    private val trailingUrl = Regex("""\s+in\s+https?://\S+""")
    private val link = Regex("""\[([^\]]+)]\([^)]*\)""")
    private val bareUrl = Regex("""https?://\S+""")
    private val header = Regex("""^#{1,6}\s*""")
    private val bullet = Regex("""^[-*+]\s+""")

    fun clean(body: String): String {
        val out = ArrayList<String>()
        for (raw in body.lines()) {
            var l = raw.trim()
            if (l.isEmpty()) {
                if (out.isNotEmpty() && out.last().isNotEmpty()) out += ""
                continue
            }
            if (l.startsWith("**Full Changelog**", ignoreCase = true) || l.startsWith("Full Changelog", ignoreCase = true)) continue
            l = header.replace(l, "")
            l = bullet.replace(l, "\u2022 ")
            l = l.replace("**", "").replace("__", "").replace("`", "")
            l = link.replace(l, "$1")
            l = byUser.replace(l, "")
            l = trailingUrl.replace(l, "")
            l = bareUrl.replace(l, "").trim()
            if (l.isEmpty() || l == "\u2022") continue
            out += l
        }
        while (out.isNotEmpty() && out.last().isEmpty()) out.removeAt(out.size - 1)
        return out.joinToString("\n")
    }
}
