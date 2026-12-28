// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import kotlin.math.abs

/**
 * Learns from complete words instead of single letters: only when a word is finished it's known which letters were
 * intended, because typos may be corrected later or by choosing a suggestion. Does not depend on Android.
 *
 * Words are kept in memory until some more words are written, and are dropped if the user deletes them.
 */
class WordLearner(private val model: TypingModel, private val personalLetters: PersonalLetters) {
    /** centers and sizes of the letter keys, index is letter - 1 */
    class Geometry(val centerX: FloatArray, val centerY: FloatArray, val width: FloatArray, val height: FloatArray)

    /** @param typed the letter that was typed, @param hit the letter whose key was hit */
    class Tap(val typed: Int, val hit: Int, val x: Float, val y: Float, val layout: Int, val zone: Int, val geometry: Geometry,
              val isFast: Boolean = false)

    private class Deleted(val tap: Tap, val index: Int)

    private class Word(val typed: IntArray, val taps: List<Tap>, val deleted: List<Deleted>, val chosen: IntArray, val learnLetters: Boolean)

    /** called for each letter when it's known which one was intended, for statistics only */
    var onIntendedLetter: ((tap: Tap, intended: Int) -> Unit)? = null

    private val taps = ArrayList<Tap>()
    private val deleted = ArrayList<Deleted>()
    private val pending = ArrayDeque<Word>()
    private var isClosed = false
    private var deletesUntilPendingWord = 1

    /** @return whether something was learned */
    fun onLetter(tap: Tap): Boolean {
        var learned = false
        if (isClosed) {
            // no word was committed, happens if suggestions are off
            if (taps.isNotEmpty()) learned = finish(IntArray(taps.size) { taps[it].typed }, false)
            clearWord()
        }
        if (taps.size >= MAX_WORD_LENGTH) clearWord()
        taps.add(tap)
        deletesUntilPendingWord = 1
        return learned
    }

    /** something that is not a letter was typed */
    fun onOther() {
        isClosed = true
        deletesUntilPendingWord = 1
    }

    fun onDelete() {
        if (!isClosed && taps.isNotEmpty()) {
            val tap = taps.removeAt(taps.lastIndex)
            // only the first attempt for each position
            if (deleted.none { it.index == taps.size }) deleted.add(Deleted(tap, taps.size))
            return
        }
        clearWord()
        if (pending.isEmpty()) return
        // the first delete removes the space, the next one changes the word
        if (deletesUntilPendingWord-- > 0) return
        deletesUntilPendingWord = pending.removeLast().chosen.size
    }

    /**
     * To be called when a word is finished.
     * @param typed letters of the word as typed
     * @param chosen letters after correction, or of the suggestion that was chosen
     * @return whether something was learned
     */
    fun onCommit(typed: IntArray, chosen: IntArray, learnLetters: Boolean): Boolean {
        // there may be older taps if the user has moved the cursor
        val extra = taps.size - typed.size
        val isKnown = typed.isNotEmpty() && extra >= 0 && typed.indices.all { taps[extra + it].typed == typed[it] }
        if (isKnown && extra > 0) {
            taps.subList(0, extra).clear()
            deleted.clear()
        }
        val learned = isKnown && finish(chosen, learnLetters)
        clearWord()
        return learned
    }

    /** the last correction was undone, so the word was meant as typed */
    fun onRevert() {
        val word = pending.removeLastOrNull() ?: return
        pending.addLast(Word(word.typed, word.taps, word.deleted, word.typed, word.learnLetters))
        deletesUntilPendingWord = 1
    }

    /** forgets the current word, e.g. if many letters were deleted at once */
    fun discard() {
        clearWord()
        pending.removeLastOrNull()
        deletesUntilPendingWord = 1
    }

    /** learn everything that is still waiting, to be called when the user has finished the text */
    fun flush(): Boolean {
        clearWord()
        val learned = pending.isNotEmpty()
        while (pending.isNotEmpty()) learn(pending.removeFirst())
        return learned
    }

    private fun clearWord() {
        taps.clear()
        deleted.clear()
        isClosed = false
    }

    private fun finish(chosen: IntArray, learnLetters: Boolean): Boolean {
        pending.addLast(Word(IntArray(taps.size) { taps[it].typed }, taps.toList(), deleted.toList(), chosen, learnLetters))
        if (pending.size <= MAX_PENDING) return false
        learn(pending.removeFirst())
        return true
    }

    private fun learn(word: Word) {
        if (word.learnLetters) personalLetters.addWord(word.chosen)
        val intended = align(word.typed, word.chosen) ?: return // completely different word
        word.taps.forEachIndexed { i, tap ->
            if (intended[i] != 0) learn(tap, intended[i], if (intended[i] == tap.typed) 1f else CORRECTED_WEIGHT)
        }
        if (word.typed.size != word.chosen.size) return
        for (d in word.deleted) {
            val letter = word.chosen.getOrNull(d.index) ?: continue
            if (letter != d.tap.typed) learn(d.tap, letter, CORRECTED_WEIGHT)
        }
    }

    private fun learn(tap: Tap, letter: Int, amount: Float) {
        val g = tap.geometry
        if (g.width[letter - 1] <= 0f) return // letter does not exist on this keyboard
        val x = (tap.x - g.centerX[letter - 1]) / g.width[letter - 1]
        val y = (tap.y - g.centerY[letter - 1]) / g.height[letter - 1]
        // also mistakes that are too far away for learning, but not if the letter is somewhere else (wrong spelling)
        if (abs(x) < STATISTICS_DISTANCE && abs(y) < STATISTICS_DISTANCE) onIntendedLetter?.invoke(tap, letter)
        if (!model.learn(letter, x, y, tap.layout, tap.zone, amount)) return // too far away, not a typing mistake
        if (tap.typed == tap.hit) return
        if (letter == tap.typed) model.onDecisionAccepted()
        else if (letter == tap.hit) model.onDecisionRejected()
    }

    companion object {
        private const val MAX_WORD_LENGTH = 40
        private const val MAX_PENDING = 2
        /** in key sizes, direct neighbors only */
        private const val STATISTICS_DISTANCE = 1.6f
        private const val CORRECTED_WEIGHT = 1.5f

        /**
         * Finds the letter of [chosen] that belongs to each letter of [typed], 0 if there is none (superfluous letter).
         * @return null if the words are too different
         */
        fun align(typed: IntArray, chosen: IntArray): IntArray? {
            if (typed.contentEquals(chosen)) return typed
            if (abs(typed.size - chosen.size) > 2) return null
            val cost = Array(typed.size + 1) { i -> IntArray(chosen.size + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
            for (i in 1..typed.size) for (j in 1..chosen.size)
                cost[i][j] = minOf(cost[i - 1][j - 1] + (if (typed[i - 1] == chosen[j - 1]) 0 else 1), cost[i - 1][j] + 1, cost[i][j - 1] + 1)
            if (cost[typed.size][chosen.size] > maxOf(1, chosen.size / 3)) return null
            val result = IntArray(typed.size)
            var i = typed.size
            var j = chosen.size
            while (i > 0 && j > 0) {
                if (cost[i][j] == cost[i - 1][j - 1] + (if (typed[i - 1] == chosen[j - 1]) 0 else 1)) result[--i] = chosen[--j]
                else if (cost[i][j] == cost[i - 1][j] + 1) i--
                else j--
            }
            return result
        }
    }
}
