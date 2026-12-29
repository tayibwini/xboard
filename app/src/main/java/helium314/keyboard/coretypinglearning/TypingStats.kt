// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import java.util.Locale

/**
 * Counters for checking how well CoreTypingLearning works. Contains only numbers and how often one letter was typed
 * instead of another one, never words or the order of letters. Does not depend on Android.
 */
class TypingStats {
    // names are used for storage
    enum class Count {
        /** typed letters */ LETTERS,
        /** single delete after a letter */ QUICK_DELETES,
        /** all single deletes */ DELETES,
        /** deletions while holding the delete key */ HELD_DELETES,
        WORDS, AUTO_CORRECTED, REVERTED,
        /** suggestion replaced what was typed */ PICKED,
        /** suggestion for completing the word or as next word */ COMPLETED,
        /** letters where the intended one is known */ CHECKED,
        /** key below the finger was not the intended one */ WRONG_KEY,
        /** letter after adjustment by the engine was not the intended one */ WRONG_LETTER,
        /** letters changed by the engine */ CHANGED,
        /** changed, and this was correct */ CHANGED_RIGHT,
        /** changed, but the key below the finger was correct */ CHANGED_WRONG,
        FAST_CHECKED, FAST_WRONG,
        /** touch was moved from a function key to its neighbor */ GUARDED,
        /** ... but the user wanted the function key */ GUARDED_WRONG,
        /** function key was undone immediately */ GUARD_MISSED,
        /** touches ignored because the screen reported them twice */ BOUNCES,
        /** letters by time since the previous letter */ BELOW_100, BELOW_150, BELOW_200, BELOW_300, BELOW_450, SLOWER,
    }

    private val counts = Array(DAYS) { IntArray(Count.entries.size) }
    /** index is 27 * intended + typed */
    private val confusions = IntArray(27 * 27)

    val isEmpty get() = counts.all { day -> day.all { it == 0 } }

    /** last day with any numbers, starting with 0 */
    val lastDay get() = counts.indexOfLast { day -> day.any { it != 0 } }.coerceAtLeast(0)

    fun add(day: Int, count: Count) {
        counts[day.coerceIn(0, DAYS - 1)][count.ordinal]++
    }

    fun addInterval(day: Int, interval: Long) = add(day, when {
        interval < 100 -> Count.BELOW_100
        interval < 150 -> Count.BELOW_150
        interval < 200 -> Count.BELOW_200
        interval < 300 -> Count.BELOW_300
        interval < 450 -> Count.BELOW_450
        else -> Count.SLOWER
    })

    /** @param hit letter below the finger, @param typed letter chosen by the engine, letters are 1..26 */
    fun addChecked(day: Int, hit: Int, typed: Int, intended: Int, isFast: Boolean) {
        add(day, Count.CHECKED)
        if (isFast) add(day, Count.FAST_CHECKED)
        if (hit != intended) add(day, Count.WRONG_KEY)
        if (typed != intended) {
            add(day, Count.WRONG_LETTER)
            if (isFast) add(day, Count.FAST_WRONG)
            confusions[27 * intended + typed]++
        }
        if (hit == typed) return
        add(day, Count.CHANGED)
        if (typed == intended) add(day, Count.CHANGED_RIGHT)
        else if (hit == intended) add(day, Count.CHANGED_WRONG)
    }

    fun clear() {
        counts.forEach { it.fill(0) }
        confusions.fill(0)
    }

    fun get(count: Count) = counts.sumOf { it[count.ordinal] }

    override fun toString(): String {
        val lines = Count.entries.map { count -> count.name + "=" + counts.joinToString(",") { it[count.ordinal].toString() } }
        val pairs = confusions.indices.filter { confusions[it] > 0 }.joinToString(",") { "$it:${confusions[it]}" }
        return (lines + "PAIRS=$pairs").joinToString("\n")
    }

    /** replaces the content with a string created by [toString], ignores everything unknown */
    fun load(string: String) {
        clear()
        for (line in string.lines()) {
            val name = line.substringBefore('=')
            val values = line.substringAfter('=', "").split(",")
            if (name == "PAIRS") {
                for (pair in values) {
                    val i = pair.substringBefore(':').toIntOrNull() ?: continue
                    if (i in confusions.indices) confusions[i] = pair.substringAfter(':').toIntOrNull() ?: 0
                }
                continue
            }
            val count = Count.entries.firstOrNull { it.name == name } ?: continue
            values.take(DAYS).forEachIndexed { day, value -> counts[day][count.ordinal] = value.toIntOrNull() ?: 0 }
        }
    }

