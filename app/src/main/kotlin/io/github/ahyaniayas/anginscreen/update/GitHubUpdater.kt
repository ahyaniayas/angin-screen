package io.github.ahyaniayas.anginscreen.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal class GitHubUpdater(private val context: Context) {
    private val installed: PackageInfo
        @Suppress("DEPRECATION")
        get() = context.packageManager.getPackageInfo(context.packageName, 0)

    val currentVersion: String get() = installed.versionName.orEmpty()

    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val metadata = fetch(LATEST_RELEASE, "application/vnd.github+json") { connection ->
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        }
        val tag = metadata.getString("tag_name")
        val version = Version.parse(tag)
        if (version <= Version.parse(currentVersion)) return@withContext null

        val assets = metadata.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") != APK_NAME) continue
            val size = asset.getLong("size")
            val checksum = SHA256.matchEntire(asset.optString("digest"))?.groupValues?.get(1)
            if (size !in 1..MAX_APK_BYTES || checksum == null) throw IOException("Invalid APK metadata")
            return@withContext Release(tag, size, checksum.lowercase())
        }
        throw IOException("The release does not provide an APK")
    }

    suspend fun download(release: Release, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates")
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create update directory")
        val staged = File.createTempFile("angin-", ".apk", directory)
        val checksum = MessageDigest.getInstance("SHA-256")
        try {
            fetch("$DOWNLOAD_ROOT/${release.tag}/$APK_NAME", "application/octet-stream") { connection ->
                connection.inputStream.buffered().use { input ->
                    staged.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var received = 0L
                        var previousProgress = -1
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            received += count
                            if (received > release.size) throw IOException("APK exceeds expected size")
                            checksum.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            val progress = (received * 100 / release.size).toInt()
                            if (progress != previousProgress) {
                                previousProgress = progress
                                onProgress(progress)
                            }
                        }
                        if (received != release.size) throw IOException("APK download was incomplete")
                    }
                }
            }
            val digest = checksum.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (digest != release.checksum) throw IOException("APK checksum does not match the release")
            verifyPackage(staged, release)
            ensureActive()
            val apk = File(directory, APK_NAME)
            if (!staged.renameTo(apk)) throw IOException("Cannot prepare the downloaded APK")
            apk
        } finally {
            staged.delete()
        }
    }

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri(APK_NAME, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyPackage(apk: File, release: Release) {
        val archive = context.packageManager.getPackageArchiveInfo(apk.path, 0)
            ?: throw IOException("The downloaded file is not an APK")
        if (archive.packageName != context.packageName ||
            PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed) ||
            Version.parse(archive.versionName.orEmpty()) != Version.parse(release.tag)
        ) {
            throw IOException("APK does not match the expected update")
        }
    }

    private inline fun <T> fetch(url: String, accept: String, onResponse: (HttpsURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "AnginScreen")
            connection.setRequestProperty("Accept", accept)
            val code = connection.responseCode
            if (code != 200) throw IOException("GitHub response HTTP $code")
            return onResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    data class Release(val tag: String, val size: Long, val checksum: String) {
        val versionName: String get() = tag.removePrefix("v")
    }

    private data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
        override fun compareTo(other: Version): Int =
            compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

        companion object {
            private val format = Regex("v?(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})")

            fun parse(value: String): Version {
                val (major, minor, patch) = format.matchEntire(value)?.destructured
                    ?: throw IOException("Unsupported version: $value")
                return Version(major.toInt(), minor.toInt(), patch.toInt())
            }
        }
    }

    private companion object {
        const val LATEST_RELEASE = "https://api.github.com/repos/ahyaniayas/angin-screen/releases/latest"
        const val DOWNLOAD_ROOT = "https://github.com/ahyaniayas/angin-screen/releases/download"
        const val APK_NAME = "angin-screen.apk"
        const val MAX_APK_BYTES = 100_000_000L
        val SHA256 = Regex("sha256:([a-fA-F0-9]{64})")
    }
}
