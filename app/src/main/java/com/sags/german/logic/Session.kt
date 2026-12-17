package com.sags.german.logic

import com.sags.german.data.Card
import com.sags.german.data.Srs
import kotlin.random.Random

enum class ExType { TRANSLATE, GAP_CHOICE, GAP_TYPE }

enum class Mode(val title: String, val desc: String) {
    MIX("Mix", "Sentences and words, shuffled"),
    SPEAK("Speak", "Say each sentence out loud"),
    WRITE("Write", "Type each full sentence"),
    WORDS("Words", "Fill in the missing word"),
}

data class Item(val card: Card, val type: ExType, val options: List<String> = emptyList())

object SessionBuilder {

    fun build(
        cards: List<Card>,
        srs: Map<String, Srs>,
        mode: Mode,
        size: Int,
        today: Long,
        rnd: Random = Random.Default,
    ): List<Item> {
        val pool = if (mode == Mode.WORDS) cards.filter { it.hasGap } else cards
        if (pool.isEmpty()) return emptyList()

        val due = pool.filter { srs[it.id]?.let { s -> s.due <= today } == true }
            .sortedBy { srs[it.id]!!.due }
            // reviews take at most a third of a round, so most of it is new material
            .take((size * 0.35).toInt().coerceAtLeast(1))
        val chosen = LinkedHashSet<Card>(due)

        // New cards: built-in ones in a shuffled order, AI-generated ones first since you asked for them.
        val fresh = pool.filter { it.id !in srs }.shuffled(rnd).sortedByDescending { it.custom }
        for (c in fresh) { if (chosen.size >= size) break; chosen += c }

        // Still short (everything seen and nothing due)? Review the weakest known cards.
        if (chosen.size < size) {
            val rest = pool.filter { it !in chosen }
                .sortedWith(compareBy<Card> { srs[it.id]?.box ?: 0 }.thenBy { rnd.nextInt() })
            for (c in rest) { if (chosen.size >= size) break; chosen += c }
        }

        return chosen.shuffled(rnd).map { makeItem(it, mode, rnd) }
    }

    fun makeItem(card: Card, mode: Mode, rnd: Random = Random.Default): Item {
        val type = if (mode == Mode.WORDS && !card.hasGap) ExType.TRANSLATE else when (mode) {
            Mode.SPEAK, Mode.WRITE -> ExType.TRANSLATE
            Mode.WORDS -> if (rnd.nextBoolean()) ExType.GAP_CHOICE else ExType.GAP_TYPE
            Mode.MIX -> {
                if (!card.hasGap) ExType.TRANSLATE
                else when (rnd.nextInt(100)) {
                    in 0 until 55 -> ExType.TRANSLATE
                    in 55 until 80 -> ExType.GAP_CHOICE
                    else -> ExType.GAP_TYPE
                }
            }
        }
        val opts = if (type == ExType.GAP_CHOICE) (card.wrong.take(3) + card.gap!!).shuffled(rnd) else emptyList()
        return Item(card, type, opts)
    }
}
