package top.lanrhyme.horizon

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession
import kotlin.coroutines.resume

/** In-memory only. SessionState may include history, form values and scroll offsets. */
internal class TabMemory {
    // SessionState is Gecko's live history object. The UI only needs to track its availability.
    var hasSnapshot by mutableStateOf(false)
        private set
    var state: GeckoSession.SessionState? = null
        set(value) {
            field = value
            hasSnapshot = value != null
        }
    private var media by mutableStateOf(false)
    private var recording by mutableStateOf(false)
    val busy get() = media || recording
    var backgroundSince = 0L
        private set

    fun backgrounded() {
        backgroundSince = SystemClock.elapsedRealtime()
    }

    fun clear() {
        state = null
        media = false
        recording = false
    }

    fun observe(session: GeckoSession) {
        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) { media = true }
            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) { media = true }
            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                media = false
                backgrounded()
            }
        }
        session.mediaDelegate = object : GeckoSession.MediaDelegate {
            override fun onRecordingStatusChanged(
                session: GeckoSession, devices: Array<out GeckoSession.MediaDelegate.RecordingDevice>
            ) {
                recording = devices.isNotEmpty()
                backgrounded()
            }
        }
    }

    // Never restore a stale snapshot from before a redirect or a same-document navigation.
    fun snapshot(url: String): GeckoSession.SessionState? {
        val saved = state ?: return null
        return runCatching {
            if (saved[saved.currentIndex].uri == url) GeckoSession.SessionState(saved) else null
        }.getOrNull()
    }
}

/** Missing or slow form checks fail closed. Gecko callbacks run on the main thread here. */
internal suspend fun GeckoSession.hasNoFormData(): Boolean = withTimeoutOrNull(2_000) {
    suspendCancellableCoroutine<Boolean> { continuation ->
        try {
            containsFormData().accept({ value -> continuation.resume(value == false) }, { continuation.resume(false) })
        } catch (_: IllegalStateException) {
            continuation.resume(false)
        }
    }
} == true

internal fun Tab.isOther(current: Tab, split: Pair<Tab, Tab>?) =
    this !== current && this !== split?.first && this !== split?.second && !pinned

internal fun Tab.mayCloseAlongside(current: Tab, split: Pair<Tab, Tab>?) =
    isOther(current, split) && space == current.space && privateMode == current.privateMode

internal fun Tab.maySleep(current: Tab, split: Pair<Tab, Tab>?) =
    isOther(current, split) && !privateMode && !reading && !fullscreen && !memory.busy &&
        !error && progress == 100 && url.webUrl().isNotBlank() && !url.isAccountFlow()

// A pinned or visible tab wins. Otherwise keep the most recently used copy.
// Desktop and mobile layouts may contain different workflows at the same URL.
internal fun duplicateTabs(pages: List<Tab>, current: Tab, split: Pair<Tab, Tab>?): List<Tab> {
    val groups = pages.filter {
        it.space == current.space && it.privateMode == current.privateMode &&
            it.url.webUrl().isNotEmpty() && !it.url.isAccountFlow() && !it.error &&
            !it.loading && !it.reading && !it.sleeping && !it.fullscreen && !it.memory.busy
    }.groupBy { it.url.pageKey() to it.desktop }
    return groups.values.flatMap { copies ->
        val removable = copies.filter { it.mayCloseAlongside(current, split) }
        if (removable.size < copies.size) removable
        else removable - copies.maxBy { it.lastUsed }
    }
}
