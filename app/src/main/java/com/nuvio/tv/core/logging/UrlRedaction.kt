package com.nuvio.tv.core.logging

private val plainUrl = Regex("""\b(https?|wss?|stremio)://([^\s"'<>]+)""", RegexOption.IGNORE_CASE)
private val encodedUrl = Regex("""\b(?:https?|wss?|stremio)%3A(?:%2F|/){2}[^\s"'<>&]+""", RegexOption.IGNORE_CASE)

/** Keeps the scheme and host of every URL in [text]. Path, query, fragment and login details can hold secrets. */
fun redactUrls(text: String): String {
    val withoutPlain = if ("://" in text) {
        plainUrl.replace(text) { match ->
            val rest = match.groupValues[2]
            val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
            val host = authority.substringAfterLast('@')
            val suffix = if (rest.length > authority.length) "/…" else ""
            "${match.groupValues[1]}://$host$suffix"
        }
    } else {
        text
    }
    return if (withoutPlain.contains("%3A", ignoreCase = true)) encodedUrl.replace(withoutPlain, "<url>") else withoutPlain
}
