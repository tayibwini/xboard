// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.xboard

/** Makes sure that nothing the user has typed gets into the log. Does not depend on Android. */
object LogText {
    private val quoted = Regex("\"[^\"]*\"|“[^”]*”|\\[.*]|(?<![A-Za-z])'[^']*'")
    private val afterWord = Regex("\\b(words?|text|entry for|NgramContext|clip|label)\\b(?:\\s*[:=]\\s*|\\s+).*", RegexOption.IGNORE_CASE)

    /** info messages are only used from these classes, others may contain words */
    private val infoTags = setOf("LatinIME", "startup", "Settings", "SystemBroadcastReceiver", "StuffReceiver", "FoldableUtils",
        "InputAttributes", "RichInputConnection", "KeyboardSwitcher", "RichInputMethodManager", "DictionaryFacilitatorImpl")

    /** @return the text for a line of the normal app log, or null if it should not be recorded */
    fun fromAppLog(level: Char, tag: String?, message: String): String? = when (level) {
        'W', 'E', 'F' -> "$level $tag: ${redact(message)}"
        'I' -> if (tag in infoTags && !message.startsWith("  ")) "I $tag: ${redact(message)}" else null
        else -> null
    }

    /** removes everything that may be typed text, but keeps stack traces readable */
    fun redact(message: String): String = message.lines().joinToString("\n") { line ->
        if (stackFrame.matches(line)) line
        else line.replace(quoted, "…").replace(afterWord) { it.groupValues[1] + " …" }
    }
    private val stackFrame = Regex("\\s*(at [\\w.$<>/]+\\(.*\\)|\\.\\.\\. \\d+ (more|common frames omitted))")

    /** letters, digits and symbols are not distinguished, common punctuation is necessary for finding problems with spaces */
    fun describeKey(codePoint: Int, keyCode: Int): String = when {
        codePoint == ' '.code -> "space"
        codePoint == '\n'.code -> "enter"
        codePoint > 0 && codePoint < 128 && codePoint.toChar() in ".,;:!?'\"-()/@" -> "'${codePoint.toChar()}'"
        codePoint > 0 && Character.isLetter(codePoint) -> "letter"
        codePoint > 0 && Character.isDigit(codePoint) -> "digit"
        codePoint > 0 -> "symbol"
        else -> when (keyCode) {
            -7 -> "delete"
            -11 -> "shift"
            else -> "function $keyCode"
        }
    }
}
