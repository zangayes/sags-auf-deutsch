package com.sags.german.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatcherTest {
    private fun verdict(user: String, vararg accepted: String) = Matcher.check(listOf(user), accepted.toList()).verdict

    @Test fun exactIgnoringCaseAndPunctuation() =
        assertEquals(Verdict.CORRECT, verdict("das ist nicht mein bier", "Das ist nicht mein Bier."))

    @Test fun genderErrorIsNotCorrect() =
        assertEquals(Verdict.CLOSE, verdict("Das ist nicht meine Bier", "Das ist nicht mein Bier."))

    @Test fun droppedVerbEIsFine() =
        assertEquals(Verdict.CORRECT, verdict("Ich habe gerade viel um die Ohren", "Ich hab grad viel um die Ohren."))

    @Test fun contractionWithApostrophe() =
        assertEquals(Verdict.CORRECT, verdict("Wie geht es dir so", "Lange nicht gesehen! Wie geht's dir so?".substringAfter("! ")))

    @Test fun umlautSpellings() =
        assertEquals(Verdict.CORRECT, verdict("Drueck mir die Daumen", "Drück mir die Daumen!"))

    @Test fun picksBestAlternative() {
        val r = Matcher.check(listOf("Hört sich gut an"), listOf("Klingt gut!", "Hört sich gut an!"))
        assertEquals(Verdict.CORRECT, r.verdict)
        assertEquals("Hört sich gut an!", r.best)
    }

    @Test fun unrelatedIsWrong() =
        assertEquals(Verdict.WRONG, verdict("Ich gehe nach Hause", "Das ist nicht mein Bier."))

    @Test fun diffHighlightsWrongEnding() {
        val d = Matcher.wordDiff("Das ist nicht meine Bier", "Das ist nicht mein Bier.")
        assertEquals(listOf(true, true, true, false, true), d.map { it.second })
    }

    @Test fun diffHandlesApostropheWords() {
        val d = Matcher.wordDiff("wie geht es dir", "Wie geht's dir?")
        assertTrue(d.all { it.second })
    }

    @Test fun gapWord() {
        assertEquals(Verdict.CORRECT, Matcher.checkWord("schlauch", "Schlauch"))
        assertEquals(Verdict.CLOSE, Matcher.checkWord("Schlach", "Schlauch"))
        assertEquals(Verdict.WRONG, Matcher.checkWord("Holzweg", "Schlauch"))
        assertFalse(Matcher.checkWord("dich", "dir") == Verdict.CORRECT)
    }
}
