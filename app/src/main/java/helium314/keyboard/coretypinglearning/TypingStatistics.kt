// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.compat.isUserLocked
import helium314.keyboard.compat.locale
import helium314.keyboard.coretypinglearning.TypingStats.Count
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.settings.Settings

/**
 * Optional recording of [TypingStats]. Off by default, stops after [TypingStats.DAYS] days. The numbers stay on the
 * device unless the user shares them. Nothing is counted in incognito mode and for passwords.
 * To be used on the main thread only.
 */
object TypingStatistics {
    private const val FILE = "typing_statistics"
    private const val DAY = 24 * 60 * 60 * 1000L

    private val stats = TypingStats()
    private var isLoaded = false
    /** 0 if there is no recording */
    private var startTime = 0L
    private var isRunning = false
    private var isChanged = false

    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun load(context: Context?): Boolean {
        if (isLoaded) return true
        if (context == null || isUserLocked(context)) return false
        val prefs = preferences(context)
        startTime = prefs.getLong("start", 0L)
        isRunning = prefs.getBoolean("running", false)
        stats.load(prefs.getString("counts", "").orEmpty())
        isLoaded = true
        return true
    }

    private fun save(context: Context) {
        isChanged = false
        preferences(context).edit {
            putLong("start", startTime)
            putBoolean("running", isRunning)
            putString("counts", stats.toString())
        }
    }

    private fun getDay() = ((System.currentTimeMillis() - startTime) / DAY).toInt().coerceAtLeast(0)

    /** @return the current day (starting with 0), or -1 if nothing should be recorded */
    private fun getRecordingDay(): Int {
        if (!isLoaded && !load(Settings.getCurrentContext())) return -1
        if (!isRunning) return -1
        val day = getDay()
        if (day >= TypingStats.DAYS) {
            isRunning = false
            Settings.getCurrentContext()?.let { save(it) }
            return -1
        }
        return if (Settings.getValues().mIncognitoModeEnabled || Settings.getValues().mInputAttributes.mIsPasswordField) -1 else day
    }

    @JvmStatic
    fun count(count: Count) {
        val day = getRecordingDay()
        if (day < 0) return
        stats.add(day, count)
        isChanged = true
    }

    /** the screen reported one tap as two, and the second one was ignored */
    @JvmStatic
    fun onBounce() = count(Count.BOUNCES)

    fun onInterval(interval: Long) {
        val day = getRecordingDay()
        if (day >= 0) stats.addInterval(day, interval)
    }

    fun onChecked(tap: WordLearner.Tap, intended: Int) {
        val day = getRecordingDay()
        if (day < 0) return
        stats.addChecked(day, tap.hit, tap.typed, intended, tap.isFast)
        isChanged = true
    }

    fun saveIfChanged() {
        if (isChanged) Settings.getCurrentContext()?.let { save(it) }
    }

    fun isRunning(context: Context) = load(context) && isRunning && getDay() < TypingStats.DAYS

    fun hasData(context: Context) = load(context) && !stats.isEmpty

    /** starts a new recording, removes the previous one */
    fun start(context: Context) {
        if (!load(context)) return
        stats.clear()
        startTime = System.currentTimeMillis()
        isRunning = true
        save(context)
    }

    fun stop(context: Context) {
        if (!load(context)) return
        isRunning = false
        save(context)
    }

    fun delete(context: Context) {
        if (!load(context)) return
        stats.clear()
        startTime = 0L
        isRunning = false
        isChanged = false
        preferences(context).edit { clear() }
    }

    fun getReport(context: Context): String {
        if (!load(context)) return ""
        // language code is "in" before Java 17
        val isIndonesian = context.resources.configuration.locale().language.let { it == "in" || it == "id" }
        return stats.report(BuildConfig.VERSION_NAME, (if (isRunning(context)) getDay() else stats.lastDay) + 1, CoreTypingLearning.describe(isIndonesian), isIndonesian)
    }
}
