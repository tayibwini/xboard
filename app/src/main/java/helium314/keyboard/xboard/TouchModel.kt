// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings

/**
 * Learns how far the user typically hits from the center of the keys, and corrects the touch position accordingly.
 * Left, middle and right part of the keyboard are separate because thumbs are tilted differently, same for wide
 * keyboards (landscape). Also adjusts the filters for unintentional touches to typing speed and frequency of mistakes.
 * Only averages are stored, never what was typed.
 */
object TouchModel {
    private const val FILE = "touch_model"
    private const val ZONES = 3
    /** no correction before this number of taps in a zone */
    private const val MIN_SAMPLES = 40
    /** weight of a new tap, once enough taps are known */
    private const val LEARNING_RATE = 0.02f
    /** limit for the correction, relative to key size */
    private const val MAX_CORRECTION = 0.2f
    /** taps further from the key center than this (relative to key size) are not representative */
    private const val MAX_OFFSET = 0.75f
    private const val SAVE_INTERVAL = 25
    /** weight of a new letter for tap duration and mistakes */
    private const val STYLE_LEARNING_RATE = 0.01f
    private const val DEFAULT_TAP_DURATION = 100f
    private const val DEFAULT_MISTAKE_RATE = 0.08f
    /** intentional double letters are rarely this fast, but touch screens sometimes report one tap as two */
    private const val DEFAULT_BOUNCE_TIMEOUT = 60
    private const val MAX_BOUNCE_TIMEOUT = 95

    /** average time in ms between touching and releasing a letter */
    private var tapDuration = DEFAULT_TAP_DURATION
    /** share of letters that are deleted right after typing */
    private var mistakeRate = DEFAULT_MISTAKE_RATE

    /** a finger moving to a different key within this time (ms) is considered a sloppy tap */
    @JvmStatic
    val quickTapTimeout: Int get() = (2 * tapDuration).toInt().coerceIn(120, 280)

    /** a second tap at the same place within this time (ms) is considered touch screen noise */
    @JvmStatic
    val noiseTimeout: Int get() = when {
        mistakeRate < 0.04f -> 30
        mistakeRate > 0.12f -> 55
        else -> 40
    }

    /** the same letter hit again at the same place within this time (ms) after releasing it is ignored */
    @JvmStatic
    var bounceTimeout = DEFAULT_BOUNCE_TIMEOUT
        private set

    /** whether function keys next to letters should be protected more strictly while typing fast */
    @JvmStatic
    val isErrorProne: Boolean get() = mistakeRate > 0.12f

    private class Zone(var x: Float = 0f, var y: Float = 0f, var count: Int = 0)
    private class Sample(val zone: Zone, val x: Float, val y: Float, val repeatGap: Int)

    private var zones: Array<Zone>? = null
    private var lastSample: Sample? = null
    private var unsaved = 0

    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun getZones(): Array<Zone>? {
        zones?.let { return it }
        val prefs = preferences(Settings.getCurrentContext() ?: return null)
        bounceTimeout = prefs.getInt("bounce", DEFAULT_BOUNCE_TIMEOUT)
        tapDuration = prefs.getFloat("duration", DEFAULT_TAP_DURATION)
        mistakeRate = prefs.getFloat("mistakes", DEFAULT_MISTAKE_RATE)
        return Array(2 * ZONES) {
            Zone(prefs.getFloat("x$it", 0f), prefs.getFloat("y$it", 0f), prefs.getInt("n$it", 0))
        }.also { zones = it }
    }

    private fun getZone(touchX: Int, detector: KeyDetector): Zone? {
        val keyboard = detector.keyboard ?: return null
        val width = keyboard.mOccupiedWidth.coerceAtLeast(1)
        val zone = (touchX * ZONES / width).coerceIn(0, ZONES - 1)
        val isWide = width > 2.5f * keyboard.mOccupiedHeight
        return getZones()?.get(if (isWide) zone + ZONES else zone)
    }

    private fun isLetter(key: Key) = key.code > 0 && Character.isLetter(key.code)

    /** @return the key the user most likely wanted to hit, only changes between letters and space */
    @JvmStatic
    fun correct(hitKey: Key, x: Int, y: Int, detector: KeyDetector): Key {
        if (!isLetter(hitKey) && hitKey.code != Constants.CODE_SPACE) return hitKey
        val zone = getZone(detector.getTouchX(x), detector) ?: return hitKey
        if (zone.count < MIN_SAMPLES) return hitKey
        val keyboard = detector.keyboard ?: return hitKey
        val dx = zone.x.coerceIn(-MAX_CORRECTION, MAX_CORRECTION) * keyboard.mMostCommonKeyWidth
        val dy = zone.y.coerceIn(-MAX_CORRECTION, MAX_CORRECTION) * keyboard.mMostCommonKeyHeight
        val corrected = detector.detectHitKey((x - dx).toInt(), (y - dy).toInt()) ?: return hitKey
        return if (isLetter(corrected) || corrected.code == Constants.CODE_SPACE) corrected else hitKey
    }

    /** to be called for each key typed, [x] and [y] are the position where the finger touched the screen, [duration] is in ms,
     *  [repeatGap] is the time since releasing the same letter, or -1 if the previous key was a different one */
    @JvmStatic
    fun onKeyTyped(key: Key, x: Int, y: Int, duration: Int, repeatGap: Int, detector: KeyDetector) {
        if (key.code == KeyCode.DELETE) {
            lastSample?.let {
                mistakeRate += (1 - mistakeRate) * STYLE_LEARNING_RATE
                // a very fast double letter was deleted immediately, so it was not intended
                if (it.repeatGap in bounceTimeout..MAX_BOUNCE_TIMEOUT)
                    bounceTimeout = (bounceTimeout + 5).coerceAtMost(MAX_BOUNCE_TIMEOUT)
            }
            lastSample = null // the last letter was probably a mistake, don't learn from it
            return
        }
        lastSample?.let { learn(it) }
        lastSample = null
        if (!isLetter(key)) return
        if (duration in 20..300)
            tapDuration += (duration - tapDuration) * STYLE_LEARNING_RATE
        val touchX = detector.getTouchX(x)
        val zone = getZone(touchX, detector) ?: return
        val offsetX = (touchX - key.x - key.width / 2f) / key.width.coerceAtLeast(1)
        val offsetY = (detector.getTouchY(y) - key.y - key.height / 2f) / key.height.coerceAtLeast(1)
        if (offsetX in -MAX_OFFSET..MAX_OFFSET && offsetY in -MAX_OFFSET..MAX_OFFSET)
            lastSample = Sample(zone, offsetX, offsetY, repeatGap)
    }

    private fun learn(sample: Sample) {
        val zone = sample.zone
        mistakeRate -= mistakeRate * STYLE_LEARNING_RATE
        zone.count++
        val rate = maxOf(LEARNING_RATE, 1f / zone.count)
        zone.x += (sample.x - zone.x) * rate
        zone.y += (sample.y - zone.y) * rate
        if (++unsaved >= SAVE_INTERVAL) save()
    }

    private fun save() {
        val context = Settings.getCurrentContext() ?: return
        unsaved = 0
        preferences(context).edit {
            putFloat("duration", tapDuration)
            putInt("bounce", bounceTimeout)
            putFloat("mistakes", mistakeRate)
            zones?.forEachIndexed { i, zone ->
                putFloat("x$i", zone.x)
                putFloat("y$i", zone.y)
                putInt("n$i", zone.count)
            }
        }
    }
}
