// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import android.content.Context
import androidx.core.content.edit
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.settings.Settings
import kotlin.math.abs

/**
 * Entry point of CoreTypingLearning, the typing engine of Xboard (see docs/CoreTypingLearning.md).
 * Connects [TypingModel] to the keyboard, and stores what it learned. Also adjusts the filters for unintentional
 * touches to the typing style. Only averages are stored, never what was typed.
 */
object CoreTypingLearning {
    private const val FILE = "touch_model"
    private const val LETTER_COSTS_ASSET = "letter_costs.bin"
    private const val SAVE_INTERVAL = 25
    /** previous letters are only considered if typing was not interrupted for longer than this (ms) */
    private const val CONTEXT_TIMEOUT = 5000
    /** weight of a new letter for tap duration and mistakes */
    private const val STYLE_LEARNING_RATE = 0.01f
    private const val DEFAULT_TAP_DURATION = 100f
    private const val DEFAULT_MISTAKE_RATE = 0.08f

    /** average time in ms between touching and releasing a letter */
    private var tapDuration = DEFAULT_TAP_DURATION
    /** share of letters that are deleted right after typing */
    private var mistakeRate = DEFAULT_MISTAKE_RATE

    /** a finger moving to a different key within this time (ms) is considered a sloppy tap */
    @JvmStatic
    val quickTapTimeout: Int get() = (2 * tapDuration).toInt().coerceIn(120, 280)

    /** whether function keys next to letters should be protected more strictly while typing fast */
    @JvmStatic
    val isErrorProne: Boolean get() = mistakeRate > 0.12f

    /** a letter that was typed, [x] and [y] are the touch position */
    private class Tap(val letter: Int, val x: Int, val y: Int, val hitLetter: Int, val time: Long)

    private var model: TypingModel? = null
    private var lastTap: Tap? = null
    private var deletedTap: Tap? = null
    private var lastKeyTime = 0L
    private var isContextKnown = false
    private var unsaved = 0

    /**
     * Screens sometimes lose contact for a moment and report one tap as two. Fingers can't repeat a tap that fast,
     * so this does not affect intended double letters.
     * @param gap time (ms) since the previous tap was released
     * @param interval time (ms) since the previous tap started
     */
    @JvmStatic
    fun isBounce(gap: Long, interval: Long) = gap in 0..<25 || (gap in 25..<45 && interval < 80)

