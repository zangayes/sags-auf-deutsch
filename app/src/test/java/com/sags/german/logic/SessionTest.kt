package com.sags.german.logic

import com.sags.german.data.Card
import com.sags.german.data.Srs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SessionTest {
    private fun card(i: Int) = Card("c$i", "friends", "en $i", null, listOf("de $i"), null, null, emptyList())

    @Test fun reviewsTakeAtMostAThirdOfARound() {
        val cards = (1..100).map { card(it) }
        // 50 sentences are due today, 50 are new
        val srs = (1..50).associate { "c$it" to Srs(1, 100L) }
        val round = SessionBuilder.build(cards, srs, Mode.WRITE, 10, today = 100L, rnd = Random(1))
        assertEquals(10, round.size)
        val reviews = round.count { it.card.id in srs }
        assertTrue("reviews: $reviews", reviews <= 3)
    }

    @Test fun nothingDueMeansAllNew() {
        val cards = (1..30).map { card(it) }
        val srs = (1..10).associate { "c$it" to Srs(3, 200L) } // known, due far in the future
        val round = SessionBuilder.build(cards, srs, Mode.WRITE, 10, today = 100L, rnd = Random(2))
        assertTrue(round.none { it.card.id in srs })
    }
}
