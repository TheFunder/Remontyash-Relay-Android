package com.remontyash.relay.vpn

import android.content.Context
import com.remontyash.relay.BuildConfig
import com.remontyash.relay.core.AppBrand
import com.remontyash.relay.data.GeoDatabaseStatus
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object GeoDatabaseManager {
    private const val GEOIP_ASSET = "geo/GeoIP.dat"
    private const val GEOSITE_ASSET = "geo/GeoSite.dat"

    const val GEOIP_URL =
        "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat"
    const val GEOSITE_URL =
        "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geosite.dat"

    private const val PREFS_GEO = "remontyash_geo_meta"
    private const val KEY_UPDATED_AT = "updated_at_label"
    private const val KEY_USER_DOWNLOADED = "user_downloaded"
    private const val MAX_GEO_BYTES = 200L * 1024L * 1024L
    private const val MAX_SUM_BYTES = 8 * 1024
    private const val MAX_REDIRECTS = 5

    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    @Volatile
    private var bundledReady = false

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    internal fun isAllowedGeoUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        return parsed.host.lowercase(Locale.ROOT) in ALLOWED_HOSTS && !url.contains("..")
    }

    internal fun parseSha256SumText(raw: String): String? {
        val token = raw.trim().lineSequence().firstOrNull()
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.firstOrNull()
            ?.lowercase(Locale.ROOT)
            ?: return null
        return if (token.length == 64 && token.all { it in '0'..'9' || it in 'a'..'f' }) token else null
    }

    fun clashDir(context: Context): File =
        context.applicationContext.filesDir.resolve("clash").apply { mkdirs() }

    private val MRS_ASSETS = listOf(
        "category-ru.mrs",
        "ru-ip.mrs",
        "ru-blocked-domain.mrs",
        "ru-blocked-ip.mrs",
        "category-ads-all.mrs",
    )

    fun ensureBundledGeoDatabases(context: Context) {
        val dir = clashDir(context)
        val rulesDir = File(dir, "rules").apply { mkdirs() }
        val geoIp = File(dir, "geoip.dat")
        val geoSite = File(dir, "geosite.dat")
        val mrsOk = MRS_ASSETS.all { File(rulesDir, it).let { f -> f.isFile && f.length() > 100L } }
        if (bundledReady && mrsOk) {
            return
        }
        synchronized(this) {
            val appUpdatedMs = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            }.getOrDefault(0L)
            val userDownloaded = context.getSharedPreferences(PREFS_GEO, Context.MODE_PRIVATE)
                .getBoolean(KEY_USER_DOWNLOADED, false)

            // Always stage compact .mrs rule-sets (332 KB total) first — 15ms startup!
            for (name in MRS_ASSETS) {
                copyAssetIfNeeded(context, "rules/$name", File(rulesDir, name), appUpdatedMs, userDownloaded)
            }
            // Legacy .dat assets are optional (no longer bundled to save ~110 MB APK bloat).
            val bundledGeo = runCatching { context.assets.list("geo")?.toSet().orEmpty() }.getOrDefault(emptySet())
            if ("GeoIP.dat" in bundledGeo) {
                copyAssetIfNeeded(context, GEOIP_ASSET, geoIp, appUpdatedMs, userDownloaded)
            }
            if ("GeoSite.dat" in bundledGeo) {
                copyAssetIfNeeded(context, GEOSITE_ASSET, geoSite, appUpdatedMs, userDownloaded)
            }
            bundledReady = MRS_ASSETS.all { File(rulesDir, it).let { f -> f.isFile && f.length() > 100L } } ||
                (geoIp.isFile && geoIp.length() > 1024L && geoSite.isFile && geoSite.length() > 1024L)
        }
    }

    private fun copyAssetIfNeeded(
        context: Context,
        assetPath: String,
        target: File,
        appUpdatedMs: Long,
        userDownloaded: Boolean,
    ) {
        // Never overwrite a newer user-downloaded GeoDB with an older bundled APK asset.
        if (userDownloaded && target.isFile && target.length() > 1024L) {
            return
        }
        if (target.isFile && target.length() > 1024L && target.lastModified() >= appUpdatedMs) {
            return
        }
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                    output.flush()
                    output.fd.sync()
                }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }.onFailure {
            tmp.delete()
        }
    }

    fun getStatus(context: Context): GeoDatabaseStatus {
        val dir = clashDir(context)
        val rulesDir = File(dir, "rules")
        val geoIp = File(dir, "geoip.dat")
        val geoSite = File(dir, "geosite.dat")
        val mrsFiles = MRS_ASSETS.map { File(rulesDir, it) }.filter { it.isFile && it.length() > 100L }
        val mrsReady = mrsFiles.size == MRS_ASSETS.size
        val mrsBytes = mrsFiles.sumOf { it.length() }
        val prefs = context.getSharedPreferences(PREFS_GEO, Context.MODE_PRIVATE)
        val defaultLabel = if (mrsReady) {
            "Компактные правила .mrs (авто)"
        } else {
            "Встроенная база (runetfreedom)"
        }
        val label = prefs.getString(KEY_UPDATED_AT, null) ?: defaultLabel
        return GeoDatabaseStatus(
            geoIpExists = geoIp.isFile && geoIp.length() > 0L,
            geoIpSizeBytes = if (geoIp.isFile) geoIp.length() else 0L,
            geoSiteExists = geoSite.isFile && geoSite.length() > 0L,
            geoSiteSizeBytes = if (geoSite.isFile) geoSite.length() else 0L,
            mrsReady = mrsReady,
            mrsCount = mrsFiles.size,
            mrsSizeBytes = mrsBytes,
            lastUpdatedLabel = label,
        )
    }

    fun downloadLatestGeoDatabases(context: Context): Result<GeoDatabaseStatus> {
        val dir = clashDir(context)
        val geoIpDest = File(dir, "geoip.dat")
        val geoSiteDest = File(dir, "geosite.dat")
        val geoIpDl = File(dir, "geoip.dat.dl")
        val geoSiteDl = File(dir, "geosite.dat.dl")
        val geoIpBak = File(dir, "geoip.dat.bak")
        val geoSiteBak = File(dir, "geosite.dat.bak")

        return runCatching {
            try {
                // Download and verify both files completely before touching active databases.
                val ipSum = fetchOptionalChecksum(GEOIP_URL)
                val siteSum = fetchOptionalChecksum(GEOSITE_URL)
                downloadToTemp(GEOIP_URL, geoIpDl, minBytes = 100_000L, expectedSha256 = ipSum, label = "geoip.dat")
                downloadToTemp(GEOSITE_URL, geoSiteDl, minBytes = 500_000L, expectedSha256 = siteSum, label = "geosite.dat")

                // Atomic pair swap with rollback if the second replace fails.
                val hadIp = backupIfPresent(geoIpDest, geoIpBak)
                val hadSite = backupIfPresent(geoSiteDest, geoSiteBak)
                var ipReplaced = false
                try {
                    replaceFile(geoIpDl, geoIpDest)
                    ipReplaced = true
                    replaceFile(geoSiteDl, geoSiteDest)
                } catch (e: Exception) {
                    if (ipReplaced) {
                        if (hadIp && geoIpBak.isFile) runCatching { replaceFile(geoIpBak, geoIpDest) }
                    }
                    if (hadSite && geoSiteBak.isFile) runCatching { replaceFile(geoSiteBak, geoSiteDest) }
                    throw e
                }

                val stamp = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
                context.getSharedPreferences(PREFS_GEO, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_UPDATED_AT, "Обновлено $stamp")
                    .putBoolean(KEY_USER_DOWNLOADED, true)
                    .apply()
                bundledReady = true
                getStatus(context)
            } finally {
                geoIpDl.delete()
                geoSiteDl.delete()
                geoIpBak.delete()
                geoSiteBak.delete()
            }
        }
    }

    private fun executeWithAllowedRedirects(initialUrl: String): Response {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            if (!isAllowedGeoUrl(currentUrl)) {
                error("Недопустимый источник Geo-базы")
            }
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", AppBrand.userAgent(BuildConfig.VERSION_NAME))
                .get()
                .build()
            val resp = client.newCall(req).execute()
            if (resp.code in listOf(301, 302, 303, 307, 308)) {
                val location = resp.header("Location")
                val resolved = if (!location.isNullOrBlank()) resp.request.url.resolve(location)?.toString() else null
                resp.close()
                if (resolved.isNullOrBlank() || !isAllowedGeoUrl(resolved)) {
                    error("Небезопасное перенаправление Geo-базы")
                }
                currentUrl = resolved
                continue
            }
            return resp
        }
        error("Слишком много перенаправлений при загрузке Geo-базы")
    }

    private fun fetchOptionalChecksum(baseUrl: String): String? {
        for (candidate in listOf("$baseUrl.sha256sum", baseUrl.removeSuffix(".dat") + ".sum")) {
            val res = runCatching {
                executeWithAllowedRedirects(candidate).use { resp ->
                    if (resp.code == 404 || resp.code == 403) return@use null
                    if (!resp.isSuccessful) error("HTTP ${resp.code} при проверке суммы")
                    val body = resp.body ?: return@use null
                    val cl = body.contentLength()
                    if (cl > MAX_SUM_BYTES) error("Файл контрольной суммы слишком большой")
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(1024)
                    var total = 0
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_SUM_BYTES) error("Файл контрольной суммы слишком большой")
                            out.write(buf, 0, n)
                        }
                    }
                    parseSha256SumText(out.toString(Charsets.UTF_8.name()))
                        ?: error("Некорректный формат контрольной суммы")
                }
            }
            res.getOrElse { throw it }?.let { return it }
        }
        return null
    }

    private fun downloadToTemp(
        url: String,
        tmp: File,
        minBytes: Long,
        expectedSha256: String?,
        label: String,
    ) {
        val md = MessageDigest.getInstance("SHA-256")
        executeWithAllowedRedirects(url).use { resp ->
            if (!resp.isSuccessful) {
                error("HTTP ${resp.code} при загрузке $label")
            }
            val body = resp.body ?: error("Пустой ответ при загрузке $label")
            val contentLen = body.contentLength()
            if (contentLen > MAX_GEO_BYTES) {
                error("Файл $label превышает лимит 200 МБ")
            }
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                body.byteStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_GEO_BYTES) {
                            error("Файл $label превышает лимит 200 МБ")
                        }
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                    }
                }
                out.flush()
                out.fd.sync()
            }
        }
        if (tmp.length() < minBytes) {
            error("Файл $label повреждён или слишком мал (${tmp.length()} Б)")
        }
        if (expectedSha256 != null) {
            val actual = md.digest().joinToString("") { "%02x".format(it) }
            if (actual != expectedSha256) {
                error("Контрольная сумма SHA-256 для $label не совпадает")
            }
        }
    }

    private fun backupIfPresent(src: File, bak: File): Boolean {
        if (!src.isFile) return false
        src.copyTo(bak, overwrite = true)
        return true
    }

    private fun replaceFile(tmp: File, dest: File) {
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }
}