    /** text for reading and sharing, [engine] describes the current state of the engine. Indonesian or English */
    fun report(version: String, days: Int, engine: String?, isIndonesian: Boolean): String {
        fun percent(part: Int, all: Int) =
            if (all == 0) "-" else String.format(if (isIndonesian) Locale.forLanguageTag("id") else Locale.ROOT, "%.1f%%", 100f * part / all)
        fun line(name: String, count: Count, all: Count) = "$name: ${get(count)} (${percent(get(count), get(all))})"
        fun text(english: String, indonesian: String) = if (isIndonesian) indonesian else english
        return buildList {
            add(text("Xboard typing statistics $version", "Statistik mengetik Xboard $version"))
            add(text("Day ${days.coerceIn(1, DAYS)} of $DAYS", "Hari ke-${days.coerceIn(1, DAYS)} dari $DAYS"))
            add("")
            add(text("TYPING", "KETIKAN"))
            add(text("Letters: ${get(Count.LETTERS)}", "Huruf: ${get(Count.LETTERS)}"))
            add(text("Words: ${get(Count.WORDS)}", "Kata: ${get(Count.WORDS)}"))
            add(line(text("Delete after a letter", "Hapus setelah huruf"), Count.QUICK_DELETES, Count.LETTERS))
            add(text("All deletes: ${get(Count.DELETES)}", "Semua hapus: ${get(Count.DELETES)}"))
            add(text("Deletes while holding: ${get(Count.HELD_DELETES)}", "Hapus saat ditahan: ${get(Count.HELD_DELETES)}"))
            add("")
            add(text("WORDS", "KATA"))
            add(line(text("Autocorrected", "Dikoreksi otomatis"), Count.AUTO_CORRECTED, Count.WORDS))
            add(line(text("Corrections undone", "Koreksi dibatalkan"), Count.REVERTED, Count.AUTO_CORRECTED))
            add(line(text("Suggestions as correction", "Saran sebagai perbaikan"), Count.PICKED, Count.WORDS))
            add(line(text("Suggestions as completion", "Saran sebagai lanjutan"), Count.COMPLETED, Count.WORDS))
            add("")
            add(text("LETTER ACCURACY (only mistakes that were corrected)", "KETEPATAN HURUF (hanya salah yang diperbaiki)"))
            add(text("Letters checked: ${get(Count.CHECKED)}", "Huruf diperiksa: ${get(Count.CHECKED)}"))
            add(line(text("Wrong key hit", "Tombol yang kena salah"), Count.WRONG_KEY, Count.CHECKED))
            add(line(text("Still wrong after the engine", "Masih salah setelah mesin"), Count.WRONG_LETTER, Count.CHECKED))
            add(line(text("Wrong while typing fast", "Salah saat mengetik cepat"), Count.FAST_WRONG, Count.FAST_CHECKED))
            add(line(text("Changed by the engine", "Diubah mesin"), Count.CHANGED, Count.CHECKED))
            add(line(text("Changed correctly", "Diubah dan tepat"), Count.CHANGED_RIGHT, Count.CHANGED))
            add(line(text("Changed by mistake", "Diubah tapi keliru"), Count.CHANGED_WRONG, Count.CHANGED))
            add("")
            add(text("ACCIDENTAL TOUCHES", "SALAH PENCET"))
            add(text("Function keys prevented: ${get(Count.GUARDED)}", "Tombol fungsi dicegah: ${get(Count.GUARDED)}"))
            add(line(text("Prevented by mistake", "Dicegah tapi keliru"), Count.GUARDED_WRONG, Count.GUARDED))
            add(text("Function keys undone immediately: ${get(Count.GUARD_MISSED)}", "Tombol fungsi langsung dibatalkan: ${get(Count.GUARD_MISSED)}"))
            add(text("Double touches ignored: ${get(Count.BOUNCES)}", "Sentuhan ganda diabaikan: ${get(Count.BOUNCES)}"))
            add("")
            add(text("TIME BETWEEN LETTERS (ms)", "JEDA ANTARHURUF (ms)"))
            val speeds = listOf("<100" to Count.BELOW_100, "100-149" to Count.BELOW_150, "150-199" to Count.BELOW_200,
                "200-299" to Count.BELOW_300, "300-449" to Count.BELOW_450, "450+" to Count.SLOWER)
            val all = speeds.sumOf { get(it.second) }
            speeds.forEach { add("${it.first}: ${percent(get(it.second), all)}") }
            // single mistakes are not useful
            val pairs = confusions.indices.filter { confusions[it] > 1 }.sortedByDescending { confusions[it] }.take(MAX_PAIRS)
            if (pairs.isNotEmpty()) {
                add("")
                add(text("OFTEN MIXED UP (intended > typed)", "SERING TERTUKAR (maksud > terketik)"))
                pairs.forEach { add("${'a' + it / 27 - 1} > ${'a' + it % 27 - 1}: ${confusions[it]}") }
            }
            add("")
            add(text("PER DAY (letters, delete after a letter, wrong after the engine)", "PER HARI (huruf, hapus setelah huruf, salah setelah mesin)"))
            counts.forEachIndexed { i, day ->
                val letters = day[Count.LETTERS.ordinal]
                if (letters > 0) add("${i + 1}: $letters, ${percent(day[Count.QUICK_DELETES.ordinal], letters)}, "
                        + percent(day[Count.WRONG_LETTER.ordinal], day[Count.CHECKED.ordinal]))
            }
            if (engine != null) {
                add("")
                add(text("STATE OF THE ENGINE", "KEADAAN MESIN"))
                add(engine)
            }
        }.joinToString("\n")
    }

    companion object {
        const val DAYS = 7
        private const val MAX_PAIRS = 15
    }
}
