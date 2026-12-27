package top.lanrhyme.horizon

import android.content.ClipboardManager

internal enum class SuggestionSource(val label: String) {
    Bookmark("书签"), Reading("稍后读"), History("历史")
}

internal data class Suggestion(val link: Link, val source: SuggestionSource)

// Match locally and let an open tab win over a saved copy. Never suggest a
// private visit or reveal the reading list in a private search.
internal fun localSuggestions(
    query: String, open: Set<String>, privateMode: Boolean,
    bookmarks: List<Link>, later: List<ReadingItem>, history: List<Link>,
): List<Suggestion> {
    val result = mutableListOf<Suggestion>()
    val seen = open.toMutableSet()
    fun add(link: Link, source: SuggestionSource) {
        if (link.matches(query) && !link.url.isAccountFlow() && seen.add(link.url.pageKey())) {
            result.add(Suggestion(link, source))
        }
    }
    for (link in bookmarks) {
        add(link, SuggestionSource.Bookmark)
        if (result.size == 12) return result
    }
    if (!privateMode) {
        if (query.isNotBlank()) for (entry in later) {
            add(entry.link, SuggestionSource.Reading)
            if (result.size == 12) return result
        }
        for (link in history) {
            add(link, SuggestionSource.History)
            if (result.size == 12) break
        }
    }
    return result
}

// Called only by the paste button. Never use coerceToText, which can resolve a content URI.
internal fun Browser.pasteAddress(edit: (String) -> Unit) {
    val clipboard = getApplication<HorizonApp>().getSystemService(ClipboardManager::class.java)
    val text = runCatching { clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim() }.getOrNull()
    if (text.isNullOrBlank()) return message("剪贴板里没有可粘贴的文字")
    if (text.length > 8192) return message("剪贴板内容过长")
    val address = shortcutAddress(text)
    if (address != null) navigate(address) else edit(text)
}

// Preserve the original ordering, escapes, fragment and all functional parameters.
// Offer this as a separate command so the original link always remains available.
internal fun cleanLink(url: String): String? {
    if (!url.canSavePage()) return null
    val base = url.substringBefore('#')
    if ('?' !in base) return null
    val parts = base.substringAfter('?').split('&')
    val kept = parts.filter { part ->
        val key = part.substringBefore('=').lowercase()
        if (key in setOf("signature", "sig", "x-amz-signature", "x-goog-signature")) return null
        !key.startsWith("utm_") && key !in setOf("fbclid", "gclid", "msclkid", "dclid", "igshid", "mc_cid", "mc_eid")
    }
    if (kept.size == parts.size) return null
    val remaining = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    return base.substringBefore('?') + remaining + url.substring(base.length)
}
