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
 * keyboards (landscape). Only average offsets are stored, never what was typed.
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

    private class Zone(var x: Float = 0f, var y: Float = 0f, var count: Int = 0)
    private class Sample(val zone: Zone, val x: Float, val y: Float)

    private var zones: Array<Zone>? = null
    private var lastSample: Sample? = null
    private var unsaved = 0

    /** number of taps learned, for display */
    val sampleCount: Int get() = getZones()?.sumOf { it.count } ?: 0

    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun getZones(): Array<Zone>? {
        zones?.let { return it }
        val prefs = preferences(Settings.getCurrentContext() ?: return null)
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

    /** to be called for each key typed, [x] and [y] are the position where the finger touched the screen */
    @JvmStatic
    fun onKeyTyped(key: Key, x: Int, y: Int, detector: KeyDetector) {
        if (key.code == KeyCode.DELETE) {
            lastSample = null // the last letter was probably a mistake, don't learn from it
            return
        }
        lastSample?.let { learn(it) }
        lastSample = null
        if (!isLetter(key)) return
        val touchX = detector.getTouchX(x)
        val zone = getZone(touchX, detector) ?: return
        val offsetX = (touchX - key.x - key.width / 2f) / key.width.coerceAtLeast(1)
        val offsetY = (detector.getTouchY(y) - key.y - key.height / 2f) / key.height.coerceAtLeast(1)
        if (offsetX in -MAX_OFFSET..MAX_OFFSET && offsetY in -MAX_OFFSET..MAX_OFFSET)
            lastSample = Sample(zone, offsetX, offsetY)
    }

    private fun learn(sample: Sample) {
        val zone = sample.zone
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
            zones?.forEachIndexed { i, zone ->
                putFloat("x$i", zone.x)
                putFloat("y$i", zone.y)
                putInt("n$i", zone.count)
            }
        }
    }

    fun reset(context: Context) {
        zones = null
        lastSample = null
        unsaved = 0
        preferences(context).edit { clear() }
    }
}
