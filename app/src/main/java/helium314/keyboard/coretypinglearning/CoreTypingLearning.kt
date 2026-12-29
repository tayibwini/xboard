// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import android.content.Context
import android.os.SystemClock
import android.view.Gravity
import androidx.core.content.edit
import helium314.keyboard.compat.isUserLocked
import helium314.keyboard.coretypinglearning.TypingStats.Count
import helium314.keyboard.keyboard.Key
import helium314.keyboard.keyboard.KeyDetector
import helium314.keyboard.keyboard.Keyboard
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.settings.Settings
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Entry point of CoreTypingLearning, the typing engine of Xboard (see docs/CoreTypingLearning.md).
 * Connects [TypingModel] to the keyboard, and stores what it learned. Also adjusts the filters for unintentional
 * touches to the typing style. 
 * Learns from finished words, see [WordLearner]. Only averages and counts of letters are stored, never what was typed.
 */
object CoreTypingLearning {
    private const val FILE = "touch_model"
    private const val LETTER_COSTS_ASSET = "letter_costs.bin"
    /** number of words */
    private const val SAVE_INTERVAL = 10
    /** previous letters are only considered if typing was not interrupted for longer than this (ms) */
    private const val CONTEXT_TIMEOUT = 5000
    /** weight of a new letter for tap duration and mistakes */
    private const val STYLE_LEARNING_RATE = 0.01f
    /** a key is typed fast if the previous letter was typed within this time (ms) */
    private const val FAST_TYPING_INTERVAL = 400
    /** a key is considered a mistake if it is undone within this time (ms) */
    private const val UNDO_INTERVAL = 1500
    private const val MIN_MARGIN = 0.04f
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

    private const val PERSONAL_LETTERS_FILE = "personal_letters.bin"

    private var model: TypingModel? = null
    private val personalLetters = PersonalLetters()
    private var wordLearner: WordLearner? = null
    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private var lastKeyTime = 0L
    private var wasLetter = false
    private var isContextKnown = false
    private var unsaved = 0

    private var geometry: WordLearner.Geometry? = null
    private var geometryKeyboard: Keyboard? = null

