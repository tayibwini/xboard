// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

import java.text.BreakIterator

/** Deleting whole words while the delete key is held. Does not depend on Android. */
object HeldDelete {
    /** if there was no further deletion for this time (ms), the key is not held any more */
    const val END_TIMEOUT = 320L
    /** deletions must not follow faster than this (ms) */
    const val MIN_INTERVAL = 60L
    private const val FIRST_INTERVAL = 220
    private const val LAST_INTERVAL = 110

    /** time (ms) until the next word is deleted, gets faster the longer the key is held */
    @JvmStatic
    fun getInterval(repeatCount: Int) = (FIRST_INTERVAL - 14 * (repeatCount - 2).coerceAtLeast(0)).coerceAtLeast(LAST_INTERVAL)

    private fun isWordCharacter(codePoint: Int) = Character.isLetterOrDigit(codePoint)
            || Character.getType(codePoint).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }

    /**
     * @return how many characters to delete at the end of [text]: the last word and spaces after it. Punctuation, emojis
     * and line breaks are deleted separately, so the user does not lose more than expected.
     */
    @JvmStatic
    fun getLength(text: CharSequence): Int {
        var start = text.length
        while (start > 0 && text[start - 1] != '\n' && Character.isWhitespace(text[start - 1])) start--
        if (start == 0) return text.length
        if (text[start - 1] == '\n') return if (start == text.length) 1 else text.length - start
        val last = Character.codePointBefore(text, start)
        if (isWordCharacter(last)) {
            while (start > 0) {
                val codePoint = Character.codePointBefore(text, start)
                val length = Character.charCount(codePoint)
                // don't, kupu-kupu: connected if there is a letter on both sides
                val isConnector = (codePoint == '\''.code || codePoint == '’'.code || codePoint == '-'.code || codePoint == '_'.code)
                        && start - length > 0 && isWordCharacter(Character.codePointBefore(text, start - length))
                if (!isWordCharacter(codePoint) && !isConnector) break
                start -= length
            }
        } else if (last < 0x2000) {
            // same punctuation repeated, e.g. ... or !!!
            while (start > 0 && text[start - 1].code == last) start--
        } else {
            val iterator = BreakIterator.getCharacterInstance()
            iterator.setText(text.substring(0, start))
            iterator.last()
            start = iterator.previous().coerceAtLeast(0)
        }
        return (text.length - start).coerceAtLeast(1)
    }
}
