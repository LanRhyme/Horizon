package top.lanrhyme.horizon

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.*
import mozilla.components.concept.base.crash.Breadcrumb
import mozilla.components.concept.base.crash.CrashReporting
import mozilla.components.lib.fetch.httpurlconnection.HttpURLConnectionClient
import mozilla.components.support.AppServicesInitializer
import mozilla.components.support.rusthttp.RustHttpConfig

class HorizonApp : Application() {
    lateinit var sync: FirefoxSync
        private set

    override fun onCreate() {
        super.onCreate()
        // WorkManager may launch the main process without creating a browser activity.
        val process = if (Build.VERSION.SDK_INT >= 28) getProcessName() else
            getSystemService(ActivityManager::class.java).runningAppProcesses
                ?.firstOrNull { it.pid == Process.myPid() }?.processName
        if (process != packageName) return
        AppServicesInitializer.init(AppServicesInitializer.Config(LocalErrors))
        RustHttpConfig.setClient(lazy { HttpURLConnectionClient() })
        sync = FirefoxSync(this)
    }

    fun message(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}

internal object LocalErrors : CrashReporting {
    override fun submitCaughtException(throwable: Throwable): Job {
        // Exceptions from the account and history stores may contain personal data.
        Log.w("Horizon", "Mozilla component error: ${throwable.javaClass.simpleName}")
        return Job().apply { complete() }
    }
    override fun recordCrashBreadcrumb(breadcrumb: Breadcrumb) = Unit
}
