// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Decides which letter was meant when the finger lands near the border of a key. Does not depend on Android.
 *
 * - The typical position for each letter is learned, because fingers don't hit the center of the keys.
 * - Close to a border, the letters typed before are considered, e.g. after "ya" an "n" is more likely than a "b".
 * - Hitting a key near its center always types this key, whatever is likely.
 *
 * All positions are relative to key size. [letterCosts] contains -32 * ln(probability) for a letter depending on the
 * two previous letters (index 0 is start of word), see tools/letter_costs.py.
 */
class TypingModel(private val letterCosts: ByteArray?, private val personalLetters: PersonalLetters? = null) {
    class Candidate(val letter: Int, val centerX: Float, val centerY: Float, val width: Float, val height: Float)

    /** average offset from key center, [weight] is the number of taps it is based on (limited, so it keeps adapting) */
    class Offset(var x: Float = 0f, var y: Float = 0f, var weight: Float = 0f) {
        fun add(newX: Float, newY: Float, amount: Float, limit: Float) {
            weight = (weight + amount).coerceAtMost(limit)
            x += (newX - x) * amount / weight
            y += (newY - y) * amount / weight
        }
    }

    // layouts: normal, wide, one-handed left, one-handed right, floating. 3 parts of the keyboard resp. 26 letters each
    val zones = Array(LAYOUTS * ZONES) { Offset() }
    val keys = Array(LAYOUTS * LETTERS) { Offset() }

    /** variance of the position when hitting keys */
    var varianceX = DEFAULT_VARIANCE_X
    var varianceY = DEFAULT_VARIANCE_Y

    /** how much previous letters may influence the decision, reduced if the user rejects such decisions */
    var trust = 1f

    private val history = StringBuilder()

    fun resetHistory() = history.clear()

    /** letter code 1..26, or 0 for anything that is not a letter */
    fun addToHistory(letter: Int) {
        if (history.length >= 32) history.deleteCharAt(0)
        history.append(letter.toChar())
    }

    fun removeFromHistory() {
        if (history.isNotEmpty()) history.deleteCharAt(history.length - 1)
    }

    private fun previous(index: Int) = if (history.length >= index) history[history.length - index].code else 0

    private fun cost(letter: Int): Float {
        if (letterCosts == null) return 0f
        val last = previous(1)
        val beforeLast = if (last == 0) 0 else previous(2)
        val context = beforeLast * 27 + last
        val general = letterCosts[context * LETTERS + letter - 1].toInt() and 0xff
        val total = personalLetters?.total(context) ?: 0
        if (total == 0) return general / 32f
        val personal = personalLetters!!.count(context, letter)
        return -ln((personal + PERSONAL_PRIOR * PROBABILITIES[general]) / (total + PERSONAL_PRIOR))
    }

    private fun offsetX(letter: Int, layout: Int, zone: Int) = combine(letter, layout, zone) { it.x }
    private fun offsetY(letter: Int, layout: Int, zone: Int) = combine(letter, layout, zone) { it.y }

    /** rarely used letters mostly rely on the average of their part of the keyboard */
    private inline fun combine(letter: Int, layout: Int, zone: Int, value: (Offset) -> Float): Float {
        val area = zones[layout * ZONES + zone]
        val areaValue = value(area) * area.weight / (area.weight + 15f)
        val key = keys[layout * LETTERS + letter - 1]
        val keyFactor = key.weight / (key.weight + 12f)
        return (areaValue + (value(key) - areaValue) * keyFactor).coerceIn(-MAX_OFFSET, MAX_OFFSET)
    }

    /**
     * @param hit the letter whose key was hit
     * @param useContext whether the previous letters are known
     * @return the letter that most likely was intended
     */
    fun choose(hit: Candidate, candidates: List<Candidate>, x: Float, y: Float, layout: Int, zone: Int, useContext: Boolean): Candidate {
        val hitX = abs((x - hit.centerX) / hit.width)
        val hitY = abs((y - hit.centerY) / hit.height)
        if (hitX < CENTER_X && hitY < CENTER_Y) return hit
        val factor = if (useContext) CONTEXT_WEIGHT * trust else 0f
        var best = hit
        var bestScore = Float.MAX_VALUE
        for (c in candidates) {
            val dx = (x - c.centerX) / c.width - offsetX(c.letter, layout, zone)
            val dy = (y - c.centerY) / c.height - offsetY(c.letter, layout, zone)
            if (abs(dx) > MAX_DISTANCE || abs(dy) > MAX_DISTANCE) continue
            var score = dx * dx / (2 * varianceX) + dy * dy / (2 * varianceY) + factor * cost(c.letter)
            if (c.letter == hit.letter) score -= HIT_BONUS
            if (score < bestScore) {
                bestScore = score
                best = c
            }
        }
        return best
    }

    /** [x] and [y] are relative to the key, returns false if this is too far away. [amount] is larger than 1 if it's certain that the letter was intended */
    fun learn(letter: Int, x: Float, y: Float, layout: Int, zone: Int, amount: Float = 1f): Boolean {
        if (abs(x) > MAX_LEARN_DISTANCE || abs(y) > MAX_LEARN_DISTANCE) return false
        val dx = x - offsetX(letter, layout, zone)
        val dy = y - offsetY(letter, layout, zone)
        varianceX = (varianceX + (dx * dx - varianceX) * 0.005f).coerceIn(0.03f, 0.12f)
        varianceY = (varianceY + (dy * dy - varianceY) * 0.005f).coerceIn(0.02f, 0.10f)
        zones[layout * ZONES + zone].add(x, y, amount, 150f)
        keys[layout * LETTERS + letter - 1].add(x, y, amount, 60f)
        return true
    }

    fun onDecisionAccepted() { trust += (1f - trust) * 0.03f }

    fun onDecisionRejected() { trust = max(MIN_TRUST, trust * 0.85f) }

    companion object {
        const val LAYOUTS = 5
        const val ZONES = 3
        const val LETTERS = 26
        const val DEFAULT_VARIANCE_X = 0.07f
        const val DEFAULT_VARIANCE_Y = 0.05f
        private val PROBABILITIES = FloatArray(256) { exp(-it / 32f) }
        /** how many letters the user has to type until personal letters count as much as general ones */
        private const val PERSONAL_PRIOR = 8f
        private const val MIN_TRUST = 0.3f
        private const val MAX_OFFSET = 0.3f
        private const val MAX_DISTANCE = 1.1f
        private const val MAX_LEARN_DISTANCE = 0.9f
        /** key area where previous letters and learned offsets are ignored, distance from center */
        private const val CENTER_X = 0.25f
        private const val CENTER_Y = 0.25f
        private const val CONTEXT_WEIGHT = 0.9f
        /** in doubt prefer the key that was hit */
        private const val HIT_BONUS = 1f
    }
}
