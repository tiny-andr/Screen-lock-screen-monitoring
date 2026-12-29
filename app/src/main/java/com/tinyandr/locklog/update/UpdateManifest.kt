package com.tinyandr.locklog.update

import android.os.Build
import org.json.JSONObject

data class UpdateAsset(
    val platform: String,
    val arch: String,
    val name: String,
    val url: String,
    val size: Long,
    val sha256: String
)

data class UpdateManifest(
    val version: String,
    val versionCode: Long,
    val notes: String,
    val assets: List<UpdateAsset>
) {
    /** Picks the asset for this device: exact ABI first, then a universal Android package. */
    fun assetForDevice(): UpdateAsset? {
        val deviceArchs = Build.SUPPORTED_ABIS.mapNotNull { abi ->
            when (abi) {
                "arm64-v8a" -> "arm64"
                "armeabi-v7a", "armeabi" -> "armv7"
                "x86_64" -> "x64"
                "x86" -> "x86"
                else -> null
            }
        }
        val androidAssets = assets.filter { it.platform == "android" }
        for (arch in deviceArchs) {
            androidAssets.firstOrNull { it.arch == arch }?.let { return it }
        }
        return androidAssets.firstOrNull { it.arch == "universal" }
    }

    companion object {
        private const val MAX_MANIFEST_CHARS = 64 * 1024
        private const val MAX_NOTES_CHARS = 4000
        private const val MAX_ASSETS = 20
        private const val MAX_NAME_CHARS = 128
        private const val MAX_URL_CHARS = 2048
        private const val MAX_APK_BYTES = 200L * 1024L * 1024L

        private val SHA256 = Regex("[0-9a-f]{64}")
        private val SAFE_NAME = Regex("[A-Za-z0-9._-]+")
        private val ARCH = Regex("[a-z0-9-]{1,32}")

        fun parse(text: String): UpdateManifest {
            require(text.length <= MAX_MANIFEST_CHARS) { "manifest too large" }
            val root = JSONObject(text)
            val version = root.optString("version", "")
            require(version.isNotBlank() && version.length <= 64) { "invalid version" }
            val versionCode = root.optLong("versionCode", -1L)
            require(versionCode > 0L) { "invalid versionCode" }
            val notes = root.optString("notes", "")
            require(notes.length <= MAX_NOTES_CHARS) { "notes too long" }
            val array = root.optJSONArray("assets") ?: throw IllegalArgumentException("missing assets")
            require(array.length() in 1..MAX_ASSETS) { "invalid assets" }
            val assets = ArrayList<UpdateAsset>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: throw IllegalArgumentException("invalid asset")
                val platform = obj.optString("platform", "")
                val arch = obj.optString("arch", "")
                val name = obj.optString("name", "")
                val url = obj.optString("url", "")
                val size = obj.optLong("size", -1L)
                val sha256 = obj.optString("sha256", "").lowercase()
                require(platform.matches(Regex("[a-z0-9_-]{1,32}"))) { "invalid platform" }
                require(ARCH.matches(arch)) { "invalid arch" }
                require(SAFE_NAME.matches(name) && name.length <= MAX_NAME_CHARS) { "invalid name" }
                require(url.startsWith("https://") && url.length <= MAX_URL_CHARS) { "invalid url" }
                require(size in 1..MAX_APK_BYTES) { "invalid size" }
                require(SHA256.matches(sha256)) { "invalid sha256" }
                assets += UpdateAsset(platform, arch, name, url, size, sha256)
            }
            return UpdateManifest(version, versionCode, notes, assets)
        }
    }
}
