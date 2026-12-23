package com.fluxshare.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

class Score(val name: String, val value: Long, val run: Long)

/** Games where a smaller number is better (moves, tries, milliseconds). */
private val LOWER_IS_BETTER = setOf(1, 6, 8, 9, 11)

class Achievement(val id: String, val icon: String, val goal: Int, val progress: () -> Int)

/** Scores, wins and achievements, all kept on this phone. */
object Records {
    private lateinit var prefs: SharedPreferences
    private var data = JSONObject()
    private var changes by mutableStateOf(0)

    /** Id of the achievement just unlocked, shown once as a banner. */
    var unlocked by mutableStateOf<String?>(null)

    val achievements = listOf(
        Achievement("first_xo", "❌", 1) { wins(0) },
        Achievement("snake", "🐍", 10) { best(3)?.toInt() ?: 0 },
        Achievement("memory", "🧠", 1) { if (scores(1).isEmpty()) 0 else 1 },
        Achievement("reaction", "⚡", 1) { if ((best(11) ?: 9999L) < 300) 1 else 0 },
        Achievement("big", "🔢", 2000) { best(2)?.toInt() ?: 0 },
        Achievement("wins", "🏅", 10) { totalWins() },
        Achievement("explorer", "🧭", 14) { played() },
        Achievement("sent", "📤", 1) { if (History.entries.any { it.sent && it.outcome == Outcome.DONE }) 1 else 0 },
        Achievement("received", "📥", 1) { if (History.entries.any { !it.sent && it.outcome == Outcome.DONE }) 1 else 0 },
    )

    fun load(p: SharedPreferences) {
        prefs = p
        data = runCatching { JSONObject(p.getString("records", "{}")!!) }.getOrDefault(JSONObject())
    }

    fun scores(game: Int): List<Score> {
        changes // read so the screen updates
        val array = data.optJSONArray("s$game") ?: return emptyList()
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Score(o.getString("n"), o.getLong("v"), o.getLong("r"))
        }
    }

    fun best(game: Int): Long? = scores(game).firstOrNull()?.value

    fun wins(game: Int): Int {
        changes
        return data.optInt("w$game")
    }

    private fun totalWins() = (0..14).sumOf { wins(it) }
    private fun played(): Int {
        changes
        return (0..14).count { data.optBoolean("p$it") }
    }

    fun markPlayed(game: Int) = change { data.put("p$game", true) }

    fun win(game: Int) = change { data.put("w$game", data.optInt("w$game") + 1) }

    /** Keeps the five best results. A later value from the same run replaces the earlier one. */
    fun score(game: Int, value: Long, run: Long) = change {
        val name = Config.deviceName.trim().ifEmpty { "Player" }
        val all = scores(game).filter { it.run != run } + Score(name, value, run)
        val sorted = if (game in LOWER_IS_BETTER) all.sortedBy { it.value } else all.sortedByDescending { it.value }
        val array = JSONArray()
        sorted.take(5).forEach { array.put(JSONObject().put("n", it.name).put("v", it.value).put("r", it.run)) }
        data.put("s$game", array)
    }

    /** Checks for newly reached achievements and announces at most one. */
    fun check() {
        val done = achievements.filter { it.progress() >= it.goal && !data.optBoolean("a" + it.id) }
        if (done.isEmpty()) return
        done.forEach { data.put("a" + it.id, true) }
        unlocked = done.first().id
        save()
    }

    fun reset() {
        data = JSONObject()
        changes++
        save()
    }

    private fun change(block: () -> Unit) {
        block()
        changes++
        save()
        check()
    }

    private fun save() = prefs.edit().putString("records", data.toString()).apply()
}