    private fun preferences(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun getModel(): TypingModel? {
        model?.let { return it }
        val context = Settings.getCurrentContext() ?: return null
        val costs = try {
            context.assets.open(LETTER_COSTS_ASSET).use { it.readBytes() }.takeIf { it.size == 27 * 27 * 26 }
        } catch (_: Exception) {
            null
        }
        val new = TypingModel(costs)
        val prefs = preferences(context)
        tapDuration = prefs.getFloat("duration", DEFAULT_TAP_DURATION)
        mistakeRate = prefs.getFloat("mistakes", DEFAULT_MISTAKE_RATE)
        new.trust = prefs.getFloat("trust", 1f)
        new.varianceX = prefs.getFloat("varianceX", TypingModel.DEFAULT_VARIANCE_X)
        new.varianceY = prefs.getFloat("varianceY", TypingModel.DEFAULT_VARIANCE_Y)
        if (prefs.contains("zones")) {
            readOffsets(prefs.getString("zones", ""), new.zones)
            readOffsets(prefs.getString("keys", ""), new.keys)
        } else {
            // Xboard 1.1.3 to 1.2.0
            new.zones.forEachIndexed { i, zone ->
                zone.x = prefs.getFloat("x$i", 0f)
                zone.y = prefs.getFloat("y$i", 0f)
                zone.weight = prefs.getInt("n$i", 0).coerceAtMost(150).toFloat()
            }
        }
        model = new
        return new
    }

    private fun readOffsets(string: String?, offsets: Array<TypingModel.Offset>) {
        val values = string.orEmpty().split(",").mapNotNull { it.toFloatOrNull() }
        if (values.size != 3 * offsets.size) return
        offsets.forEachIndexed { i, offset ->
            offset.x = values[3 * i]
            offset.y = values[3 * i + 1]
            offset.weight = values[3 * i + 2]
        }
    }

    private fun save(model: TypingModel) {
        val context = Settings.getCurrentContext() ?: return
        unsaved = 0
        fun write(offsets: Array<TypingModel.Offset>) = offsets.joinToString(",") { "${it.x},${it.y},${it.weight}" }
        preferences(context).edit {
            putFloat("duration", tapDuration)
            putFloat("mistakes", mistakeRate)
            putFloat("trust", model.trust)
            putFloat("varianceX", model.varianceX)
            putFloat("varianceY", model.varianceY)
            putString("zones", write(model.zones))
            putString("keys", write(model.keys))
        }
    }

    /** 1..26 for a..z, 0 for everything else */
    private fun letterOf(key: Key): Int = when (val code = key.code) {
        in 'a'.code..'z'.code -> code - 'a'.code + 1
        in 'A'.code..'Z'.code -> code - 'A'.code + 1
        else -> 0
    }

    private fun candidate(key: Key, letter: Int) =
        TypingModel.Candidate(letter, key.x + key.width / 2f, key.y + key.height / 2f, key.width.toFloat(), key.height.toFloat())

    private fun getLayout(detector: KeyDetector) = detector.keyboard.let {
        if (it != null && it.mOccupiedWidth > 2.5f * it.mOccupiedHeight) 1 else 0
    }

    private fun getZone(touchX: Int, detector: KeyDetector) =
        (touchX * TypingModel.ZONES / (detector.keyboard?.mOccupiedWidth ?: 1).coerceAtLeast(1)).coerceIn(0, TypingModel.ZONES - 1)

    /**
     * @param isText whether normal text is entered (no password, web address or similar), and all previous letters are known
     * @return the key the user most likely wanted to hit, only changes between letters
     */
    @JvmStatic
    fun correct(hitKey: Key, x: Int, y: Int, time: Long, isText: Boolean, detector: KeyDetector): Key {
        if (letterOf(hitKey) == 0) return hitKey
        val model = getModel() ?: return hitKey
        val keyboard = detector.keyboard ?: return hitKey
        val touchX = detector.getTouchX(x)
        val touchY = detector.getTouchY(y)
        val keys = keyboard.getNearestKeys(touchX, touchY).filter { letterOf(it) != 0 }
        val candidates = keys.map { candidate(it, letterOf(it)) }
        val hit = candidates.getOrNull(keys.indexOf(hitKey)) ?: return hitKey
        val useContext = isText && isContextKnown && time - lastKeyTime < CONTEXT_TIMEOUT
        val best = model.choose(hit, candidates, touchX.toFloat(), touchY.toFloat(), getLayout(detector), getZone(touchX, detector), useContext)
        return keys[candidates.indexOf(best)]
    }

    /** forgets the previous letters, for passwords and if text was changed by something other than typing */
    @JvmStatic
    fun reset() {
        lastTap = null
        deletedTap = null
        isContextKnown = false
        model?.resetHistory()
    }

    /** to be called for each key typed, [x] and [y] are the position where the finger touched the screen, [duration] is in ms */
    @JvmStatic
    fun onKeyTyped(key: Key, x: Int, y: Int, time: Long, duration: Int, isRepeat: Boolean, detector: KeyDetector) {
        val model = getModel() ?: return
        if (time - lastKeyTime > CONTEXT_TIMEOUT) reset() // cursor or text field may have changed
        lastKeyTime = time
        val previous = lastTap
        lastTap = null
        if (key.code == KeyCode.DELETE) {
            if (isRepeat) {
                reset()
                return
            }
            model.removeFromHistory()
            deletedTap = previous // only if it was typed immediately before
            if (previous != null) mistakeRate += (1 - mistakeRate) * STYLE_LEARNING_RATE
            return
        }
        // the previous letter was not deleted, so it was intended
        if (previous != null) learn(model, previous, previous.letter, 1f, detector)

        val letter = letterOf(key)
        model.addToHistory(letter)
        if (letter == 0) {
            isContextKnown = true
            deletedTap = null
            return
        }
        if (duration in 20..300) tapDuration += (duration - tapDuration) * STYLE_LEARNING_RATE
        deletedTap?.let {
            // a letter was replaced by one nearby: now we know what the previous tap was supposed to be
            if (letter != it.letter && time - it.time < CONTEXT_TIMEOUT) {
                learn(model, it, letter, 2f, detector)
                if (it.letter != it.hitLetter) model.onDecisionRejected()
            }
        }
        deletedTap = null
        lastTap = Tap(letter, x, y, detector.detectHitKey(x, y)?.let { letterOf(it) } ?: 0, time)
    }

    private fun learn(model: TypingModel, tap: Tap, letter: Int, amount: Float, detector: KeyDetector) {
        val key = detector.keyboard?.sortedKeys?.firstOrNull { letterOf(it) == letter } ?: return
        val touchX = detector.getTouchX(tap.x)
        val x = (touchX - key.x - key.width / 2f) / key.width.coerceAtLeast(1)
        val y = (detector.getTouchY(tap.y) - key.y - key.height / 2f) / key.height.coerceAtLeast(1)
        if (abs(x) > 2 || abs(y) > 2) return // keyboard has changed, or it was no typo
        model.learn(letter, x, y, getLayout(detector), getZone(touchX, detector), amount)
        if (letter == tap.letter) {
            mistakeRate -= mistakeRate * STYLE_LEARNING_RATE
            if (tap.letter != tap.hitLetter) model.onDecisionAccepted()
        }
        if (++unsaved >= SAVE_INTERVAL) save(model)
    }
}
