package com.omega.live.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitsTest {
    @Test
    fun stepsGrowDuringTheDayAndStartAgainTheNext() {
        val first = StepCount(0, 0, -1).next(10, 5000)
        assertEquals("nothing is known before the first reading", 0, first.steps)
        val later = first.next(10, 5600)
        assertEquals(600, later.steps)
        assertEquals(150, later.next(11, 5750).steps)
    }

    @Test
    fun restartingThePhoneLosesNoSteps() {
        val before = StepCount(10, 600, 5600)
        assertEquals(640, before.next(10, 40).steps)
    }

    @Test
    fun beadsGoThroughThreePhrases() {
        assertEquals("سبحان الله" to 0, beadPhrase(0))
        assertEquals("الحمد لله" to 0, beadPhrase(33))
        assertEquals("الله أكبر" to 33, beadPhrase(99))
        assertEquals("سبحان الله" to 0, beadPhrase(100))
    }

    @Test
    fun versesHaveOnlyStandardMarks() {
        assertTrue(VERSES.size > 60)
        for (verse in VERSES) assertTrue(verse.text, verse.text.none { it in "\u0656\u0657\u065E\u06E1" })
    }
}
