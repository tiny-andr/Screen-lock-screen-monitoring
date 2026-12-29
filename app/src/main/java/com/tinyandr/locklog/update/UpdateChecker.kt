package com.tinyandr.locklog.update

import android.content.Context
import android.os.Build
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateResult {
    object UpToDate : UpdateResult()
    data class Available(val manifest: UpdateManifest, val asset: UpdateAsset) : UpdateResult()
}

/**
 * Checks the static update feed published with each GitHub Release.
 * The feed URL is fixed and HTTPS-only; failures are reported to the caller and never crash.
 */
object UpdateChecker {

    const val FEED_URL =
        "https://github.com/tiny-andr/Screen-lock-screen-monitoring/releases/latest/download/latest.json"

    private const val MAX_MANIFEST_BYTES = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    fun currentVersionCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    fun check(context: Context): UpdateResult {
        val manifest = fetchManifest()
        val asset = manifest.assetForDevice() ?: return UpdateResult.UpToDate
        if (manifest.versionCode <= currentVersionCode(context)) return UpdateResult.UpToDate
        return UpdateResult.Available(manifest, asset)
    }

    private fun fetchManifest(): UpdateManifest {
        val url = URL(FEED_URL)
        require(url.protocol == "https")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "ScreenLockMonitor")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $code")
            val body = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_MANIFEST_BYTES) throw IllegalStateException("manifest too large")
                    out.write(buf, 0, n)
                }
                out.toString("UTF-8")
            }
            return UpdateManifest.parse(body)
        } finally {
            conn.disconnect()
        }
    }
}
