package com.remontyash.relay.vpn

import android.content.Context
import com.remontyash.relay.data.GeoDatabaseStatus
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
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
    private const val MAX_GEO_BYTES = 200L * 1024L * 1024L

    @Volatile
    private var bundledReady = false

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(false)
            .build()
    }

    fun clashDir(context: Context): File =
        context.applicationContext.filesDir.resolve("clash").apply { mkdirs() }

    fun ensureBundledGeoDatabases(context: Context) {
        val dir = clashDir(context)
        val geoIp = File(dir, "geoip.dat")
        val geoSite = File(dir, "geosite.dat")
        if (bundledReady && geoIp.isFile && geoIp.length() > 1024L && geoSite.isFile && geoSite.length() > 1024L) {
            return
        }
        synchronized(this) {
            if (bundledReady && geoIp.isFile && geoIp.length() > 1024L && geoSite.isFile && geoSite.length() > 1024L) {
                return
            }
            val appUpdatedMs = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            }.getOrDefault(0L)

            copyAssetIfNeeded(context, GEOIP_ASSET, geoIp, appUpdatedMs)
            copyAssetIfNeeded(context, GEOSITE_ASSET, geoSite, appUpdatedMs)
            bundledReady = geoIp.isFile && geoIp.length() > 1024L && geoSite.isFile && geoSite.length() > 1024L
        }
    }

    private fun copyAssetIfNeeded(
        context: Context,
        assetPath: String,
        target: File,
        appUpdatedMs: Long,
    ) {
        if (target.isFile && target.length() > 1024L && target.lastModified() >= appUpdatedMs) {
            return
        }
        val tmp = File(target.parentFile, "${target.name}.tmp")
        runCatching {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            if (target.exists()) target.delete()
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
        val geoIp = File(dir, "geoip.dat")
        val geoSite = File(dir, "geosite.dat")
        val prefs = context.getSharedPreferences(PREFS_GEO, Context.MODE_PRIVATE)
        val label = prefs.getString(KEY_UPDATED_AT, null) ?: "Встроенная база (runetfreedom)"
        return GeoDatabaseStatus(
            geoIpExists = geoIp.isFile && geoIp.length() > 0L,
            geoIpSizeBytes = if (geoIp.isFile) geoIp.length() else 0L,
            geoSiteExists = geoSite.isFile && geoSite.length() > 0L,
            geoSiteSizeBytes = if (geoSite.isFile) geoSite.length() else 0L,
            lastUpdatedLabel = label,
        )
    }

    fun downloadLatestGeoDatabases(context: Context): Result<GeoDatabaseStatus> {
        val dir = clashDir(context)
        return runCatching {
            downloadFileAtomic(GEOIP_URL, File(dir, "geoip.dat"), minBytes = 100_000L)
            downloadFileAtomic(GEOSITE_URL, File(dir, "geosite.dat"), minBytes = 500_000L)
            val stamp = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
            context.getSharedPreferences(PREFS_GEO, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_UPDATED_AT, "Обновлено $stamp")
                .apply()
            getStatus(context)
        }
    }

    private fun downloadFileAtomic(url: String, dest: File, minBytes: Long) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", com.remontyash.relay.core.AppBrand.userAgent(com.remontyash.relay.BuildConfig.VERSION_NAME))
            .get()
            .build()
        val tmp = File(dest.parentFile, "${dest.name}.dl")
        try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} при загрузке ${dest.name}")
                }
                val body = resp.body ?: error("Пустой ответ при загрузке ${dest.name}")
                val contentLen = body.contentLength()
                if (contentLen > MAX_GEO_BYTES) {
                    error("Файл ${dest.name} превышает лимит 200 МБ")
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
                                error("Файл ${dest.name} превышает лимит 200 МБ")
                            }
                            out.write(buf, 0, n)
                        }
                    }
                }
            }
            if (tmp.length() < minBytes) {
                error("Файл ${dest.name} повреждён или слишком мал (${tmp.length()} Б)")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }
}
