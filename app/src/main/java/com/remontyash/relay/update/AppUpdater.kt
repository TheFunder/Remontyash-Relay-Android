package com.remontyash.relay.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.remontyash.relay.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val url: String,
    val size: Long,
    val sha256: String? = null,
)

sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data class Downloading(val version: String, val progress: Float) : UpdateState()
    data class Installing(val version: String) : UpdateState()
    data class Failed(val message: String, val info: UpdateInfo?) : UpdateState()
}

/** Парсинг и сравнение версий вида `v2.1.1` / `2.1.1-debug`. */
fun parseVersion(raw: String): List<Int> =
    raw.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-').substringBefore('+')
        .split('.')
        .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

fun isNewerVersion(remote: String, local: String): Boolean {
    val a = parseVersion(remote)
    val b = parseVersion(local)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/**
 * Автообновление из GitHub Releases: проверка при каждом заходе, загрузка APK внутри приложения
 * и установка через PackageInstaller (Android требует одно системное подтверждение установки).
 */
object AppUpdater {
    private const val LATEST_URL = com.remontyash.relay.core.AppBrand.UPDATE_LATEST_URL
    private val ALLOWED_RELEASE_PREFIXES = listOf(
        "https://github.com/${com.remontyash.relay.core.AppBrand.GITHUB_REPO}/releases/download/",
        "https://github.com/${com.remontyash.relay.core.AppBrand.LEGACY_GITHUB_REPO}/releases/download/",
    )
    const val ACTION_INSTALL_RESULT = "com.remontyash.relay.UPDATE_INSTALL_RESULT"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    private val _lastStatus = MutableStateFlow("Проверка при запуске включена")
    val lastStatus: StateFlow<String> = _lastStatus

    @Volatile
    private var busy = false

    @Volatile
    private var lastUpdateInfo: UpdateInfo? = null

    internal fun isAllowedReleaseAssetUrl(url: String): Boolean =
        !url.contains("..") && ALLOWED_RELEASE_PREFIXES.any { url.startsWith(it) }

    internal fun parseSha256Digest(raw: String?): String? {
        val value = raw?.trim()?.lowercase() ?: return null
        if (!value.startsWith("sha256:")) return null
        val hex = value.removePrefix("sha256:")
        return if (hex.length == 64 && hex.all { it in '0'..'9' || it in 'a'..'f' }) hex else null
    }

    internal fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(128 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    private fun apkFile(context: Context, version: String): File {
        val safeVer = version.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '-') ch else '_'
        }.joinToString("")
        return File(context.applicationContext.cacheDir, "updates/update-$safeVer.apk")
    }

    fun checkOnLaunch(context: Context) {
        checkInternal(context, showUpToDate = false)
    }

    fun checkManually(context: Context) {
        checkInternal(context, showUpToDate = true)
    }

    private fun checkInternal(context: Context, showUpToDate: Boolean) {
        if (busy) return
        busy = true
        val app = context.applicationContext
        scope.launch {
            try {
                _state.value = UpdateState.Checking
                _lastStatus.value = "Проверка обновлений..."
                val info = fetchLatest()
                if (info == null) {
                    _lastStatus.value = if (showUpToDate) "Не удалось проверить обновления" else "Проверка при запуске включена"
                    _state.value = UpdateState.Idle
                    return@launch
                }
                if (!isNewerVersion(info.version, BuildConfig.VERSION_NAME)) {
                    _lastStatus.value = "Установлена актуальная версия"
                    _state.value = UpdateState.Idle
                    return@launch
                }
                _lastStatus.value = "Найдена версия v${info.version}"
                downloadAndInstall(app, info)
            } catch (_: Exception) {
                _lastStatus.value = if (showUpToDate) "Ошибка при проверке обновлений" else "Проверка при запуске включена"
                _state.value = UpdateState.Idle
            } finally {
                busy = false
            }
        }
    }

    fun retry(context: Context) {
        val info = (state.value as? UpdateState.Failed)?.info ?: lastUpdateInfo
        if (busy) return
        if (info == null) {
            checkOnLaunch(context)
            return
        }
        busy = true
        val app = context.applicationContext
        scope.launch {
            try {
                downloadAndInstall(app, info)
            } finally {
                busy = false
            }
        }
    }

    fun dismiss() {
        if (state.value is UpdateState.Failed) _state.value = UpdateState.Idle
    }

    internal fun reportFailure(message: String) {
        val info = (state.value as? UpdateState.Failed)?.info ?: lastUpdateInfo
        _state.value = UpdateState.Failed(message, info)
    }

    internal fun reportDone() {
        _state.value = UpdateState.Idle
    }

    private fun fetchLatest(): UpdateInfo? {
        val req = Request.Builder()
            .url(LATEST_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", com.remontyash.relay.core.AppBrand.userAgent(BuildConfig.VERSION_NAME))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(resp.body?.string().orEmpty())
            val tag = json.optString("tag_name")
            val assets = json.optJSONArray("assets") ?: return null
            val candidates = mutableListOf<Pair<String, UpdateInfo>>()
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                val downloadUrl = a.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) &&
                    isAllowedReleaseAssetUrl(downloadUrl)
                ) {
                    candidates += name to UpdateInfo(
                        version = tag.removePrefix("v"),
                        url = downloadUrl,
                        size = a.optLong("size", -1L),
                        sha256 = parseSha256Digest(a.optString("digest", "")),
                    )
                }
            }
            return (
                candidates.firstOrNull { (name, _) -> name.startsWith("ASTAT-", ignoreCase = true) }
                    ?: candidates.firstOrNull()
                )?.second
        }
        return null
    }

    private fun downloadAndInstall(context: Context, info: UpdateInfo) {
        lastUpdateInfo = info
        if (!isAllowedReleaseAssetUrl(info.url)) {
            _state.value = UpdateState.Failed("Недопустимый источник загрузки обновления", info)
            return
        }
        val file = apkFile(context, info.version)
        val part = File(file.parentFile, "${file.name}.part")
        var renamed = false
        try {
            file.parentFile?.mkdirs()
            val expectedSha = info.sha256
            val cachedOk = file.isFile &&
                info.size > 0 &&
                file.length() == info.size &&
                (expectedSha == null || sha256Hex(file) == expectedSha)
            if (!cachedOk) {
                _state.value = UpdateState.Downloading(info.version, 0f)
                val req = Request.Builder().url(info.url)
                    .header("User-Agent", com.remontyash.relay.core.AppBrand.userAgent(BuildConfig.VERSION_NAME))
                    .build()
                var expectedTotal = info.size
                var done = 0L
                val md = MessageDigest.getInstance("SHA-256")
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("Пустой ответ сервера")
                    val total = body.contentLength().takeIf { it > 0 } ?: info.size
                    expectedTotal = total
                    var lastPct = -1
                    body.byteStream().use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(128 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                md.update(buf, 0, n)
                                done += n
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        _state.value = UpdateState.Downloading(info.version, done.toFloat() / total)
                                    }
                                }
                            }
                        }
                    }
                }
                if (expectedTotal > 0 && done != expectedTotal) {
                    error("Файл загружен не полностью")
                }
                if (expectedSha != null) {
                    val actualSha = md.digest().joinToString("") { "%02x".format(it) }
                    if (actualSha != expectedSha) {
                        error("Контрольная сумма APK не совпадает")
                    }
                }
                if (file.exists()) file.delete()
                if (!part.renameTo(file)) error("Не удалось сохранить обновление")
                renamed = true
            }

            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pm.canRequestPackageInstalls()) {
                _state.value = UpdateState.Failed(
                    "Разрешите «Установку неизвестных приложений» для ${com.remontyash.relay.core.AppBrand.NAME}, затем нажмите «Повторить».",
                    info,
                )
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return
            }
            install(context, file, info)
        } catch (e: Exception) {
            _state.value = UpdateState.Failed("Не удалось обновиться: ${e.message ?: e.javaClass.simpleName}", info)
        } finally {
            if (!renamed && part.exists()) {
                part.delete()
            }
        }
    }

    private fun install(context: Context, file: File, info: UpdateInfo) {
        _state.value = UpdateState.Installing(info.version)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        val id = installer.createSession(params)
        var committed = false
        installer.openSession(id).use { session ->
            try {
                file.inputStream().use { input ->
                    session.openWrite("update.apk", 0, file.length()).use { out ->
                        input.copyTo(out, 128 * 1024)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_RESULT)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
                committed = true
            } catch (t: Throwable) {
                if (!committed) {
                    runCatching { session.abandon() }
                }
                throw t
            }
        }
    }
}
