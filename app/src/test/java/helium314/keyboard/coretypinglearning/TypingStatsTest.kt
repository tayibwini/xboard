// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.coretypinglearning

import helium314.keyboard.coretypinglearning.TypingStats.Count
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TypingStatsTest {
    @Test fun countsAndRestores() {
        val stats = TypingStats()
        assertTrue(stats.isEmpty)
        stats.addChecked(0, 1, 1, 1, false) // right
        stats.addChecked(0, 19, 1, 1, true) // key s hit, engine changed it to a, a was intended
        stats.addChecked(1, 1, 19, 1, true) // key a hit, engine changed it to s, a was intended
        stats.addChecked(9, 19, 19, 1, false) // engine did nothing, but a was intended
        val new = TypingStats()
        new.load(stats.toString())
        assertEquals(stats.toString(), new.toString())
        assertFalse(new.isEmpty)
        assertEquals(4, new.get(Count.CHECKED))
        assertEquals(2, new.get(Count.WRONG_KEY))
        assertEquals(2, new.get(Count.WRONG_LETTER))
        assertEquals(1, new.get(Count.FAST_WRONG))
        assertEquals(2, new.get(Count.CHANGED))
        assertEquals(1, new.get(Count.CHANGED_RIGHT))
        assertEquals(1, new.get(Count.CHANGED_WRONG))
        assertTrue(new.report("1", 1, null, false).contains("a > s: 2"))
    }

    @Test fun ignoresBrokenData() {
        val stats = TypingStats()
        stats.load("LETTERS=1,x,3,4,5,6,7,8,9\nUNKNOWN=3\nPAIRS=99999:1,a:b,\nnonsense")
        assertEquals(26, stats.get(Count.LETTERS))
    }
}
