// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

/** Decides about the automatic space after punctuation that does not directly follow a word being typed. Does not depend on Android. */
object PunctuationSpace {
    private const val SENTENCE = ".,;:!?)]}"
    /** after a space other symbols may start something, e.g. :D or .net */
    private const val AFTER_SPACE = ",!?"
    /** used inside numbers */
    private const val NUMBER = ".,:"
    private const val CLOSING = ".,;:!?)]}\"'”’%…"

    /** @param previous the code point before the punctuation */
    @JvmStatic
    fun isWanted(punctuation: Int, previous: Int): Boolean = when {
        previous <= 0 || previous == '\n'.code -> false
        previous == ' '.code -> contains(AFTER_SPACE, punctuation)
        !contains(SENTENCE, punctuation) -> false
        else -> Character.isLetterOrDigit(previous) || contains(CLOSING, previous) || Character.getType(previous) == Character.OTHER_SYMBOL.toInt()
    }

    /** @return whether [next] continues a number like 1.5, 10:30 or 10.000 */
    @JvmStatic
    fun isInsideNumber(beforePunctuation: Int, punctuation: Int, next: Int) =
        Character.isDigit(beforePunctuation) && contains(NUMBER, punctuation) && Character.isDigit(next)

    /** @return whether the space can be inserted right after [punctuation], without waiting for the next letter */
    @JvmStatic
    fun canBeImmediate(punctuation: Int, previous: Int) =
        contains(SENTENCE, punctuation) && !(Character.isDigit(previous) && contains(NUMBER, punctuation))

    /** @return whether an immediately inserted space needs to be removed before typing [next], e.g. for more punctuation */
    @JvmStatic
    fun replacesSpace(next: Int) = next > 0 && !Character.isLetterOrDigit(next)

    private fun contains(characters: String, codePoint: Int) = characters.any { it.code == codePoint }
}
