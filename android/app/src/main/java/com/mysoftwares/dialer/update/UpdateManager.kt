package com.mysoftwares.dialer.update

import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import android.content.pm.PackageInstaller
import com.mysoftwares.dialer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long,
    val sha256Url: String?,
)

class HttpStatusException(val code: Int) : Exception("HTTP $code")

object Versions {
    /** Semver-ish compare: "v1.10.0" > "1.9.3". Pre-release suffixes ("-rc1") are ignored. */
    fun compare(a: String, b: String): Int {
        fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val c = pa.getOrElse(i) { 0 }.compareTo(pb.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }
}

/**
 * Over-the-air updates for a sideloaded/native app: reads the latest GitHub Release, downloads the
 * signed APK, verifies its SHA-256, and hands it to PackageInstaller. Android itself refuses the
 * install unless the APK is signed with the same key as the installed app.
 */
class UpdateManager(
    private val context: Context,
    private val repo: String = BuildConfig.UPDATE_REPO,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
) {
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val body = try {
            httpGet("https://api.github.com/repos/$repo/releases/latest")
        } catch (e: HttpStatusException) {
            // 404 = the repo has no published release yet (or it is private): nothing to update to.
            if (e.code == 404) return@withContext null else throw e
        }
        parseRelease(body, currentVersion)
    }

    suspend fun downloadAndInstall(info: UpdateInfo, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")

        val conn = open(info.apkUrl)
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
        conn.inputStream.use { input ->
            apk.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var read = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    digest.update(buf, 0, n)
                    read += n
                    if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }

        // The checksum is required: without it there is nothing to confirm the download against.
        val url = info.sha256Url ?: run {
            apk.delete()
            error("This release has no checksum file - update aborted")
        }
        val expected = httpGet(url).trim().split(Regex("\\s+")).first().lowercase()
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (expected != actual) {
            apk.delete()
            error("Checksum mismatch - download corrupted, update aborted")
        }
        install(apk)
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val id = installer.createSession(params)
        try {
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("update.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            // Mutable: the system fills in status extras before delivering.
            val pi = PendingIntent.getBroadcast(
                context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pi.intentSender)
        }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) } // don't leak a half-written session
            throw e
        }
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Dialer-Updater")
            setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
            if (responseCode !in 200..299) throw HttpStatusException(responseCode)
        }

    private fun httpGet(url: String): String = open(url).inputStream.bufferedReader().use { it.readText() }

    companion object {
        /** Pure parsing so it can be unit-tested. Returns null if the release is not newer. */
        fun parseRelease(json: String, currentVersion: String): UpdateInfo? {
            val o = JSONObject(json)
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
            val tag = o.getString("tag_name")
            if (Versions.compare(tag, currentVersion.substringBefore('-')) <= 0) return null
            val assets = o.optJSONArray("assets") ?: return null
            val list = (0 until assets.length()).map { assets.getJSONObject(it) }
            val apk = list.firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
            val apkName = apk.getString("name")
            val shaUrl = list.firstOrNull { it.getString("name") == "$apkName.sha256" }
                ?.getString("browser_download_url")
            return UpdateInfo(
                version = tag.removePrefix("v"),
                notes = o.optString("body"),
                apkUrl = apk.getString("browser_download_url"),
                apkName = apkName,
                sizeBytes = apk.optLong("size"),
                sha256Url = shaUrl,
            )
        }
    }
}
