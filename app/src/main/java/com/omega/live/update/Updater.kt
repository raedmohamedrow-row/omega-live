package com.omega.live.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.IntentCompat
import com.omega.live.BuildConfig
import com.omega.live.R
import com.omega.live.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface UpdateState {
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val share: Float) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val message: Int, val release: Release?) : UpdateState
}

/** Finds new versions of the app among the releases of its own repository, and hands them to Android's installer. */
class Updater(private val context: Context) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    val state: StateFlow<UpdateState> = _state

    /** At most every six hours, and quietly: without a network nothing happens. */
    suspend fun checkIfDue() {
        if (state.value != UpdateState.Unknown || System.currentTimeMillis() - prefs.getLong("checked", 0) < 6 * 3600_000L) return
        check()
        if (state.value is UpdateState.Failed) _state.value = UpdateState.Unknown
    }

    suspend fun check() {
        _state.value = UpdateState.Checking
        _state.value = try {
            val release = withContext(Dispatchers.IO) { ReleaseParser.parse(readText("${BuildConfig.UPDATE_API}/releases/latest"), BuildConfig.UPDATE_DOWNLOADS) }
            // A version that waits for an answer is offered again the next time the app opens.
            if (release == null || release.code <= BuildConfig.VERSION_CODE || isHidden(release)) prefs.edit().putLong("checked", System.currentTimeMillis()).apply()
            when {
                release == null -> UpdateState.Failed(R.string.update_unreadable, null)
                release.code > BuildConfig.VERSION_CODE -> UpdateState.Available(release)
                else -> UpdateState.Latest
            }
        } catch (e: IOException) {
            Log.i(TAG, "No answer: ${e.message}")
            UpdateState.Failed(R.string.update_offline, null)
        }
    }

    fun isHidden(release: Release) = prefs.getLong("later", 0) >= release.code

    /** "Later" hides this version. Settings still offers it. */
    fun later(release: Release) = prefs.edit().putLong("later", release.code).apply()

    /** Android asks once whether this app may install apps. */
    fun mayInstall() = context.packageManager.canRequestPackageInstalls()

    fun permissionScreen() = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    suspend fun install(release: Release) {
        _state.value = UpdateState.Downloading(release, 0f)
        val problem = try {
            withContext(Dispatchers.IO) {
                val file = download(release)
                problem(file, release).also { if (it == null) hand(file, release) }
            }
        } catch (e: IOException) {
            Log.w(TAG, "Update failed: ${e.message}")
            R.string.update_download_failed
        }
        if (problem != null) _state.value = UpdateState.Failed(problem, release)
    }

    /** Called with the installer's answer. */
    fun finished(ok: Boolean) {
        val release = (state.value as? UpdateState.Installing)?.release
        _state.value = when {
            ok -> UpdateState.Latest
            release != null -> UpdateState.Available(release)
            else -> UpdateState.Unknown
        }
    }

    private fun download(release: Release): File {
        val file = File(File(context.cacheDir, "update").apply { mkdirs() }, "omega-live.apk")
        val connection = open(release.url)
        val sum = MessageDigest.getInstance("SHA-256")
        try {
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > MAX_APK) throw IOException("the file is too large")
                        sum.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        if (release.size > 0) _state.value = UpdateState.Downloading(release, (done.toFloat() / release.size).coerceAtMost(1f))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (sum.digest().joinToString("") { "%02x".format(it) } != release.sha256) {
            file.delete()
            throw IOException("the file is damaged")
        }
        return file
    }

    /** Android would refuse a foreign or older APK as well, but only with a message that explains nothing. */
    private fun problem(file: File, release: Release): Int? {
        val manager = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val found = manager.getPackageArchiveInfo(file.path, flag) ?: return R.string.update_unreadable
        if (found.packageName != context.packageName) return R.string.update_unreadable
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) found.longVersionCode else found.versionCode.toLong()
        if (code != release.code) return R.string.update_unreadable
        val own = signers(manager.getPackageInfo(context.packageName, flag))
        return if (own.isEmpty() || own != signers(found)) R.string.update_other_key else null
    }

    private fun signers(info: android.content.pm.PackageInfo): Set<String> {
        @Suppress("DEPRECATION")
        val list = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return list.orEmpty().mapNotNull { it?.toCharsString() }.toSet()
    }

    private fun hand(file: File, release: Release) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("omega-live.apk", 0, file.length()).use { output ->
                file.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            _state.value = UpdateState.Installing(release)
            // The installer adds its answer to this intent, so it has to be mutable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            session.commit(PendingIntent.getBroadcast(context, id, Intent(context, InstallAnswer::class.java), flags).intentSender)
        }
        file.delete()
    }

    private fun readText(address: String): String {
        val connection = open(address)
        try {
            val text = connection.inputStream.use { it.readNBytesUpTo(MAX_TEXT) }
            return text.decodeToString()
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readNBytesUpTo(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val count = read(buffer)
            if (count < 0) break
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun open(address: String): HttpURLConnection {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "OmegaLive/${BuildConfig.VERSION_NAME}")
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        if (connection.responseCode != 200) {
            connection.disconnect()
            throw IOException("HTTP ${connection.responseCode}")
        }
        return connection
    }

    companion object {
        const val TAG = "Updater"
        private const val MAX_APK = 80_000_000L
        private const val MAX_TEXT = 1_000_000
    }
}

/** The installer first asks for the user's yes, and then says how it went. */
class InstallAnswer : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> {
                Log.i(Updater.TAG, "Installer says $status ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                context.graph.updater.finished(status == PackageInstaller.STATUS_SUCCESS)
            }
        }
    }
}
