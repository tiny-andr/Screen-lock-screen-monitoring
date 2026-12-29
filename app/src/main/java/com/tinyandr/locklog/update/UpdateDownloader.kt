package com.tinyandr.locklog.update

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class UpdateDownloadException(
    message: String,
    val verifyFailed: Boolean = false
) : Exception(message)

/**
 * Downloads an update asset into the app cache, enforcing the manifest's size and SHA-256
 * before the file is handed to the system installer. Partial files are removed on failure.
 */
object UpdateDownloader {

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    const val MAX_APK_BYTES = 200L * 1024L * 1024L

    fun download(context: Context, asset: UpdateAsset, onProgress: (Int) -> Unit): File {
        if (!asset.url.startsWith("https://")) throw UpdateDownloadException("insecure url")
        if (asset.size <= 0L || asset.size > MAX_APK_BYTES) throw UpdateDownloadException("invalid size")
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists() && !dir.mkdirs()) throw UpdateDownloadException("cache unavailable")
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, asset.name + ".part")
        val target = File(dir, asset.name)
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(asset.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "ScreenLockMonitor")
            }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw UpdateDownloadException("HTTP $code")
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            var lastPercent = -1
            conn.inputStream.use { input ->
                FileOutputStream(part).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > asset.size || total > MAX_APK_BYTES) {
                            throw UpdateDownloadException("package too large", verifyFailed = true)
                        }
                        digest.update(buf, 0, n)
                        output.write(buf, 0, n)
                        val percent = ((total * 100L) / asset.size).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                    output.fd.sync()
                }
            }
            if (total != asset.size) {
                throw UpdateDownloadException("size mismatch", verifyFailed = true)
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(asset.sha256, ignoreCase = true)) {
                throw UpdateDownloadException("sha256 mismatch", verifyFailed = true)
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) throw UpdateDownloadException("rename failed")
            return target
        } catch (t: Throwable) {
            part.delete()
            if (t is UpdateDownloadException) throw t
            throw UpdateDownloadException(t.message ?: "download failed")
        } finally {
            conn?.disconnect()
        }
    }
}
