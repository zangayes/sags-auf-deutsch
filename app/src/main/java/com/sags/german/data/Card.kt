package com.sags.german.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Card(
    val id: String,
    val cat: String,
    val en: String,
    val ctx: String?,
    val de: List<String>,
    val note: String?,
    val gap: String?,
    val wrong: List<String>,
    val custom: Boolean = false,
) {
    /** Index of [gap] as a whole word inside de[0], or -1. */
    val gapIndex: Int by lazy { gap?.let { findWord(de.first(), it) } ?: -1 }
    val hasGap: Boolean get() = gapIndex >= 0 && wrong.size >= 3

    /** de[0] with the gap word replaced by a blank. */
    fun gapped(blank: String = "_____"): String {
        val g = gap ?: return de.first()
        val s = de.first()
        return s.substring(0, gapIndex) + blank + s.substring(gapIndex + g.length)
    }
}

private fun findWord(s: String, w: String): Int {
    var from = 0
    while (true) {
        val i = s.indexOf(w, from)
        if (i < 0) return -1
        val before = if (i == 0) ' ' else s[i - 1]
        val after = if (i + w.length >= s.length) ' ' else s[i + w.length]
        if (!before.isLetter() && !after.isLetter()) return i
        from = i + 1
    }
}

object Categories {
    /** Topics that can be switched on/off in Settings ("mine" = the user's own phrases, always on). */
    val all = listOf("friends", "errands", "opinions", "idioms", "work")
    val defaults = setOf("friends", "errands", "opinions")
    const val MINE = "mine"

    fun label(c: String) = when (c) {
        "friends" -> "Friends & flatmates"
        "errands" -> "Errands & appointments"
        "opinions" -> "Discussions & opinions"
        "idioms" -> "Idioms"
        "work" -> "Work"
        MINE -> "My phrases"
        else -> c
    }
    fun short(c: String) = when (c) {
        "friends" -> "Friends"
        "errands" -> "Errands"
        "opinions" -> "Opinions"
        "idioms" -> "Idioms"
        "work" -> "Work"
        MINE -> "Mine"
        else -> c
    }
    fun desc(c: String) = when (c) {
        "friends" -> "Plans, texting, flatmates, small talk, reactions"
        "errands" -> "Doctor, offices, landlord, shops, phone calls"
        "opinions" -> "Explaining, agreeing, disagreeing, telling stories"
        "idioms" -> "Less common Redewendungen"
        "work" -> "Meetings, emails, video calls"
        else -> ""
    }
}

object CardIO {
    fun loadBuiltIn(context: Context): List<Card> {
        val text = context.assets.open("cards.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        return parse(text, custom = false)
    }

    fun parse(json: String, custom: Boolean): List<Card> {
        val arr = JSONArray(json)
        val out = ArrayList<Card>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            parseOne(o, custom)?.let { out += it }
        }
        return out
    }

    fun parseOne(o: JSONObject, custom: Boolean): Card? {
        val de = o.optJSONArray("de")?.let { a -> (0 until a.length()).map { a.getString(it).trim() } }
            ?.filter { it.isNotEmpty() } ?: return null
        val en = o.optString("en").trim()
        if (de.isEmpty() || en.isEmpty()) return null
        val wrong = o.optJSONArray("wrong")?.let { a -> (0 until a.length()).map { a.getString(it).trim() } } ?: emptyList()
        return Card(
            id = o.optString("id"),
            cat = o.optString("cat", "everyday"),
            en = en,
            ctx = o.optString("ctx").takeIf { it.isNotBlank() },
            de = de,
            note = o.optString("note").takeIf { it.isNotBlank() },
            gap = o.optString("gap").takeIf { it.isNotBlank() },
            wrong = wrong,
            custom = custom,
        )
    }

    fun toJson(cards: List<Card>): String {
        val arr = JSONArray()
        cards.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id); put("cat", c.cat); put("en", c.en)
                c.ctx?.let { put("ctx", it) }
                put("de", JSONArray(c.de))
                c.note?.let { put("note", it) }
                c.gap?.let { put("gap", it) }
                put("wrong", JSONArray(c.wrong))
            })
        }
        return arr.toString()
    }
}
