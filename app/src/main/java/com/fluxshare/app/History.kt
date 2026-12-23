package com.fluxshare.app

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class Outcome { DONE, FAILED, CANCELLED }

class Entry(
    val name: String, val size: Long, val time: Long,
    val sent: Boolean, val outcome: Outcome, val uri: String?,
)

/** Local log of transfers. It stores names and links, never copies of the files. */
object History {
    private lateinit var prefs: SharedPreferences
    var entries by mutableStateOf(listOf<Entry>())
        private set

    fun load(p: SharedPreferences) {
        prefs = p
        entries = runCatching {
            val array = JSONArray(p.getString("history", "[]"))
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                Entry(
                    o.getString("n"), o.getLong("s"), o.getLong("t"), o.getBoolean("out"),
                    Outcome.valueOf(o.getString("r")), o.optString("u").ifEmpty { null },
                )
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(entry: Entry) {
        entries = (listOf(entry) + entries).take(300)
        save()
    }

    @Synchronized
    fun clear() {
        entries = emptyList()
        save()
    }

    private fun save() {
        val array = JSONArray()
        entries.forEach {
            array.put(
                JSONObject().put("n", it.name).put("s", it.size).put("t", it.time)
                    .put("out", it.sent).put("r", it.outcome.name).put("u", it.uri ?: ""),
            )
        }
        prefs.edit().putString("history", array.toString()).apply()
    }
}
