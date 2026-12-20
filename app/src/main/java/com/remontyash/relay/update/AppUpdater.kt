package com.remontyash.relay.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
 * Автообновление из GitHub Releases: проверка с cooldown 6 ч при запуске, ручная проверка
 * всегда обходит cooldown, fail-closed SHA-256 и allowlist redirect-хостов.
 */
object AppUpdater {
    private const val LATEST_URL = AppBrand.UPDATE_LATEST_URL
    private const val PREFS_NAME = "astat_updater"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L
    // Universal APK with uncompressed 16 KB-aligned libclash.so ABIs is ~270 MiB.
    internal const val MAX_APK_BYTES = 500L * 1024L * 1024L
    private const val MAX_API_BYTES = 2 * 1024 * 1024
    private const val MAX_REDIRECTS = 5

    private val ALLOWED_RELEASE_PREFIXES = listOf(
        "https://github.com/${AppBrand.GITHUB_REPO}/releases/download/",
        "https://github.com/${AppBrand.LEGACY_GITHUB_REPO}/releases/download/",
    )
    private val ALLOWED_REDIRECT_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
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

    private val pendingSessionId = AtomicInteger(-1)

    internal fun expectedSessionId(): Int = pendingSessionId.get()

    internal fun clearPendingSession(sessionId: Int) {
        pendingSessionId.compareAndSet(sessionId, -1)
    }

    internal fun isAllowedReleaseAssetUrl(url: String): Boolean =
        !url.contains("..") && ALLOWED_RELEASE_PREFIXES.any { url.startsWith(it) }

