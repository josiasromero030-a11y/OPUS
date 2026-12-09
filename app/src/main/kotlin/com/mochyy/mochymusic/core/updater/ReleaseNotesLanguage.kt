package com.mochyy.mochymusic.core.updater

import java.util.Locale

private val languageHeading = Regex("""^ {0,3}##[ \t]+(English|Español)(?:[ \t]+#+)?[ \t]*$""", RegexOption.IGNORE_CASE)
private val versionCodeComment = Regex("""^<!-- opus-version-code: [0-9]+ -->[ \t]*\r?$""", RegexOption.MULTILINE)
private val codeFence = Regex("""^ {0,3}(`{3,}|~{3,})(.*)$""")
private const val WORKFLOW_CREDIT =
    "OPUS deriva de [Mochy Music, de realidkroo](https://github.com/realidkroo/mochy-music), bajo GPL-3.0."

internal fun withoutReleaseCodeComment(markdown: String): String = versionCodeComment.replace(markdown, "").trim()

/** Select at presentation time so the catalog and its cache are independent of the UI language. */
internal fun localizedReleaseNotes(markdown: String, locale: Locale): String {
    val clean = withoutReleaseCodeComment(markdown)
    val lines = clean.lines()
    val headings = mutableListOf<Pair<Int, String>>()
    var openFence: String? = null
    for ((index, line) in lines.withIndex()) {
        val fence = codeFence.matchEntire(line)
        if (fence != null) {
            val markers = fence.groupValues[1]
            if (openFence == null) {
                openFence = markers
            } else if (markers.first() == openFence.first() && markers.length >= openFence.length &&
                fence.groupValues[2].isBlank()
            ) {
                openFence = null
            }
            continue
        }
        if (openFence == null) languageHeading.matchEntire(line)?.let { headings += index to it.groupValues[1] }
    }
    if (headings.isEmpty()) return clean

    fun section(index: Int): String {
        val end = headings.getOrNull(index + 1)?.first ?: lines.size
        val content = lines.subList(headings[index].first + 1, end).joinToString("\n").trim()
        val withoutSeparator = if (end < lines.size) content.removeSuffix("\n---").trimEnd() else content
        return if (withoutSeparator.endsWith(WORKFLOW_CREDIT) &&
            withoutSeparator.removeSuffix(WORKFLOW_CREDIT).contains("github.com/realidkroo/mochy-music", ignoreCase = true)
        ) withoutSeparator.removeSuffix(WORKFLOW_CREDIT).trimEnd() else withoutSeparator
    }

    val english = headings.indexOfFirst { it.second.equals("English", ignoreCase = true) }
    val spanish = headings.indexOfFirst { it.second.equals("Español", ignoreCase = true) }
    val preferred = if (locale.language == "es") spanish else english
    return sequenceOf(preferred, english, spanish).filter { it >= 0 }.distinct()
        .map(::section).firstOrNull(String::isNotBlank).orEmpty()
}
