// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

/**
 * How often letters follow the two previous letters in the words the user writes, so slang and names are known too.
 * Contains counts only, words are not stored. Does not depend on Android.
 */
class PersonalLetters {
    val counts = ShortArray(CONTEXTS * TypingModel.LETTERS)
    private val totals = IntArray(CONTEXTS)

    fun total(context: Int) = totals[context]

    fun count(context: Int, letter: Int) = counts[context * TypingModel.LETTERS + letter - 1].toInt()

    /** [letters] are 1..26 */
    fun addWord(letters: IntArray) {
        if (letters.size < 2) return
        var beforeLast = 0
        var last = 0
        for (letter in letters) {
            add(beforeLast * 27 + last, letter)
            beforeLast = last
            last = letter
        }
    }

    private fun add(context: Int, letter: Int) {
        counts[context * TypingModel.LETTERS + letter - 1]++
        if (++totals[context] > MAX_TOTAL) {
            // halve, so new habits matter more than old ones
            val start = context * TypingModel.LETTERS
            for (i in start..<start + TypingModel.LETTERS) counts[i] = (counts[i] / 2).toShort()
            updateTotal(context)
        }
    }

    private fun updateTotal(context: Int) {
        val start = context * TypingModel.LETTERS
        totals[context] = (start..<start + TypingModel.LETTERS).sumOf { counts[it].toInt() }
    }

    fun load(bytes: ByteArray) {
        if (bytes.size != 2 * counts.size) return
        for (i in counts.indices)
            counts[i] = ((bytes[2 * i].toInt() and 0xff) or ((bytes[2 * i + 1].toInt() and 0xff) shl 8)).coerceIn(0, MAX_TOTAL).toShort()
        repeat(CONTEXTS) { updateTotal(it) }
    }

    fun toBytes() = ByteArray(2 * counts.size) { (counts[it / 2].toInt() shr (8 * (it % 2))).toByte() }

    companion object {
        const val CONTEXTS = 27 * 27
        private const val MAX_TOTAL = 400
    }
}
