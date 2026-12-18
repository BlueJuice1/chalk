package app.chalk.timer.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import app.chalk.timer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection

data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
)

sealed interface UpdateCheck {
    data object UpToDate : UpdateCheck
    data class Available(val release: Release) : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

/**
 * The only network code in chalk. It runs only when you tap "Check for updates".
 * It asks GitHub for the latest release of this app and, if you choose, downloads the APK.
 * No identifiers, settings or workout data are sent.
 */
object Updater {
    private const val API = "https://api.github.com/repos/${BuildConfig.REPO}/releases/latest"
    private const val AGENT = "chalk-app"

    suspend fun check(currentVersion: String): UpdateCheck = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(API).openConnection() as HttpsURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", AGENT)
                useCaches = false
            }
            try {
                when (conn.responseCode) {
                    200 -> Unit
                    404 -> return@withContext UpdateCheck.Failed("No releases yet")
                    else -> return@withContext UpdateCheck.Failed("GitHub said ${conn.responseCode}")
                }
                val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name").removePrefix("v")
                val assets = json.optJSONArray("assets")
                var apk: String? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) apk = a.optString("browser_download_url")
                }
                val release = Release(tag, json.optString("body").trim(), apk ?: "", json.optString("html_url"))
                if (isNewer(tag, currentVersion) && apk != null) UpdateCheck.Available(release) else UpdateCheck.UpToDate
            } finally {
                conn.disconnect()
            }
        } catch (e: java.io.IOException) {
            UpdateCheck.Failed("Couldn't reach GitHub")
        } catch (e: org.json.JSONException) {
            UpdateCheck.Failed("Unexpected reply from GitHub")
        }
    }

    /** Download the APK into the app's private cache. Only GitHub HTTPS links are followed. */
    suspend fun download(context: Context, r: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "chalk-${r.version}.apk")
        var url = URL(r.apkUrl)
        var redirects = 0
        while (true) {
            require(url.protocol == "https" && (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))) {
                "Refusing to download from ${url.host}"
            }
            val conn = (url.openConnection() as HttpsURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", AGENT)
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                require(loc != null && ++redirects <= 5) { "Too many redirects" }
                url = URL(url, loc)
                continue
            }
            require(code == 200) { "Download failed ($code)" }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            return@withContext out
        }
        @Suppress("UNREACHABLE_CODE")
        out
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Hand the APK to Android's installer. Android checks it is signed with the same key. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setData(uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun openPage(context: Context, url: String) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** True if [latest] is a higher x.y.z version than [current]. */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
