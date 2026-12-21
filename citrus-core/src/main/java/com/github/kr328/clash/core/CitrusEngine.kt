package com.github.kr328.clash.core

import android.content.Context
import com.github.kr328.clash.core.bridge.Bridge
import com.github.kr328.clash.core.bridge.ClashException
import com.github.kr328.clash.core.bridge.LogcatInterface
import com.github.kr328.clash.core.bridge.ProxyDelayCallback
import com.github.kr328.clash.core.bridge.TunInterface
import com.github.kr328.clash.core.model.ConnectionsSnapshot
import com.github.kr328.clash.core.model.LogMessage
import com.github.kr328.clash.core.model.ProxyGroup
import com.github.kr328.clash.core.model.ProxySort
import com.github.kr328.clash.core.model.TrafficDecoder
import com.github.kr328.clash.core.model.TrafficSample
import com.github.kr328.clash.core.model.UrlTestResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress

object CitrusEngine {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun init(context: Context) {
        Bridge.init(context)
    }

    fun coreVersion(): String = runCatching {
        Bridge.nativeCoreVersion().trim()
    }.getOrDefault("Citrus")

    fun reset() {
        runCatching { Bridge.nativeReset() }
    }

    fun forceGc() {
        runCatching { Bridge.nativeForceGc() }
    }

    fun suspendCore(suspended: Boolean) {
        runCatching { Bridge.nativeSuspend(suspended) }
    }

    fun clearOverrides() {
        runCatching {
            Bridge.nativeClearOverride(0)
            Bridge.nativeClearOverride(1)
        }
    }

    suspend fun loadProfileDir(profileDir: File) {
        clearOverrides()
        val deferred = CompletableDeferred<Unit>()
        Bridge.nativeLoad(deferred, profileDir.absolutePath)
        deferred.await()
    }

    fun validateYaml(yaml: String): String? =
        Bridge.nativeValidateProfileBytes(yaml)?.takeIf { it.isNotBlank() }

    fun startTun(
        fd: Int,
        stack: String,
        gateway: String,
        portal: String,
        dns: String,
        markSocket: (Int) -> Boolean,
        querySocketUid: (protocol: Int, source: InetSocketAddress, target: InetSocketAddress) -> Int,
    ) {
        Bridge.nativeStartTun(
            fd = fd,
            stack = stack,
            gateway = gateway,
            portal = portal,
            dns = dns,
            cb = object : TunInterface {
                override fun markSocket(fd: Int) {
                    markSocket(fd)
                }

                override fun querySocketUid(protocol: Int, source: String, target: String): Int {
                    return runCatching {
                        querySocketUid(
                            protocol,
                            parseInetSocketAddress(source),
                            parseInetSocketAddress(target),
                        )
                    }.getOrDefault(-1)
                }
            }
        )
    }

    fun stopTun() {
        runCatching { Bridge.nativeStopTun() }
    }

    fun startHttp(listenAt: String): String? = runCatching {
        Bridge.nativeStartHttp(listenAt)
    }.getOrNull()

    fun stopHttp() {
        runCatching { Bridge.nativeStopHttp() }
    }

    fun queryTrafficNow(): TrafficSample =
        TrafficDecoder.decodePackedPair(Bridge.nativeQueryTrafficNow())

    fun queryTrafficTotal(): TrafficSample =
        TrafficDecoder.decodePackedPair(Bridge.nativeQueryTrafficTotal())

    fun queryConnectionsSnapshot(): ConnectionsSnapshot = runCatching {
        val raw = Bridge.nativeQueryConnectionsSnapshot()
        if (raw.isBlank()) ConnectionsSnapshot()
        else json.decodeFromString(ConnectionsSnapshot.serializer(), raw)
    }.getOrDefault(ConnectionsSnapshot())

    fun closeConnection(id: String): Boolean = runCatching {
        Bridge.nativeCloseConnection(id)
    }.getOrDefault(false)

    fun closeAllConnections(): Int = runCatching {
        Bridge.nativeCloseAllConnections()
    }.getOrDefault(0)

    fun patchSelector(selector: String, name: String): Boolean = runCatching {
        Bridge.nativePatchSelector(selector, name)
    }.getOrDefault(false)

    fun queryGroup(name: String, sort: ProxySort = ProxySort.Default): ProxyGroup? = runCatching {
        val raw = Bridge.nativeQueryGroup(name, sort.name) ?: return@runCatching null
        json.decodeFromString(ProxyGroup.serializer(), raw)
    }.getOrNull()

