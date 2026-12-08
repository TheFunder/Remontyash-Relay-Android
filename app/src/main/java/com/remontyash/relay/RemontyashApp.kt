package com.remontyash.relay

import android.app.Application
import com.github.kr328.clash.core.CitrusEngine
import com.remontyash.relay.vpn.GeoDatabaseManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RemontyashApp : Application() {
    private val appScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        runCatching {
            CitrusEngine.init(this)
        }
        appScope.launch {
            GeoDatabaseManager.ensureBundledGeoDatabases(this@RemontyashApp)
        }
    }
}
