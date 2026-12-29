// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.inputmethod.EditorInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import helium314.keyboard.compat.isUserLocked
import helium314.keyboard.event.Event
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.R
import helium314.keyboard.latin.permissions.PermissionsUtil
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.SettingsActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Records what the keyboard does to a file for finding bugs, after the user has started it in the settings. Contains
 * no typed text, see [LogText]. Keys in password fields and incognito mode are not recorded. A notification is shown
 * while recording. The files stay on the device unless the user shares them.
 */
object LogRecorder {
    private const val PREFS = "log_recorder"
    private const val CHANNEL = "log_recorder"
    private const val NOTIFICATION_ID = 4310
    private const val MAX_DURATION = 24 * 60 * 60 * 1000L
    /** in bytes, there is one older file with the same size */
    private const val MAX_SIZE = 1_000_000L
    const val EXTRA_OPEN = "open_log_recorder"

    @Volatile private var isRunning = false
    @Volatile private var startTime = 0L
    @SuppressLint("StaticFieldLeak") // application context
    private var appContext: Context? = null
    private val executor by lazy { Executors.newSingleThreadExecutor() }
    // used in executor only
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    private fun preferences(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun directory(context: Context) = File(context.filesDir, "log")
    private fun currentFile(context: Context) = File(directory(context), "current.txt")
    private fun olderFile(context: Context) = File(directory(context), "older.txt")

    /** continues recording after the app was restarted, e.g. because of a crash */
    fun resume(context: Context) {
        if (isUserLocked(context)) return // not available yet, the app restarts when unlocking
        val prefs = preferences(context)
        if (!prefs.getBoolean("running", false)) return
        appContext = context.applicationContext
        startTime = prefs.getLong("start", 0L)
        if (isExpired()) {
            stop(context)
            return
        }
        isRunning = true
        write("--- app restarted ---")
        showNotification(context)
    }

    fun start(context: Context) {
        delete(context)
        appContext = context.applicationContext
        startTime = System.currentTimeMillis()
        preferences(context).edit {
            putBoolean("running", true)
            putLong("start", startTime)
        }
        isRunning = true
        write(getHeader(context))
        showNotification(context)
    }

    fun stop(context: Context) {
        if (isRunning) write("--- stopped ---")
        isRunning = false
        preferences(context).edit { putBoolean("running", false) }
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun delete(context: Context) {
        if (isRunning) stop(context)
        val directory = directory(context)
        try {
            executor.submit { directory.deleteRecursively() }.get(2, TimeUnit.SECONDS)
        } catch (_: Exception) { } // will still be deleted, but it takes longer
    }

    private fun isExpired() = System.currentTimeMillis() - startTime !in 0..MAX_DURATION

    fun isRunning(context: Context): Boolean {
        if (isRunning && isExpired()) stop(context)
        return isRunning
    }

    fun getSize(context: Context) = currentFile(context).length() + olderFile(context).length()

    /** @return a copy of the whole log for sharing */
    fun createFileForSharing(context: Context): File {
        val result = File(directory(context), "xboard-log.txt")
        executor.submit {
            result.parentFile?.mkdirs()
            result.outputStream().use { output ->
                for (file in listOf(olderFile(context), currentFile(context)))
                    if (file.exists()) file.inputStream().use { it.copyTo(output) }
            }
        }.get(5, TimeUnit.SECONDS)
        return result
    }

    /** the last lines, for showing what is recorded */
    fun getLastLines(context: Context): String = try {
        currentFile(context).takeIf { it.exists() }?.useLines { lines ->
            val last = ArrayDeque<String>()
            lines.forEach {
                last.addLast(it)
                if (last.size > 30) last.removeFirst()
            }
            last.joinToString("\n")
        }.orEmpty()
    } catch (_: Exception) {
        "" // file was changed while reading
    }

    private fun write(text: String) {
        val context = appContext ?: return
        val time = System.currentTimeMillis()
        executor.execute { append(context, time, text) }
    }

    private fun append(context: Context, time: Long, text: String) {
        try {
            val file = currentFile(context)
            if (file.length() > MAX_SIZE) file.renameTo(olderFile(context).also { it.delete() })
            file.parentFile?.mkdirs()
            file.appendText("${timeFormat.format(Date(time))} $text\n")
        } catch (_: Exception) { } // must never disturb typing, e.g. if storage is full
    }

    private fun canRecord(): Boolean {
        if (!isRunning) return false
        if (isExpired()) appContext?.let { stop(it) }
        return isRunning
    }

    private fun isPrivate() = Settings.getValues()?.let { it.mIncognitoModeEnabled || it.mInputAttributes.mIsPasswordField } ?: true

    /** [text] must not contain anything the user has typed */
    @JvmStatic
    fun event(text: String) {
        if (canRecord() && !isPrivate()) write(text)
    }

    /** @param state result of InputLogic.getStateForLog, @param duration how long handling the key took (ms) */
    @JvmStatic
    fun onKey(event: Event, state: String, duration: Long) {
        if (!canRecord() || isPrivate()) return
        val source = (if (event.isSuggestionStripPress) " from strip" else "") + if (event.isKeyRepeat) " repeat" else ""
        write("key ${LogText.describeKey(event.codePoint, event.keyCode)}$source -> $state" + if (duration >= 30) " SLOW $duration ms" else "")
    }

    @JvmStatic
    fun onStartInput(editorInfo: EditorInfo?, restarting: Boolean) {
        if (!canRecord()) return
        if (editorInfo == null || isPrivate()) write("field private or unknown, keys are not recorded")
        else write("field ${editorInfo.packageName} inputType=0x${Integer.toHexString(editorInfo.inputType)}"
                + " imeOptions=0x${Integer.toHexString(editorInfo.imeOptions)} restarting=$restarting")
    }

    /** for [helium314.keyboard.latin.utils.Log], don't use it in this class */
    fun onAppLog(level: Char, tag: String?, message: String) {
        if (!canRecord() || (level == 'I' && isPrivate())) return
        LogText.fromAppLog(level, tag, message)?.let { write(it) }
    }

    /** waits until it's written, because the app is about to be stopped */
    fun onCrash(e: Throwable) {
        if (!isRunning) return
        try {
            write("CRASH\n" + LogText.redact(e.stackTraceToString()))
            executor.submit { }.get(1, TimeUnit.SECONDS)
        } catch (_: Throwable) { }
    }

    @Suppress("DEPRECATION")
    private fun getHeader(context: Context): String {
        val metrics = context.resources.displayMetrics
        // text is left out because it may contain private data, e.g. API keys
        val settings = context.prefs().all.filterValues { it is Boolean || it is Number }.toSortedMap()
            .map { "${it.key}=${it.value}" }.joinToString("\n")
        return "Xboard ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${Build.MANUFACTURER} ${Build.MODEL}, " +
                "Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})\n" +
                "Screen ${metrics.widthPixels}x${metrics.heightPixels}, density ${metrics.density}, language ${Locale.getDefault()}\n" +
                "Changed settings:\n$settings\n---"
    }

    @SuppressLint("MissingPermission") // checked
    private fun showNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && !PermissionsUtil.checkAllPermissionsGranted(context, Manifest.permission.POST_NOTIFICATIONS)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL, context.getString(R.string.record_log), NotificationManager.IMPORTANCE_LOW)
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
        val openIntent = Intent(context, SettingsActivity::class.java).putExtra(EXTRA_OPEN, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_settings_about_log)
            .setContentTitle(context.getString(R.string.record_log_notification))
            .setContentText(context.getString(R.string.record_log_notification_text))
            .setContentIntent(PendingIntent.getActivity(context, 0, openIntent, flags))
            .addAction(0, context.getString(R.string.record_log_stop),
                PendingIntent.getBroadcast(context, 0, Intent(context, StopReceiver::class.java), flags))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    /** for the stop button in the notification */
    class StopReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stop(context)
    }
}
