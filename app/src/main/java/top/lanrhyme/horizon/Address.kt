package top.lanrhyme.horizon

import java.net.URI
import java.net.URLEncoder

enum class Engine(val label: String, private val base: String) {
    Bing("必应", "https://www.bing.com/search?q="),
    Google("Google", "https://www.google.com/search?q="),
    Baidu("百度", "https://www.baidu.com/s?wd="),
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q="),
    Custom("自定义", "");

    fun resolve(input: String, template: String = ""): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val explicit = text.startsWith("https://", true) || text.startsWith("http://", true)
        val candidate = if (explicit) text else "https://$text"
        val uri = runCatching { URI(candidate) }.getOrNull()
        val host = uri?.rawAuthority?.substringBefore(':').orEmpty()
        if (uri != null && uri.userInfo == null &&
            (host.contains('.') || host == "localhost" || uri.host?.startsWith("[") == true ||
                (explicit && host.isNotEmpty()))) return candidate
        if (explicit || Regex("^[a-zA-Z][\\w+.-]*:").containsMatchIn(text)) return null
        val encoded = URLEncoder.encode(text, "UTF-8")
        if (this == Custom) return template.takeIf(::validSearchTemplate)?.replace("%s", encoded)
        return base + encoded
    }
}

// A search term may only replace a path or query value, never part of the origin.
internal fun validSearchTemplate(template: String): Boolean {
    if (template.length > 2048 || "%s" !in template || template.indexOf("%s") != template.lastIndexOf("%s")) return false
    val parsed = runCatching { URI(template.replace("%s", "term")) }.getOrNull() ?: return false
    if (!parsed.scheme.equals("https", true) || parsed.host.isNullOrBlank() || parsed.rawUserInfo != null ||
        parsed.rawFragment != null || parsed.port == 0 || parsed.port > 65535) return false
    return template.indexOf("%s") >= "https://".length + parsed.rawAuthority.length
}

internal object AccountOrigin {
    fun trusted(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme == "https" && uri.host == "accounts.firefox.com" &&
            uri.rawUserInfo == null && uri.port in listOf(-1, 443)
    }.getOrDefault(false)
}

// Earlier builds could restore Firefox OAuth pages as ordinary tabs.
internal fun String.isAccountFlow(): Boolean {
    if (!startsWith("https://accounts.firefox.com/", true) &&
        !startsWith("https://accounts.firefox.com:443/", true)) return false
    val path = substringAfter("://").substringAfter('/').substringBefore('?').substringBefore('#')
    return path.trimEnd('/') == "authorization" || path.startsWith("oauth/success/")
}

// Saved links are always navigable web addresses, never search terms or login redirects.
internal fun String.canSavePage(): Boolean {
    if (length > 8192 || webUrl().isEmpty() || isAccountFlow()) return false
    val uri = runCatching { URI(this) }.getOrNull() ?: return false
    val authority = uri.rawAuthority ?: return false
    if ('@' in authority || '%' in authority || uri.port == 0 || uri.port > 65535) return false
    if (authority.startsWith("[")) return uri.host != null
    val host = authority.substringBefore(':')
    if (host.isBlank() || host.trim('.').isEmpty()) return false
    return ':' !in authority || authority.substringAfter(':').toIntOrNull() in 1..65535
}

// Only normalize an empty root path. Path slashes, query values and fragments can be significant.
internal fun String.pageKey(): String {
    if (webUrl().isEmpty()) return this
    val start = indexOf("://") + 3
    val end = indexOfAny(charArrayOf('/', '?', '#'), start).let { if (it == -1) length else it }
    val suffix = substring(end)
    return substring(0, end).lowercase() + if (suffix.startsWith('/')) suffix else "/$suffix"
}

internal fun shortcutAddress(input: String): String? {
    val text = input.trim()
    if (text.isEmpty()) return null
    val candidate = if (text.webUrl().isNotEmpty()) text else "https://$text"
    return candidate.takeIf { it.canSavePage() && Engine.Bing.resolve(text) == it }
}