    suspend fun healthCheckProxy(
        group: String,
        proxyName: String,
        testUrl: String = "https://www.gstatic.com/generate_204",
    ): Int? {
        val deferred = CompletableDeferred<Int?>()
        var reportedDelay: Int? = null
        Bridge.nativeHealthCheckProxyWithCallback(
            callback = object : ProxyDelayCallback {
                override fun report(proxyName: String, delayMs: Int, errMsg: String) {
                    reportedDelay = if (errMsg.isBlank() && delayMs > 0) delayMs else null
                }

                override fun complete(error: String?) {
                    if (!deferred.isCompleted) {
                        deferred.complete(if (error.isNullOrBlank()) reportedDelay else null)
                    }
                }
            },
            group = group,
            name = proxyName,
            testUrl = testUrl,
        )
        return deferred.await()
    }

    suspend fun healthCheckGroup(
        group: String,
        testUrl: String = "https://www.gstatic.com/generate_204",
        onProxyDelay: (proxyName: String, delayMs: Int?) -> Unit,
    ) {
        val deferred = CompletableDeferred<Unit>()
        Bridge.nativeHealthCheckWithCallback(
            callback = object : ProxyDelayCallback {
                override fun report(proxyName: String, delayMs: Int, errMsg: String) {
                    val clean = if (errMsg.isBlank() && delayMs > 0) delayMs else null
                    onProxyDelay(proxyName, clean)
                }

                override fun complete(error: String?) {
                    if (error != null) {
                        deferred.completeExceptionally(ClashException(error))
                    } else {
                        deferred.complete(Unit)
                    }
                }
            },
            name = group,
            testUrl = testUrl,
        )
        deferred.await()
    }

    fun urlTestProxyYaml(
        proxyYaml: String,
        testUrl: String = "https://www.gstatic.com/generate_204",
    ): UrlTestResult = runCatching {
        val raw = Bridge.nativeUrlTestProxyYaml(proxyYaml, testUrl)
        json.decodeFromString(UrlTestResult.serializer(), raw)
    }.getOrElse {
        UrlTestResult(delay = -1, error = it.message ?: "url-test failed")
    }

    fun updateGeoDatabasesCore(): String? = runCatching {
        Bridge.nativeUpdateGeoDatabases()?.takeIf { it.isNotBlank() }
    }.getOrElse { it.message ?: "updateGeoDatabases error" }

    fun notifyDnsChanged(dnsList: List<String>) {
        runCatching {
            Bridge.nativeNotifyDnsChanged(dnsList.toSet().joinToString(","))
        }
    }

    fun notifyInstalledAppsChanged(uids: List<Pair<Int, String>>) {
        runCatching {
            val uidList = uids.joinToString(",") { "${it.first}:${it.second}" }
            Bridge.nativeNotifyInstalledAppChanged(uidList)
        }
    }

    fun notifyTimeZoneChanged(name: String, offsetSeconds: Int) {
        runCatching {
            Bridge.nativeNotifyTimeZoneChanged(name, offsetSeconds)
        }
    }

    fun subscribeLogcat(): ReceiveChannel<LogMessage> {
        val channel = Channel<LogMessage>(64)
        Bridge.nativeSubscribeLogcat(object : LogcatInterface {
            override fun received(jsonPayload: String) {
                val parsed = runCatching {
                    json.decodeFromString(LogMessage.serializer(), jsonPayload)
                }.getOrNull() ?: return
                val result = channel.trySend(parsed)
                if (result.isClosed) {
                    throw CancellationException("Log channel closed")
                }
            }
        })
        return channel
    }

    private fun parseInetSocketAddress(raw: String): InetSocketAddress {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 264) { "Invalid socket address length" }
        val lastColon = trimmed.lastIndexOf(':')
        require(lastColon > 0) { "Invalid socket address: $raw" }
        val host = trimmed.substring(0, lastColon).trim('[', ']')
        require(host.isNotEmpty() && !host.any { it.isWhitespace() || it.isISOControl() }) { "Invalid socket host" }
        val port = trimmed.substring(lastColon + 1).toIntOrNull()
        require(port != null && port in 1..65535) { "Invalid socket port" }
        return InetSocketAddress(InetAddress.getByName(host), port)
    }
}
