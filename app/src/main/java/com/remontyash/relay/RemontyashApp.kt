package com.remontyash.relay

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.system.Os
import com.github.kr328.clash.core.CitrusEngine
import com.remontyash.relay.vpn.GeoDatabaseManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RemontyashApp : Application() {
    private val appScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        // Tune Go runtime memory footprint before libclash.so initializes.
        runCatching {
            val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            val lowRam = am?.isLowRamDevice == true
            Os.setenv("GOGC", "50", true)
            Os.setenv("GOMEMLIMIT", if (lowRam) "48MiB" else "80MiB", true)
        }
        // Load native core & compact .mrs rules off the main thread for instant cold start.
        appScope.launch {
            runCatching { GeoDatabaseManager.ensureBundledGeoDatabases(this@RemontyashApp) }
            runCatching { CitrusEngine.init(this@RemontyashApp) }
            coreReady.complete(Unit)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching { System.gc() }
        }
    }

    companion object {
        val coreReady = CompletableDeferred<Unit>()
    }
}
