package com.feverdraem.keywordalert

import android.app.Notification
import android.os.Bundle

object KeywordMatcher {

    /**
     * Pulls the readable text out of a notification. Chat apps usually stack several
     * messages into one notification, so each message is returned separately.
     */
    fun extractCandidates(n: Notification): List<String> {
        val e = n.extras ?: return emptyList()
        val title = e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: e.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: ""

        // Messaging-style notifications (most chat apps)
        @Suppress("DEPRECATION")
        val messages = e.getParcelableArray(Notification.EXTRA_MESSAGES)
        if (!messages.isNullOrEmpty()) {
            return messages.mapNotNull { p ->
                val b = p as? Bundle ?: return@mapNotNull null
                val text = b.getCharSequence("text")?.toString() ?: return@mapNotNull null
                val sender = b.getCharSequence("sender")?.toString()
                listOfNotNull(title.ifBlank { null }, sender, text).joinToString(": ")
            }
        }

        // Inbox-style (a list of lines)
        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!lines.isNullOrEmpty()) {
            return lines.map { listOf(title, it.toString()).filter { s -> s.isNotBlank() }.joinToString(": ") }
        }

        // Plain notification
        val parts = listOfNotNull(
            title,
            e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: e.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
        ).filter { it.isNotBlank() }
        return if (parts.isEmpty()) emptyList() else listOf(parts.joinToString(": "))
    }

    /**
     * Returns the first keyword found in [text], or null.
     * Matches whole words only and ignores upper/lower case, so "VTO" matches "vto offered"
     * but not "PIVTOT".
     */
    fun findKeyword(text: String, keywords: List<String>): String? =
        keywords.firstOrNull { kw ->
            Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(kw) + "(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)
        }
}
