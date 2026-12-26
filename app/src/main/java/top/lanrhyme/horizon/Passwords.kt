package top.lanrhyme.horizon

import androidx.core.content.edit
import android.content.Context
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import mozilla.components.concept.storage.LoginEntry
import mozilla.components.lib.dataprotect.SecureAbove22Preferences
import mozilla.components.service.sync.logins.SyncableLoginsStorage
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult

data class LoginSummary(val guid: String, val origin: String, val username: String)

class Passwords(private val app: HorizonApp, private val scope: CoroutineScope) : Autocomplete.StorageDelegate {
    val database by lazy {
        SyncableLoginsStorage(app, lazy { SecureAbove22Preferences(app, "horizon_logins", crashReporting = LocalErrors) })
    }
    private val prefs = app.getSharedPreferences("horizon_passwords", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(prefs.getBoolean("enabled", true))
        private set
    var entries by mutableStateOf<List<LoginSummary>>(emptyList())
        private set

    fun toggle(value: Boolean) {
        enabled = value
        prefs.edit { putBoolean("enabled", value) }
    }

    private fun perform(task: suspend () -> Unit) = scope.launch {
        try {
            task()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocalErrors.submitCaughtException(e)
            app.message("无法访问密码存储")
        }
    }

    fun refresh() = perform {
        entries = database.list().map { LoginSummary(it.guid, it.origin, it.username) }.sortedBy { it.origin }
    }

    fun delete(entry: LoginSummary) = perform {
        if (!database.delete(entry.guid)) app.message("未删除登录信息")
        refresh()
    }

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        val result = GeckoResult<Array<Autocomplete.LoginEntry>>()
        scope.launch {
            val items = if (!enabled || app.sync.login != null) emptyList() else try {
                database.getByBaseDomain(domain)
            } catch (_: Exception) {
                emptyList()
            }
            result.complete(items.filter { it.origin.startsWith("https://") }.map {
                Autocomplete.LoginEntry.Builder().guid(it.guid).origin(it.origin)
                    .formActionOrigin(it.formActionOrigin).httpRealm(it.httpRealm)
                    .username(it.username).password(it.password).build()
            }.toTypedArray())
        }
        return result
    }

    override fun onLoginSave(login: Autocomplete.LoginEntry) {
        if (!enabled || !login.origin.startsWith("https://") || login.password.isBlank()) return
        perform {
            database.addOrUpdate(LoginEntry(
                origin = login.origin,
                formActionOrigin = if (login.httpRealm == null) login.formActionOrigin ?: login.origin else null,
                httpRealm = login.httpRealm, username = login.username, password = login.password
            ))
            app.message("已保存登录信息")
        }
    }

    override fun onLoginUsed(login: Autocomplete.LoginEntry, usedFields: Int) {
        login.guid?.let { perform { database.touch(it) } }
    }
}
