package com.github.kr328.clash.core.bridge

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import kotlinx.coroutines.CompletableDeferred
import java.io.File

@Keep
object Bridge {
    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val ctx = context.applicationContext
            appContext = ctx

            System.loadLibrary("bridge")

            runCatching {
                ParcelFileDescriptor.open(
                    File(ctx.packageCodePath),
                    ParcelFileDescriptor.MODE_READ_ONLY
                ).detachFd()
            }

            val home = ctx.filesDir.resolve("clash").apply { mkdirs() }.absolutePath
            val versionName = runCatching {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "2.1.0"
            }.getOrDefault("2.1.0")
            val sdkVersion = Build.VERSION.SDK_INT
            val debuggable = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

            nativeInit(home, versionName, sdkVersion, debuggable)
            initialized = true
        }
    }

    internal fun requireContext(): Context =
        appContext ?: error("Bridge.init(context) must be called before using Citrus core")

    external fun nativeReset()
    external fun nativeForceGc()
    external fun nativeUpdateGeoDatabases(): String?
    external fun nativeSuspend(suspend: Boolean)
    external fun nativeQueryTunnelState(): String
    external fun nativeQueryTrafficNow(): Long
    external fun nativeQueryTrafficTotal(): Long
    external fun nativeNotifyDnsChanged(dnsList: String)
    external fun nativeNotifyTimeZoneChanged(name: String, offset: Int)
    external fun nativeNotifyInstalledAppChanged(uidList: String)
    external fun nativeStartTun(
        fd: Int,
        stack: String,
        gateway: String,
        portal: String,
        dns: String,
        cb: TunInterface
    )
    external fun nativeStopTun()
    external fun nativeStartHttp(listenAt: String): String?
    external fun nativeStopHttp()
    external fun nativeQueryGroupNames(excludeNotSelectable: Boolean): String
    external fun nativeQueryAllGroupNamesIncludingHidden(): String
    external fun nativeQueryGroup(name: String, sort: String): String?
    external fun nativeHealthCheck(completable: CompletableDeferred<Unit>, name: String)
    external fun nativeHealthCheckWithCallback(
        callback: ProxyDelayCallback,
        name: String,
        testUrl: String
    )
    external fun nativeHealthCheckProxyWithCallback(
        callback: ProxyDelayCallback,
        group: String,
        name: String,
        testUrl: String
    )
    external fun nativeHealthCheckAll()
    external fun nativeHealthCheckAutoGroups(completable: CompletableDeferred<Unit>)
    external fun nativePatchSelector(selector: String, name: String): Boolean
    external fun nativeFetchAndValid(
        completable: FetchCallback,
        path: String,
        url: String,
        force: Boolean,
        viaProxy: Boolean,
        subscriptionHeadersJson: String
    )
    external fun nativeFetchProvidersAndValid(
        completable: FetchCallback,
        path: String,
        force: Boolean,
        subscriptionHeadersJson: String
    )
    external fun nativeSetAgeSecretKey(key: String?)
    external fun nativeSetRealityPolicy(version: String?, mlkem: Int)
    external fun nativeGenX25519KeyPair(): String?
    external fun nativeGenHybridKeyPair(): String?
    external fun nativeVeritySecretKeys(secretKeys: String): Boolean
    external fun nativeToPublicKeys(secretKeys: String): String?
    external fun nativeVerityPublicKeys(publicKeys: String): Boolean
    external fun nativeLoad(completable: CompletableDeferred<Unit>, path: String)
    external fun nativeValidateProfile(completable: CompletableDeferred<Unit>, path: String)
    external fun nativeParseProfileSnapshot(path: String): String
    external fun nativeParseProfileSnapshotFromBytes(yaml: String): String
    external fun nativeResolveProxyGroupsFromBytes(yaml: String): String
    external fun nativeValidateProfileBytes(yaml: String): String?
    external fun nativeUrlTestProxyYaml(proxyYaml: String, testUrl: String): String
    external fun nativeApplyConfigScript(
        yaml: String,
        script: String,
        profileName: String
    ): String
    external fun nativeQueryProviders(): String
    external fun nativeQueryConnectionsSnapshot(): String
    external fun nativeCloseConnection(id: String): Boolean
    external fun nativeCloseAllConnections(): Int
    external fun nativeUpdateProvider(
        completable: CompletableDeferred<Unit>,
        type: String,
        name: String
    )
    external fun nativeReadOverride(slot: Int): String
    external fun nativeWriteOverride(slot: Int, content: String)
    external fun nativeClearOverride(slot: Int)
    external fun nativeQueryConfiguration(): String
    external fun nativeSubscribeLogcat(callback: LogcatInterface)
    external fun nativeCoreVersion(): String

    private external fun nativeInit(
        home: String,
        versionName: String,
        sdkVersion: Int,
        debug: Boolean
    )
}