    internal fun isAllowedRedirectUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        val host = parsed.host.lowercase()
        return host in ALLOWED_REDIRECT_HOSTS && !url.contains("..")
    }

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
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun executeWithAllowedRedirects(initialUrl: String, acceptHeader: String? = null): Response {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (hop == 0) {
                if (acceptHeader == null && !isAllowedReleaseAssetUrl(currentUrl)) {
                    error("Недопустимый источник загрузки обновления")
                }
            } else if (!isAllowedRedirectUrl(currentUrl)) {
                error("Недопустимый адрес перенаправления обновления")
            }

            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", AppBrand.userAgent(BuildConfig.VERSION_NAME))
            if (acceptHeader != null) {
                reqBuilder.header("Accept", acceptHeader)
            }
            val resp = client.newCall(reqBuilder.build()).execute()
            if (resp.code in listOf(301, 302, 303, 307, 308)) {
                val location = resp.header("Location")
                val resolved = if (!location.isNullOrBlank()) {
                    resp.request.url.resolve(location)?.toString()
                } else {
                    null
                }
                resp.close()
                if (resolved.isNullOrBlank() || !isAllowedRedirectUrl(resolved)) {
                    error("Небезопасное перенаправление при загрузке обновления")
                }
                currentUrl = resolved
                continue
            }
            return resp
        }
        error("Слишком много перенаправлений при загрузке обновления")
    }

    private fun apkFile(context: Context, version: String): File {
        val safeVer = version.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '-') ch else '_'
        }.joinToString("")
        return File(context.applicationContext.cacheDir, "updates/update-$safeVer.apk")
    }

    private fun pruneOldApks(dir: File, keepFile: File?) {
        if (!dir.isDirectory) return
        val keepName = keepFile?.name
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.name != keepName &&
                (child.name.endsWith(".apk", ignoreCase = true) || child.name.endsWith(".part", ignoreCase = true))
            ) {
                child.delete()
            }
        }
    }

    fun checkOnLaunch(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        if (System.currentTimeMillis() - lastCheck < CHECK_COOLDOWN_MS) {
            return
        }
        checkInternal(context, showUpToDate = false)
    }

    fun checkManually(context: Context) {
        if (busy) {
            _lastStatus.value = "Проверка или загрузка уже выполняется..."
            return
        }
        checkInternal(context, showUpToDate = true)
    }

    private fun checkInternal(context: Context, showUpToDate: Boolean) {
        if (busy) return
        busy = true
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        scope.launch {
            try {
                _state.value = UpdateState.Checking
                _lastStatus.value = "Проверка обновлений..."
                pruneOldApks(File(app.cacheDir, "updates"), keepFile = null)
                val info = fetchLatest()
                prefs.edit().putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis()).apply()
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
                if (info.sha256 == null) {
                    val msg = "Обновление v${info.version} отклонено: отсутствует контрольная сумма SHA-256"
                    _lastStatus.value = msg
                    _state.value = if (showUpToDate) UpdateState.Failed(msg, info) else UpdateState.Idle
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
            checkManually(context)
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

    private fun readBodyLimited(resp: Response, maxBytes: Int): String {
        val body = resp.body ?: return ""
        val cl = body.contentLength()
        if (cl > maxBytes) error("Ответ сервера превышает допустимый размер")
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        body.byteStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) error("Ответ сервера превышает допустимый размер")
                out.write(buf, 0, n)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun fetchLatest(): UpdateInfo? {
        executeWithAllowedRedirects(LATEST_URL, acceptHeader = "application/vnd.github+json").use { resp ->
            if (!resp.isSuccessful) return null
            val json = JSONObject(readBodyLimited(resp, MAX_API_BYTES))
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
                        version = tag.removePrefix("v").removePrefix("V"),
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
    }

    private fun downloadAndInstall(context: Context, info: UpdateInfo) {
        lastUpdateInfo = info
        if (!isNewerVersion(info.version, BuildConfig.VERSION_NAME)) {
            _state.value = UpdateState.Idle
            _lastStatus.value = "Установлена актуальная версия"
            return
        }
        if (!isAllowedReleaseAssetUrl(info.url)) {
            _state.value = UpdateState.Failed("Недопустимый источник загрузки обновления", info)
            return
        }
        val expectedSha = info.sha256
        if (expectedSha == null) {
            _state.value = UpdateState.Failed("Отсутствует обязательная контрольная сумма SHA-256 обновления", info)
            return
        }
        if (info.size > MAX_APK_BYTES) {
            _state.value = UpdateState.Failed("Размер обновления превышает допустимый лимит", info)
            return
        }
        val file = apkFile(context, info.version)
        val part = File(file.parentFile, "${file.name}.part")
        var renamed = false
        try {
            val dir = file.parentFile ?: error("Не удалось подготовить каталог обновлений")
            dir.mkdirs()
            val cachedOk = file.isFile &&
                file.length() in 1..MAX_APK_BYTES &&
                (info.size <= 0L || file.length() == info.size) &&
                sha256Hex(file) == expectedSha
            if (!cachedOk) {
                pruneOldApks(dir, keepFile = null)
                _state.value = UpdateState.Downloading(info.version, 0f)
                var expectedTotal = info.size
                var done = 0L
                val md = MessageDigest.getInstance("SHA-256")
                executeWithAllowedRedirects(info.url).use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("Пустой ответ сервера")
                    val contentLen = body.contentLength()
                    if (contentLen > MAX_APK_BYTES) error("Файл обновления превышает допустимый лимит")
                    val total = contentLen.takeIf { it > 0 } ?: info.size
                    expectedTotal = total
                    var lastPct = -1
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { out ->
                            val buf = ByteArray(128 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                done += n
                                if (done > MAX_APK_BYTES) {
                                    error("Файл обновления превышает допустимый лимит")
                                }
                                out.write(buf, 0, n)
                                md.update(buf, 0, n)
                                if (total > 0) {
                                    val pct = (done * 100 / total).toInt()
                                    if (pct != lastPct) {
                                        lastPct = pct
                                        _state.value = UpdateState.Downloading(info.version, done.toFloat() / total)
                                    }
                                }
                            }
                            out.flush()
                            out.fd.sync()
                        }
                    }
                }
                if (expectedTotal > 0 && done != expectedTotal) {
                    error("Файл загружен не полностью")
                }
                val actualSha = md.digest().joinToString("") { "%02x".format(it) }
                if (actualSha != expectedSha) {
                    error("Контрольная сумма APK не совпадает")
                }
                if (file.exists()) file.delete()
                if (!part.renameTo(file)) error("Не удалось сохранить обновление")
                renamed = true
                pruneOldApks(dir, keepFile = file)
            } else {
                pruneOldApks(dir, keepFile = file)
            }

            // Re-verify integrity immediately before handing APK to PackageInstaller
            if (sha256Hex(file) != expectedSha) {
                file.delete()
                error("Контрольная сумма сохранённого APK не совпадает")
            }

            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !pm.canRequestPackageInstalls()) {
                _state.value = UpdateState.Failed(
                    "Разрешите «Установку неизвестных приложений» для ${AppBrand.NAME}, затем нажмите «Повторить».",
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
        pendingSessionId.set(id)
        var committed = false
        installer.openSession(id).use { session ->
            try {
                file.inputStream().use { input ->
                    session.openWrite("update.apk", 0, file.length()).use { out ->
                        input.copyTo(out, 128 * 1024)
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    action = ACTION_INSTALL_RESULT
                    putExtra(PackageInstaller.EXTRA_SESSION_ID, id)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(context, id, intent, flags)
                session.commit(pending.intentSender)
                committed = true
            } catch (t: Throwable) {
                pendingSessionId.compareAndSet(id, -1)
                if (!committed) {
                    runCatching { session.abandon() }
                }
                throw t
            }
        }
    }
}
