package com.remontyash.relay.data

import android.content.Context
import kotlinx.serialization.json.Json
import java.io.File

class RelayRepository(context: Context) {
    private val appContext = context.applicationContext
    private val stateFile = File(appContext.filesDir, "relay_state.json")
    private val tmpFile = File(appContext.filesDir, "relay_state.json.tmp")
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val profileDir = File(appContext.noBackupFilesDir, "active_profile")

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun loadState(): StoredRelayState {
        if (!stateFile.isFile) return StoredRelayState()
        return runCatching {
            val loaded = json.decodeFromString(StoredRelayState.serializer(), stateFile.readText())
            if (loaded.settings.lastSeenVersion == null &&
                (loaded.nodes.isNotEmpty() || loaded.subscriptions.isNotEmpty() || loaded.schemaVersion == 1)
            ) {
                loaded.copy(settings = loaded.settings.copy(lastSeenVersion = "2.1.2"))
            } else {
                loaded
            }
        }.getOrDefault(StoredRelayState())
    }

    @Synchronized
    fun saveState(state: StoredRelayState) {
        val encoded = json.encodeToString(StoredRelayState.serializer(), state)
        stateFile.parentFile?.mkdirs()
        tmpFile.writeText(encoded)
        if (!tmpFile.renameTo(stateFile)) {
            stateFile.writeText(encoded)
            tmpFile.delete()
        }
        syncRuntimePrefs(state.settings)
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

    fun writeActiveProfileConfig(configYaml: String, selectedProxyName: String): File {
        profileDir.mkdirs()
        val configFile = File(profileDir, "config.yaml")
        val tmp = File(profileDir, "config.yaml.tmp")
        tmp.writeText(configYaml)
        if (!tmp.renameTo(configFile)) {
            configFile.writeText(configYaml)
            tmp.delete()
        }
        prefs.edit()
            .putString(KEY_PROFILE_DIR, profileDir.absolutePath)
            .putString(KEY_SELECTED_PROXY_NAME, selectedProxyName)
            .putBoolean(KEY_HAS_PROFILE, configYaml.isNotBlank())
            .commit()
        return profileDir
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
