package com.remontyash.relay.data

import android.content.Context
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class RelayRepository(context: Context) {
    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, "relay_state.json")
    private val stateBakFile = File(appContext.filesDir, "relay_state.json.bak")
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val profileDir = File(appContext.noBackupFilesDir, "active_profile")
    private val proxyMapFile = File(profileDir, "proxy_map.json")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val stringMapSerializer = MapSerializer(String.serializer(), String.serializer())

    @Synchronized
    fun loadState(): StoredRelayState {
        loadStateFromFile(stateFile)?.let { return it }
        if (stateFile.isFile) {
            runCatching {
                com.remontyash.relay.vpn.RelayVpnService.appendLog(
                    "WARN",
                    "Основной файл состояния повреждён — попытка восстановления из резервной копии",
                )
            }
        }
        loadStateFromFile(stateBakFile)?.let { recovered ->
            runCatching { saveState(recovered) }
            runCatching {
                com.remontyash.relay.vpn.RelayVpnService.appendLog(
                    "INFO",
                    "Состояние восстановлено из резервной копии",
                )
            }
            return recovered
        }
        return StoredRelayState()
    }

    private fun loadStateFromFile(file: File): StoredRelayState? {
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            val loaded = json.decodeFromString(StoredRelayState.serializer(), file.readText(StandardCharsets.UTF_8))
            if (loaded.settings.lastSeenVersion == null &&
                (loaded.nodes.isNotEmpty() || loaded.subscriptions.isNotEmpty())
            ) {
                loaded.copy(settings = loaded.settings.copy(lastSeenVersion = "2.1.2"))
            } else {
                loaded
            }
        }.getOrNull()
    }

    @Synchronized
    fun saveState(state: StoredRelayState) {
        val encoded = json.encodeToString(StoredRelayState.serializer(), state)
        writeFileAtomic(stateFile, encoded, backupFile = stateBakFile)
        syncRuntimePrefs(state.settings)
    }

    @Synchronized
    fun updateSelectedServerId(serverId: String) {
        if (serverId.isBlank()) return
        val current = loadState()
        if (current.nodes.none { it.id == serverId }) return
        if (current.settings.selectedServerId != serverId) {
            saveState(current.copy(settings = current.settings.copy(selectedServerId = serverId)))
        }
    }

    fun syncRuntimePrefs(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_STACK, settings.tunStack.id)
            .putBoolean(KEY_IPV6, settings.ipv6Enabled)
            .putBoolean(KEY_BYPASS_LAN, settings.bypassLan)
            .putBoolean(KEY_AUTO_FAILOVER, settings.autoPingFailover)
            .putString(KEY_SPLIT_MODE, settings.splitTunnelMode.name)
            .putStringSet(KEY_SPLIT_PACKAGES, settings.splitTunnelPackages.toSet())
            .putString(KEY_SELECTED_SERVER_ID, settings.selectedServerId)
            .apply()
    }

    @Synchronized
    fun writeActiveProfileConfig(
        configYaml: String,
        selectedProxyName: String,
        proxyNameToNodeId: Map<String, String>? = null,
    ): File {
        profileDir.mkdirs()
        val configFile = File(profileDir, "config.yaml")
        writeFileAtomic(configFile, configYaml, backupFile = null)
        if (proxyNameToNodeId != null) {
            val encodedMap = json.encodeToString(stringMapSerializer, proxyNameToNodeId)
            writeFileAtomic(proxyMapFile, encodedMap, backupFile = null)
        }
        prefs.edit()
            .putString(KEY_PROFILE_DIR, profileDir.absolutePath)
            .putString(KEY_SELECTED_PROXY_NAME, selectedProxyName)
            .putBoolean(KEY_HAS_PROFILE, configYaml.isNotBlank())
            .apply()
        return profileDir
    }

    @Synchronized
    fun readActiveProxyNodeMap(): Map<String, String> {
        if (!proxyMapFile.isFile) return emptyMap()
        return runCatching {
            json.decodeFromString(stringMapSerializer, proxyMapFile.readText(StandardCharsets.UTF_8))
        }.getOrDefault(emptyMap())
    }

    fun activeProfileDir(): File = profileDir

    fun hasUsableProfile(context: Context = appContext): Boolean {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val configFile = File(profileDir, "config.yaml")
        return p.getBoolean(KEY_HAS_PROFILE, false) && configFile.isFile && configFile.length() > 32L
    }

    fun readTileParams(): TileLaunchParams {
        val splitMode = runCatching {
            SplitTunnelMode.valueOf(prefs.getString(KEY_SPLIT_MODE, SplitTunnelMode.DISABLED.name)!!)
        }.getOrDefault(SplitTunnelMode.DISABLED)
        return TileLaunchParams(
            profileDirPath = prefs.getString(KEY_PROFILE_DIR, profileDir.absolutePath)
                ?: profileDir.absolutePath,
            selectedProxyName = prefs.getString(KEY_SELECTED_PROXY_NAME, "").orEmpty(),
            tunStack = prefs.getString(KEY_STACK, TunStackMode.GVISOR.id) ?: TunStackMode.GVISOR.id,
            ipv6Enabled = prefs.getBoolean(KEY_IPV6, false),
            bypassLan = prefs.getBoolean(KEY_BYPASS_LAN, true),
            autoFailover = prefs.getBoolean(KEY_AUTO_FAILOVER, true),
            splitMode = splitMode,
            splitPackages = prefs.getStringSet(KEY_SPLIT_PACKAGES, emptySet())?.toSet() ?: emptySet(),
        )
    }

    private fun writeFileAtomic(target: File, content: String, backupFile: File?) {
        val parent = target.parentFile ?: error("Missing parent directory for ${target.name}")
        parent.mkdirs()
        val tmp = File(parent, "${target.name}.tmp")
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        FileOutputStream(tmp).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        if (backupFile != null && target.isFile && target.length() > 0L) {
            val bakTmp = File(parent, "${backupFile.name}.tmp")
            runCatching {
                target.copyTo(bakTmp, overwrite = true)
                FileOutputStream(bakTmp, true).use { it.fd.sync() }
                if (!bakTmp.renameTo(backupFile)) {
                    bakTmp.copyTo(backupFile, overwrite = true)
                    bakTmp.delete()
                }
            }.onFailure {
                bakTmp.delete()
            }
        }
        if (!tmp.renameTo(target)) {
            FileOutputStream(target).use { fos ->
                fos.write(bytes)
                fos.flush()
                fos.fd.sync()
            }
            tmp.delete()
        }
    }

    data class TileLaunchParams(
        val profileDirPath: String,
        val selectedProxyName: String,
        val tunStack: String,
        val ipv6Enabled: Boolean,
        val bypassLan: Boolean,
        val autoFailover: Boolean,
        val splitMode: SplitTunnelMode,
        val splitPackages: Set<String>,
    )

    companion object {
        private const val PREFS_NAME = "remontyash_relay_runtime"
        private const val KEY_PROFILE_DIR = "profile_dir"
        private const val KEY_SELECTED_PROXY_NAME = "selected_proxy_name"
        private const val KEY_SELECTED_SERVER_ID = "selected_server_id"
        private const val KEY_HAS_PROFILE = "has_profile"
        private const val KEY_STACK = "tun_stack"
        private const val KEY_IPV6 = "ipv6_enabled"
        private const val KEY_BYPASS_LAN = "bypass_lan"
        private const val KEY_AUTO_FAILOVER = "auto_failover"
        private const val KEY_SPLIT_MODE = "split_mode"
        private const val KEY_SPLIT_PACKAGES = "split_packages"
    }
}