    /** key other than letters that may be hit by mistake, touches close to letters or space bar don't type it while typing fast */
    private class Guard(var margin: Float, val maxMargin: Float)
    private val guards = linkedMapOf(
        ','.code to Guard(0.12f, 0.3f),
        '.'.code to Guard(0.1f, 0.25f),
        KeyCode.EMOJI to Guard(0.15f, 0.3f),
        KeyCode.LANGUAGE_SWITCH to Guard(0.15f, 0.3f),
        KeyCode.SYMBOL_ALPHA to Guard(0.12f, 0.25f),
        // used very often, so only change touches at the very edge
        KeyCode.SHIFT to Guard(0.06f, 0.06f),
        KeyCode.DELETE to Guard(0.05f, 0.05f),
        Constants.CODE_ENTER to Guard(0.06f, 0.06f),
    )
    /** the last guarded key that was typed */
    private var guardedCode = 0
    private var guardedTime = 0L
    /** the guarded key that was not typed because the touch was close to a different key */
    private var avoidedCode = 0
    private var keysSinceAvoided = 0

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
        // After restarting the device, the stored data can't be read until it's unlocked for the first time, trying it
        // would crash the keyboard. The keyboard is restarted when unlocking, see StuffReceiver.
        if (isUserLocked(context)) return null
        val costs = try {
            context.assets.open(LETTER_COSTS_ASSET).use { it.readBytes() }.takeIf { it.size == 27 * 27 * 26 }
        } catch (_: Exception) {
            null
        }
        val new = TypingModel(costs, personalLetters)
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
        prefs.getString("guards", "").orEmpty().split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == guards.size }
            ?.let { values -> guards.values.forEachIndexed { i, guard -> guard.margin = values[i].coerceIn(MIN_MARGIN, guard.maxMargin) } }
        try {
            File(context.filesDir, PERSONAL_LETTERS_FILE).takeIf { it.exists() }?.let { personalLetters.load(it.readBytes()) }
        } catch (_: Exception) { } // not important, will be learned again
        wordLearner = WordLearner(new, personalLetters).apply { onIntendedLetter = TypingStatistics::onChecked }
        model = new
        return new
    }

    private fun readOffsets(string: String?, offsets: Array<TypingModel.Offset>) {
        val values = string.orEmpty().split(",").mapNotNull { it.toFloatOrNull() }
        if (values.size % 3 != 0 || values.size > 3 * offsets.size) return
        // there were less layouts in older versions
        offsets.take(values.size / 3).forEachIndexed { i, offset ->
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
            putString("guards", guards.values.joinToString(",") { it.margin.toString() })
        }
        val bytes = personalLetters.toBytes()
        executor.execute {
            try {
                val temp = File(context.filesDir, "$PERSONAL_LETTERS_FILE.tmp")
                temp.writeBytes(bytes)
                temp.renameTo(File(context.filesDir, PERSONAL_LETTERS_FILE))
            } catch (_: Exception) { } // try again next time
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

    private fun getLayout(detector: KeyDetector): Int {
        val settings = Settings.getValues()
        val keyboard = detector.keyboard
        return when {
            settings.mIsFloatingKeyboard -> 4
            settings.mOneHandedModeEnabled -> if (settings.mOneHandedModeGravity == Gravity.LEFT) 2 else 3
            keyboard != null && keyboard.mOccupiedWidth > 2.5f * keyboard.mOccupiedHeight -> 1
            else -> 0
        }
    }

    private fun getGeometry(keyboard: Keyboard): WordLearner.Geometry {
        geometry?.let { if (geometryKeyboard === keyboard) return it }
        val new = WordLearner.Geometry(FloatArray(26), FloatArray(26), FloatArray(26), FloatArray(26))
        for (key in keyboard.sortedKeys) {
            val i = letterOf(key) - 1
            if (i < 0 || new.width[i] > 0f || key.width <= 0 || key.height <= 0) continue
            new.centerX[i] = key.x + key.width / 2f
            new.centerY[i] = key.y + key.height / 2f
            new.width[i] = key.width.toFloat()
            new.height[i] = key.height.toFloat()
        }
        geometry = new
        geometryKeyboard = keyboard
        return new
    }

    private fun getZone(touchX: Int, detector: KeyDetector) =
        (touchX * TypingModel.ZONES / (detector.keyboard?.mOccupiedWidth ?: 1).coerceAtLeast(1)).coerceIn(0, TypingModel.ZONES - 1)

    /**
     * @param isText whether normal text is entered (no password, web address or similar), and all previous letters are known
     * @return the key the user most likely wanted to hit
     */
    @JvmStatic
    fun correct(hitKey: Key, x: Int, y: Int, time: Long, isText: Boolean, detector: KeyDetector): Key {
        val model = getModel() ?: return hitKey
        if (letterOf(hitKey) == 0) return avoidMistake(hitKey, x, y, time, detector)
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

    /** while typing fast, touches at the border of e.g. comma or emoji key are meant for the letter or space bar next to it */
    private fun avoidMistake(hitKey: Key, x: Int, y: Int, time: Long, detector: KeyDetector): Key {
        val guard = guards[hitKey.code] ?: return hitKey
        if (!wasLetter || time - lastKeyTime !in 0..FAST_TYPING_INTERVAL) return hitKey
        val touchX = detector.getTouchX(x)
        val touchY = detector.getTouchY(y)
        var best = hitKey
        var bestDepth = guard.margin
        for (key in detector.keyboard?.getNearestKeys(touchX, touchY) ?: return hitKey) {
            if (letterOf(key) == 0 && key.code != Constants.CODE_SPACE) continue
            // only direct neighbors
            val isAbove = abs(key.y + key.height - hitKey.y) < hitKey.height / 3 && touchX >= key.x && touchX <= key.x + key.width
            val isLeft = abs(key.x + key.width - hitKey.x) < hitKey.width / 3
            val isRight = abs(hitKey.x + hitKey.width - key.x) < hitKey.width / 3
            val isBeside = (isLeft || isRight) && touchY >= key.y && touchY <= key.y + key.height
            // how far the finger is inside the key that was hit, seen from the other key
            val depth = when {
                isAbove -> (touchY - hitKey.y) / hitKey.height.coerceAtLeast(1).toFloat()
                isBeside && isLeft -> (touchX - hitKey.x) / hitKey.width.coerceAtLeast(1).toFloat()
                isBeside -> (hitKey.x + hitKey.width - touchX) / hitKey.width.coerceAtLeast(1).toFloat()
                else -> continue
            }
            if (depth < bestDepth) {
                best = key
                bestDepth = depth
            }
        }
        if (best !== hitKey) {
            TypingStatistics.count(Count.GUARDED)
            avoidedCode = hitKey.code
            keysSinceAvoided = 0
        }
        return best
    }

    /**
     * Learns whether keys other than letters are typed by mistake, i.e. whether the user undoes it immediately.
     * To be called for all keys, also if the keyboard does not contain letters.
     */
    @JvmStatic
    fun onAnyKey(code: Int, time: Long) {
        if (avoidedCode != 0) {
            // the key was avoided, but the user deletes the replacement and hits the key again: it was no mistake
            when (keysSinceAvoided++) {
                0 -> { } // this is the replacement
                1 -> if (code != KeyCode.DELETE) avoidedCode = 0
                else -> {
                    if (code == avoidedCode) {
                        guards[code]?.let { it.margin = (it.margin - 0.05f).coerceAtLeast(MIN_MARGIN) }
                        TypingStatistics.count(Count.GUARDED_WRONG)
                    }
                    avoidedCode = 0
                }
            }
        }
        val previous = guards[guardedCode]
        if (previous != null) {
            val isUndone = time - guardedTime < UNDO_INTERVAL && when (guardedCode) {
                ','.code, '.'.code -> code == KeyCode.DELETE
                KeyCode.EMOJI, KeyCode.SYMBOL_ALPHA -> code == KeyCode.ALPHA || code == KeyCode.SYMBOL_ALPHA
                KeyCode.LANGUAGE_SWITCH -> code == KeyCode.LANGUAGE_SWITCH
                else -> false
            }
            if (isUndone) TypingStatistics.count(Count.GUARD_MISSED)
            previous.margin = (previous.margin + if (isUndone) 0.03f else -0.003f).coerceIn(MIN_MARGIN, previous.maxMargin)
        }
        guardedCode = if (guards.containsKey(code)) code else 0
        guardedTime = time
    }

    /** forgets the previous letters, for passwords and if text was changed by something other than typing */
    @JvmStatic
    fun reset() {
        wasLetter = false
        isContextKnown = false
        model?.resetHistory()
    }

    /** to be called when the user starts or stops typing in a text field */
    @JvmStatic
    fun onInputChanged() {
        reset()
        if (wordLearner?.flush() == true) unsaved++
        if (unsaved > 0) model?.let { save(it) }
        TypingStatistics.saveIfChanged()
    }

    /**
     * To be called when a word is finished.
     * @param chosenWord the word after correction, or the suggestion that was chosen
     * @param isPicked whether the user has chosen a suggestion
     * @param learnLetters whether the order of letters in the word may be learned
     */
    @JvmStatic
    fun onWordCommitted(typedWord: String, chosenWord: String, isPicked: Boolean, learnLetters: Boolean) {
        TypingStatistics.count(Count.WORDS)
        if (isPicked && chosenWord.startsWith(typedWord, true) && chosenWord.length > typedWord.length)
            TypingStatistics.count(Count.COMPLETED)
        else if (!chosenWord.equals(typedWord, true))
            TypingStatistics.count(if (isPicked) Count.PICKED else Count.AUTO_CORRECTED)
        val learner = wordLearner ?: return
        val typed = lettersOf(typedWord)
        val chosen = lettersOf(chosenWord)
        if (typed == null || chosen == null) learner.onOther()
        else onLearned(learner.onCommit(typed, chosen, learnLetters && chosenWord.none { it.isWhitespace() }))
    }

    /** to be called after the user has chosen a suggestion */
    @JvmStatic
    fun onSuggestionPicked() {
        // next is the start of a new word
        reset()
        model?.addToHistory(0)
        isContextKnown = true
        lastKeyTime = SystemClock.uptimeMillis()
    }

    @JvmStatic
    fun onCorrectionReverted() {
        TypingStatistics.count(Count.REVERTED)
        wordLearner?.onRevert()
    }

    /** null if the word contains letters that are not a..z */
    private fun lettersOf(word: String): IntArray? {
        val letters = word.lowercase(Locale.ROOT).filter { it.isLetter() }
        if (letters.any { it !in 'a'..'z' }) return null
        return IntArray(letters.length) { letters[it] - 'a' + 1 }
    }

    /** to be called for each key typed, [x] and [y] are the position where the finger touched the screen, [duration] is in ms */
    @JvmStatic
    fun onKeyTyped(key: Key, x: Int, y: Int, time: Long, duration: Int, isRepeat: Boolean, detector: KeyDetector) {
        val model = getModel() ?: return
        val learner = wordLearner ?: return
        val keyboard = detector.keyboard ?: return
        if (time - lastKeyTime > CONTEXT_TIMEOUT) reset() // cursor may have changed
        val interval = time - lastKeyTime
        lastKeyTime = time
        val wasLetterBefore = wasLetter
        val letter = letterOf(key)
        wasLetter = letter != 0
        if (key.code == KeyCode.DELETE) {
            if (isRepeat) {
                TypingStatistics.count(Count.HELD_DELETES)
                reset()
                learner.discard()
                return
            }
            model.removeFromHistory()
            learner.onDelete()
            TypingStatistics.count(Count.DELETES)
            if (wasLetterBefore) TypingStatistics.count(Count.QUICK_DELETES)
            if (wasLetterBefore) mistakeRate += (1 - mistakeRate) * STYLE_LEARNING_RATE
            return
        }
        if (key.code == KeyCode.SHIFT) return // does not type anything
        if (wasLetterBefore) mistakeRate -= mistakeRate * STYLE_LEARNING_RATE
        model.addToHistory(letter)
        if (letter == 0) {
            isContextKnown = true
            learner.onOther()
            return
        }
        TypingStatistics.count(Count.LETTERS)
        if (wasLetterBefore) TypingStatistics.onInterval(interval)
        if (duration in 20..300) tapDuration += (duration - tapDuration) * STYLE_LEARNING_RATE
        val hit = detector.detectHitKey(x, y)?.let { letterOf(it) } ?: 0
        val touchX = detector.getTouchX(x)
        val tap = WordLearner.Tap(letter, if (hit == 0) letter else hit, touchX.toFloat(), detector.getTouchY(y).toFloat(),
            getLayout(detector), getZone(touchX, detector), getGeometry(keyboard),
            wasLetterBefore && interval < 200)
        onLearned(learner.onLetter(tap))
    }

    /** state of the engine for [TypingStatistics], only averages */
    fun describe(isIndonesian: Boolean): String? {
        val model = getModel() ?: return null
        fun Float.format() = String.format(Locale.ROOT, "%.2f", this)
        fun text(english: String, indonesian: String) = if (isIndonesian) indonesian else english
        return listOf(
            text("Tap duration", "Lama ketukan") + ": ${tapDuration.toInt()} ms",
            text("Delete rate", "Tingkat hapus") + ": ${mistakeRate.format()}",
            text("Trust", "Kepercayaan") + ": ${model.trust.format()}",
            text("Variance", "Sebaran") + ": ${model.varianceX.format()} x ${model.varianceY.format()}",
            text("Guards", "Pelindung") + ": " + guards.values.joinToString(" ") { it.margin.format() },
            text("Offset per zone", "Geser per zona") + ": " + model.zones.filter { it.weight > 0f }.joinToString(" ") { "${it.x.format()}/${it.y.format()}" },
        ).joinToString("\n")
    }

    private fun onLearned(learned: Boolean) {
        if (learned && ++unsaved >= SAVE_INTERVAL) model?.let { save(it) }
    }
}
